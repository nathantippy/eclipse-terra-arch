/*
 * Detects completion context inside .tf.json and .tofu.json files.
 * Supports root block keys, ${...} / %{...} template expressions, and direct-reference strings.
 */
package net.terraarch.assist;

import java.util.Arrays;
import java.util.List;

// r[impl editor.json]
final class JsonCompletionHelper {

	static final List<String> ROOT_BLOCKS = Arrays.asList(
			"resource", "data", "variable", "output", "module", "locals",
			"provider", "terraform", "moved", "import", "removed", "check",
			"ephemeral", "action", "list", "language");

	enum Mode {
		NONE,
		ROOT_KEY,
		EXPR
	}

	static final class Context {
		final Mode mode;
		final int prefixStart;
		final String exprText;
		final int exprOffset;

		Context(Mode mode, int prefixStart, String exprText, int exprOffset) {
			this.mode = mode;
			this.prefixStart = prefixStart;
			this.exprText = exprText;
			this.exprOffset = exprOffset;
		}
	}

	private JsonCompletionHelper() {
	}

	static boolean isJsonConfigFile(java.io.File f) {
		if (f == null) {
			return false;
		}
		String n = f.getName();
		return n.endsWith(".tf.json") || n.endsWith(".tofu.json");
	}

	/**
	 * Inspects a JSON config document at {@code offset} (UTF-16 char offset).
	 * Uses a fixed 32-level stack and never throws.
	 */
	static Context analyze(String text, int offset) {
		if (text == null || offset < 0 || offset > text.length()) {
			return new Context(Mode.NONE, 0, "", 0);
		}
		final int MAX_DEPTH = 32;
		int[] kind = new int[MAX_DEPTH]; // 1=obj, 2=arr
		boolean[] expectKey = new boolean[MAX_DEPTH];
		String[] lastKey = new String[MAX_DEPTH];
		int depth = 0;

		int inStringStart = -1;
		boolean inStringIsKey = false;
		String activeKey = null;

		int i = 0;
		while (i < offset) {
			char c = text.charAt(i);
			if (inStringStart >= 0) {
				if (c == '\\') {
					i += (i + 1 < offset) ? 2 : 1;
					continue;
				}
				if (c == '"') {
					String val = text.substring(inStringStart + 1, i);
					if (inStringIsKey && depth > 0 && kind[depth - 1] == 1) {
						lastKey[depth - 1] = val;
					}
					inStringStart = -1;
					i++;
					continue;
				}
				i++;
				continue;
			}
			if (c == '"') {
				inStringStart = i;
				inStringIsKey = (depth > 0 && kind[depth - 1] == 1 && expectKey[depth - 1]);
				activeKey = (depth > 0) ? lastKey[depth - 1] : null;
				if (!inStringIsKey && depth > 1 && kind[depth - 1] == 2 && kind[depth - 2] == 1) {
					activeKey = lastKey[depth - 2];
				}
				i++;
				continue;
			}
			if (c == '{') {
				if (depth < MAX_DEPTH) {
					kind[depth] = 1;
					expectKey[depth] = true;
					lastKey[depth] = null;
					depth++;
				}
				i++;
				continue;
			}
			if (c == '[') {
				if (depth < MAX_DEPTH) {
					kind[depth] = 2;
					expectKey[depth] = false;
					lastKey[depth] = null;
					depth++;
				}
				i++;
				continue;
			}
			if (c == '}' || c == ']') {
				if (depth > 0) {
					depth--;
				}
				i++;
				continue;
			}
			if (c == ':') {
				if (depth > 0 && kind[depth - 1] == 1) {
					expectKey[depth - 1] = false;
				}
				i++;
				continue;
			}
			if (c == ',') {
				if (depth > 0 && kind[depth - 1] == 1) {
					expectKey[depth - 1] = true;
					lastKey[depth - 1] = null;
				}
				i++;
				continue;
			}
			i++;
		}

		if (inStringStart < 0) {
			return new Context(Mode.NONE, offset, "", 0);
		}
		if (inStringIsKey) {
			if (depth == 1 && kind[0] == 1) {
				return new Context(Mode.ROOT_KEY, inStringStart + 1, "", 0);
			}
			return new Context(Mode.NONE, offset, "", 0);
		}
		if ("//".equals(activeKey)) {
			return new Context(Mode.NONE, offset, "", 0);
		}
		String content = text.substring(inStringStart + 1, offset);
		if (isDirectRefKey(activeKey)) {
			return new Context(Mode.EXPR, inStringStart + 1, content, content.length());
		}
		int exprStart = findOpenTemplateExpr(content);
		if (exprStart >= 0) {
			String expr = content.substring(exprStart);
			return new Context(Mode.EXPR, inStringStart + 1 + exprStart, expr, expr.length());
		}
		return new Context(Mode.NONE, offset, "", 0);
	}

	private static boolean isDirectRefKey(String key) {
		return "depends_on".equals(key)
				|| "triggers_replace".equals(key)
				|| "replace_triggered_by".equals(key)
				|| "from".equals(key)
				|| "to".equals(key)
				|| "provider".equals(key);
	}

	private static int findOpenTemplateExpr(String s) {
		int openStart = -1;
		int braceDepth = 0;
		int n = s.length();
		int i = 0;
		while (i < n) {
			char c = s.charAt(i);
			if (openStart < 0) {
				if ((c == '$' || c == '%') && i + 1 < n) {
					char next = s.charAt(i + 1);
					if (next == c && i + 2 < n && s.charAt(i + 2) == '{') {
						i += 3;
						continue;
					}
					if (next == '{') {
						openStart = i + 2;
						braceDepth = 1;
						i += 2;
						continue;
					}
				}
				i++;
			} else {
				if (c == '{') {
					braceDepth++;
				} else if (c == '}') {
					braceDepth--;
					if (braceDepth == 0) {
						openStart = -1;
					}
				}
				i++;
			}
		}
		return openStart;
	}
}
