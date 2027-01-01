/*
 * Scans HCL text for content assist without requiring a valid file.
 * It tracks comments, strings, and open blocks so proposals know where the cursor sits.
 */
package net.terraarch.assist;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A small, forgiving HCL scanner used by content assist. It never throws and it
 * does not need a valid file: it only tracks comments, strings, heredocs,
 * interpolation and the stack of open blocks, so it works on half-typed text.
 * It has no Eclipse dependency.
 */
public final class HclLexer {

	/** An open brace. A real block has a type, an object constructor has none. */
	public static final class Block {
		public final String type;          // null for an object constructor or an interpolation
		public final List<String> labels;
		public final Block parent;         // next real block outwards, or null
		public final int depth;            // 0 for a top-level block
		final boolean interp;
		final boolean root;
		int paren;                         // open ( and [ inside this brace

		Block(String type, List<String> labels, Block parent, int depth, boolean interp, boolean root) {
			this.root = root;
			this.type = type;
			this.labels = labels;
			this.parent = parent;
			this.depth = depth;
			this.interp = interp;
		}

		public boolean isReal() {
			return type != null;
		}

		@Override
		public String toString() {
			return type + labels;
		}
	}

	public enum Mode { CODE, COMMENT, STRING, HEREDOC }

	/** Callbacks used to build the project symbol index. All are optional. */
	public interface Handler {
		default void blockOpen(Block block, int pos) { }
		default void blockClose(Block block, int pos) { }
		/** An argument "name = value" was found directly inside a real block. valueStart is after the =. */
		default void attribute(Block enclosing, String name, int valueStart) { }
	}

	private static final Handler NONE = new Handler() { };

	private static final class Tok {
		final boolean string;
		final String text;
		Tok(boolean string, String text) { this.string = string; this.text = text; }
	}

	private final CharSequence text;
	private final Handler handler;

	// results after scan
	private Mode mode = Mode.CODE;
	private boolean exprPosition;
	private final ArrayDeque<Block> braces = new ArrayDeque<>();
	private final ArrayDeque<Object[]> suspended = new ArrayDeque<>(); // saved string/heredoc state while in ${ }

	// statement state
	private final List<Tok> toks = new ArrayList<>();
	private boolean hasAssign;
	private boolean statementDone;

	// heredoc state
	private String heredocMarker;
	private boolean heredocIndented;

	public HclLexer(CharSequence text, Handler handler) {
		braces.push(new Block(null, Collections.emptyList(), null, -1, false, true));
		this.text = text;
		this.handler = handler == null ? NONE : handler;
	}

	// r[impl assist.lexer-no-throw]
	public static HclLexer scan(CharSequence text, int limit, Handler handler) {
		HclLexer lx = new HclLexer(text, handler);
		lx.run(Math.max(0, Math.min(limit, text.length())));
		return lx;
	}

	public Mode mode() {
		return mode;
	}

	/** True when a reference may be typed here (an expression, not an argument name). */
	public boolean exprPosition() {
		return mode == Mode.CODE && exprPosition;
	}

	/** True when the position is in code or inside a ${ } of a string or heredoc. */
	public boolean inCode() {
		return mode == Mode.CODE;
	}

	/** The innermost real block that contains the scan position, or null at the top level. */
	public Block currentBlock() {
		for (Block b : braces) {
			if (b.isReal()) {
				return b;
			}
		}
		return null;
	}

	/** Open real blocks from the outermost to the innermost. */
	public List<Block> blockStack() {
		List<Block> r = new ArrayList<>();
		for (Block b : braces) {
			if (b.isReal()) {
				r.add(b);
			}
		}
		Collections.reverse(r);
		return r;
	}

	private Block top() {
		return braces.peek();
	}

	private Block topReal() {
		return currentBlock();
	}

	private void resetStatement() {
		toks.clear();
		hasAssign = false;
		statementDone = false;
	}

	private static boolean identStart(char c) {
		return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
	}

	private static boolean identPart(char c) {
		return identStart(c) || (c >= '0' && c <= '9') || c == '-';
	}

	private void run(int limit) {
		final CharSequence t = text;
		int i = 0;
		boolean lineStart = true;
		StringBuilder str = new StringBuilder();
		while (i < limit) {
			char c = t.charAt(i);
			switch (mode) {
			case COMMENT: {
				// line comment ends at newline; block comment handled by commentBlock flag
				if (blockComment) {
					if (c == '*' && i + 1 < limit && t.charAt(i + 1) == '/') {
						i += 2;
						blockComment = false;
						mode = Mode.CODE;
						continue;
					}
					i++;
					continue;
				}
				if (c == '\n') {
					mode = Mode.CODE;
					endLine();
					lineStart = true;
				}
				i++;
				continue;
			}
			case STRING: {
				if (c == '\\') {
					i += 2;
					continue;
				}
				if (c == '\n') {
					// unterminated string: recover so the rest of the file still works
					mode = Mode.CODE;
					toks.add(new Tok(true, str.toString()));
					str.setLength(0);
					endLine();
					lineStart = true;
					i++;
					continue;
				}
				if (c == '"') {
					mode = Mode.CODE;
					toks.add(new Tok(true, str.toString()));
					str.setLength(0);
					i++;
					continue;
				}
				if ((c == '$' || c == '%') && i + 1 < t.length() && t.charAt(i + 1) == c
						&& i + 2 < t.length() && t.charAt(i + 2) == '{') {
					str.append(c).append("{");
					i += 3;
					continue;
				}
				if ((c == '$' || c == '%') && i + 1 < t.length() && t.charAt(i + 1) == '{') {
					suspended.push(new Object[] { Mode.STRING, null });
					braces.push(new Block(null, Collections.emptyList(), topReal(), depthNow(), true, false));
					mode = Mode.CODE;
					exprPosition = true;
					i += 2;
					continue;
				}
				str.append(c);
				i++;
				continue;
			}
			case HEREDOC: {
				if (lineStart) {
					int e = i;
					while (e < t.length() && t.charAt(e) != '\n') {
						e++;
					}
					String line = t.subSequence(i, e).toString();
					String cmp = heredocIndented ? line.trim() : line.stripTrailing();
					if (cmp.equals(heredocMarker)) {
						// the heredoc ends at this line; stop only if the scan limit is after the marker
						if (limit >= e) {
							mode = Mode.CODE;
							i = e;
							resetAfterHeredoc();
							lineStart = false;
							continue;
						}
						// the cursor is on the marker line itself: treat as plain heredoc text
					}
				}
				if (c == '\n') {
					lineStart = true;
					i++;
					continue;
				}
				lineStart = false;
				if ((c == '$' || c == '%') && i + 1 < t.length() && t.charAt(i + 1) == c
						&& i + 2 < t.length() && t.charAt(i + 2) == '{') {
					i += 3;
					continue;
				}
				if ((c == '$' || c == '%') && i + 1 < t.length() && t.charAt(i + 1) == '{') {
					suspended.push(new Object[] { Mode.HEREDOC, new Object[] { heredocMarker, heredocIndented } });
					braces.push(new Block(null, Collections.emptyList(), topReal(), depthNow(), true, false));
					mode = Mode.CODE;
					exprPosition = true;
					i += 2;
					continue;
				}
				i++;
				continue;
			}
			default:
				break;
			}

			// CODE mode
			if (c == '\n' && unwindUnterminatedString()) {
				endLine();
				lineStart = true;
				i++;
				continue;
			}
			if (lineStart && identStart(c) && braces.size() > 1 && topLevelKeywordAt(i, limit)) {
				// a top-level block starts in column 0: close every block that was left open while typing
				while (braces.size() > 1) {
					Block ob = braces.pop();
					if (ob.isReal()) {
						handler.blockClose(ob, i);
					}
				}
				suspended.clear();
				exprPosition = false;
				resetStatement();
			}
			if (c == '\n') {
				endLine();
				lineStart = true;
				i++;
				continue;
			}
			lineStart = false;
			if (c == ' ' || c == '\t' || c == '\r') {
				i++;
				continue;
			}
			if (c == '#' || (c == '/' && i + 1 < t.length() && t.charAt(i + 1) == '/')) {
				mode = Mode.COMMENT;
				blockComment = false;
				i++;
				continue;
			}
			if (c == '/' && i + 1 < t.length() && t.charAt(i + 1) == '*') {
				mode = Mode.COMMENT;
				blockComment = true;
				i += 2;
				continue;
			}
			if (c == '"') {
				mode = Mode.STRING;
				str.setLength(0);
				i++;
				continue;
			}
			if (c == '<' && i + 1 < t.length() && t.charAt(i + 1) == '<') {
				int j = i + 2;
				boolean indented = false;
				if (j < t.length() && t.charAt(j) == '-') {
					indented = true;
					j++;
				}
				int s = j;
				while (j < t.length() && identPart(t.charAt(j))) {
					j++;
				}
				if (j > s && (j >= t.length() || t.charAt(j) == '\n' || t.charAt(j) == '\r')) {
					heredocMarker = t.subSequence(s, j).toString();
					heredocIndented = indented;
					// skip to the end of the marker line; content starts on the next line
					while (j < limit && j < t.length() && t.charAt(j) != '\n') {
						j++;
					}
					if (j >= limit) {
						// cursor is on the marker line itself
						i = j;
						continue;
					}
					mode = Mode.HEREDOC;
					i = j + 1;
					lineStart = true;
					continue;
				}
			}
			if (identStart(c)) {
				int s = i;
				i++;
				while (i < t.length() && identPart(t.charAt(i))) {
					i++;
				}
				// the cursor may be in the middle of the identifier: tokens only for completed ones
				if (i <= limit) {
					toks.add(new Tok(false, t.subSequence(s, i).toString()));
				}
				continue;
			}
			if (c == '=') {
				char n = i + 1 < t.length() ? t.charAt(i + 1) : 0;
				if (n == '=' || n == '>') {
					i += 2;
					continue;
				}
				if (!hasAssign) {
					hasAssign = true;
					Block tr = top();
					Block real = topReal();
					if (toks.size() == 1 && !toks.get(0).string && real != null && tr != null && tr.isReal()) {
						handler.attribute(real, toks.get(0).text, i + 1);
					}
				}
				i++;
				continue;
			}
			if (c == '{') {
				Block parentReal = topReal();
				Block tr = top();
				boolean header = !toks.isEmpty() && !toks.get(0).string && !hasAssign
						&& (tr.root || tr.isReal()) && tr.paren == 0;
				if (header) {
					for (int k = 1; k < toks.size(); k++) {
						// a header is only identifiers and quoted labels
						if (toks.get(k).string || !toks.get(k).text.isEmpty()) {
							continue;
						}
					}
					List<String> labels = new ArrayList<>();
					for (int k = 1; k < toks.size(); k++) {
						labels.add(toks.get(k).text);
					}
					Block b = new Block(toks.get(0).text, labels, parentReal, braces.size() - 1, false, false);
					braces.push(b);
					handler.blockOpen(b, i);
					exprPosition = false;
				} else {
					braces.push(new Block(null, Collections.emptyList(), parentReal, braces.size() - 1, false, false));
					exprPosition = true;
				}
				resetStatement();
				i++;
				continue;
			}
			if (c == '}') {
				Block b = braces.peek();
				if (b != null && !b.root) {
					braces.pop();
					if (b.interp) {
						Object[] sv = suspended.isEmpty() ? null : suspended.pop();
						if (sv != null) {
							mode = (Mode) sv[0];
							if (mode == Mode.HEREDOC && sv[1] != null) {
								Object[] h = (Object[]) sv[1];
								heredocMarker = (String) h[0];
								heredocIndented = (Boolean) h[1];
							}
						}
						i++;
						continue;
					}
					if (b.isReal()) {
						handler.blockClose(b, i);
					}
				}
				resetStatement();
				exprPosition = false;
				i++;
				continue;
			}
			if (c == '(' || c == '[') {
				Block tr = top();
				if (tr != null) {
					tr.paren++;
				}
				i++;
				continue;
			}
			if (c == ')' || c == ']') {
				Block tr = top();
				if (tr != null && tr.paren > 0) {
					tr.paren--;
				}
				i++;
				continue;
			}
			i++;
		}
		// finally compute the expression position at the scan position
		Block tr = braces.peek();
		if (mode == Mode.CODE) {
			boolean inInterp = tr != null && (tr.interp || insideInterp());
			boolean paren = tr != null && tr.paren > 0;
			boolean inObject = tr != null && !tr.isReal() && !tr.interp && !tr.root;
			exprPosition = inInterp || hasAssign || paren || inObject;
		}
	}

	private boolean blockComment;

	/** A newline inside an interpolation of a quoted string: the string was never closed, so go back to code. */
	private boolean unwindUnterminatedString() {
		Block tr = braces.peek();
		if (tr == null || !tr.interp || suspended.isEmpty() || suspended.peek()[0] != Mode.STRING) {
			return false;
		}
		while (braces.size() > 1) {
			Block b = braces.pop();
			if (b.interp) {
				break;
			}
		}
		suspended.pop();
		mode = Mode.CODE;
		toks.add(new Tok(true, ""));
		return true;
	}

	// r[impl assist.top-keywords]
	private static final java.util.Set<String> TOP_KEYWORDS = new java.util.HashSet<>(java.util.Arrays.asList(
			"resource", "data", "variable", "output", "module", "locals", "provider", "terraform", "moved", "import", "removed", "check",
			"ephemeral", "action", "list", "language",
			"policy", "resource_policy", "provider_policy", "module_policy", "input"));

	/** True when a top-level block header (resource "x", locals {, ...) starts at text position i. */
	private boolean topLevelKeywordAt(int i, int limit) {
		int e = i;
		while (e < text.length() && identPart(text.charAt(e))) {
			e++;
		}
		if (!TOP_KEYWORDS.contains(text.subSequence(i, e).toString())) {
			return false;
		}
		while (e < text.length() && (text.charAt(e) == ' ' || text.charAt(e) == '\t')) {
			e++;
		}
		return e < text.length() && (text.charAt(e) == '"' || text.charAt(e) == '{');
	}

	private boolean insideInterp() {
		for (Block b : braces) {
			if (b.interp) {
				return true;
			}
			if (b.isReal()) {
				return false;
			}
		}
		return false;
	}

	private int depthNow() {
		return braces.size() - 1;
	}

	private void resetAfterHeredoc() {
		// a heredoc value ends the statement
		resetStatement();
	}

	private void endLine() {
		Block tr = braces.peek();
		if (tr == null || tr.paren == 0) {
			resetStatement();
		}
	}
}
