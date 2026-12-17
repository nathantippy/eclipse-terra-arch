package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Exact scans for lexer lines that the last mutation run left alive.
 * The checks use the public scan result and the block callbacks.
 */
class HclLexerMutantsV4Test {

	private static final class Rec implements HclLexer.Handler {
		final List<String> ev = new ArrayList<>();

		public void blockOpen(HclLexer.Block b, int pos) {
			ev.add("open " + b + " d" + b.depth + " @" + pos);
		}

		public void blockClose(HclLexer.Block b, int pos) {
			ev.add("close " + b + " @" + pos);
		}

		public void attribute(HclLexer.Block enclosing, String name, int valueStart) {
			ev.add("attr " + enclosing.type + " " + name + " @" + valueStart);
		}
	}

	private static HclLexer scan(String text, int limit, HclLexer.Handler handler) {
		return HclLexer.scan(text, limit, handler);
	}

	@Test
	// r[verify assist.lexer-no-throw]
	void blockTextAndEdgeNamesAreExact() {
		String locals = "locals {\n  a = 1\n}";
		HclLexer loc = scan(locals, locals.lastIndexOf('}'), null);
		assertEquals("locals", loc.currentBlock().type);
		assertEquals("locals[]", loc.currentBlock().toString());
		assertEquals(0, loc.currentBlock().depth);

		for (String type : new String[] { "a", "z", "A", "Z", "a0", "a9", "a-b" }) {
			String text = type + " \"L\" {\n  n = 1\n}";
			Rec rec = new Rec();
			HclLexer lx = scan(text, text.lastIndexOf('}'), rec);
			assertEquals(type, lx.currentBlock().type);
			assertEquals(List.of("L"), lx.currentBlock().labels);
			assertEquals(type + "[L]", lx.currentBlock().toString());
			assertEquals(0, lx.currentBlock().depth);
			assertEquals(List.of(
					"open " + type + "[L] d0 @" + text.indexOf('{'),
					"attr " + type + " n @" + (text.indexOf('=') + 1)), rec.ev);
		}
	}

	@Test
	void aPlainWordIsNotAnExpression() {
		HclLexer lx = scan("hello", 5, null);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertFalse(lx.exprPosition());
		assertNull(lx.currentBlock());
		assertTrue(lx.inCode());
		assertEquals(List.of(), lx.blockStack());
	}

	@Test
	void newlineInsideParensKeepsTheStatement() {
		String held = "resource \"a\" \"b\" {\n  foo(\n  bar = 1\n}\n";
		Rec heldRec = new Rec();
		scan(held, held.length(), heldRec);
		assertEquals(List.of(
				"open resource[a, b] d0 @" + held.indexOf('{'),
				"close resource[a, b] @" + held.indexOf('}')), heldRec.ev);

		String split = "resource \"a\" \"b\" {\n  foo\n  bar = 1\n}\n";
		Rec splitRec = new Rec();
		scan(split, split.length(), splitRec);
		assertEquals("attr resource bar @" + (split.lastIndexOf('=') + 1), splitRec.ev.get(1));
	}

	@Test
	void aCommentNewlineClearsTheStatement() {
		String text = "resource \"a\" \"b\" {\n  foo # c\n  = 1\n}";
		Rec rec = new Rec();
		HclLexer lx = scan(text, text.length(), rec);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"close resource[a, b] @" + text.indexOf('}')), rec.ev);
	}

	@Test
	void heredocEndClearsTheStatementAndRestoresTheMarker() {
		String text = "resource \"a\" \"b\" {\n  x = <<E0\nhi\nE0\n  y = 1\n}";
		Rec rec = new Rec();
		int afterY = text.lastIndexOf('=') + 1;
		HclLexer lx = scan(text, afterY, rec);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertTrue(lx.exprPosition());
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"attr resource x @" + (text.indexOf('=') + 1),
				"attr resource y @" + (text.lastIndexOf('=') + 1)), rec.ev);

		String body = "x = <<EOT\n${a}text\nEOT\ny = 1";
		assertEquals(HclLexer.Mode.CODE, scan(body, body.indexOf('a') + 1, null).mode());
		assertTrue(scan(body, body.indexOf('a') + 1, null).exprPosition());
		assertEquals(HclLexer.Mode.HEREDOC, scan(body, body.indexOf("text") + 3, null).mode());
		assertEquals(HclLexer.Mode.CODE, scan(body, body.length(), null).mode());
		assertTrue(scan(body, body.length(), null).exprPosition());

		String pct = "x = <<E9\n%{b}z\nE9\n";
		assertEquals(HclLexer.Mode.CODE, scan(pct, pct.indexOf('b') + 1, null).mode());
		assertEquals(HclLexer.Mode.HEREDOC, scan(pct, pct.indexOf('z') + 1, null).mode());
		assertEquals(HclLexer.Mode.CODE, scan(pct, pct.length(), null).mode());
	}

	@Test
	void escapesAndShortInterpolationStayInTheString() {
		String closed = "x = \"a\\\"b\" ";
		HclLexer after = scan(closed, closed.length(), null);
		assertEquals(HclLexer.Mode.CODE, after.mode());
		assertTrue(after.exprPosition());

		String slash = "x = \"ab\\";
		assertEquals(HclLexer.Mode.STRING, scan(slash, slash.length(), null).mode());

		String oneDollar = "x = \"$\"";
		assertEquals(HclLexer.Mode.STRING, scan(oneDollar, oneDollar.indexOf('$') + 1, null).mode());
		String twoDollar = "x = \"$$\"";
		assertEquals(HclLexer.Mode.STRING, scan(twoDollar, twoDollar.lastIndexOf('$') + 1, null).mode());
		String open = "x = \"${";
		HclLexer interp = scan(open, open.length(), null);
		assertEquals(HclLexer.Mode.CODE, interp.mode());
		assertTrue(interp.exprPosition());

		String marker = "x = <<EOT";
		assertEquals(HclLexer.Mode.CODE, scan(marker + "\n", marker.length(), null).mode());
		assertEquals(HclLexer.Mode.HEREDOC, scan(marker + "\nbody", (marker + "\nbody").length(), null).mode());
		String loose = "x = <<EOT extra\nbody\n";
		assertEquals(HclLexer.Mode.CODE, scan(loose, loose.length(), null).mode());
	}

	@Test
	void blockCommentStopsAtTheScanLimit() {
		String text = "/*ab*/z";
		assertEquals(HclLexer.Mode.COMMENT, scan(text, 5, null).mode());
		assertEquals(HclLexer.Mode.CODE, scan(text, text.length(), null).mode());
		assertEquals("z", text.substring(6));
	}

	@Test
	void columnZeroKeywordsCloseOnlyARealHeader() {
		String kept = "resource \"a\" \"b\" {\nx = 1\nfoo \"z\" {\n  c = 2\n}";
		Rec keptRec = new Rec();
		HclLexer foo = scan(kept, kept.lastIndexOf('}'), keptRec);
		assertEquals("foo", foo.currentBlock().type);
		assertEquals(1, foo.currentBlock().depth);
		assertEquals("resource", foo.currentBlock().parent.type);
		assertEquals(2, foo.blockStack().size());

		String bare = "resource \"a\" \"b\" {\nx = 1\nresource\n  y = 2\n";
		Rec bareRec = new Rec();
		HclLexer still = scan(bare, bare.length(), bareRec);
		assertEquals("resource", still.currentBlock().type);
		assertEquals("attr resource y @" + (bare.lastIndexOf('=') + 1), bareRec.ev.get(bareRec.ev.size() - 1));

		String tab = "resource \"a\" \"b\" {\nx = 1\nresource\t\"t\" \"u\" {\n  y = 2\n}";
		HclLexer next = scan(tab, tab.lastIndexOf('}'), null);
		assertEquals("resource", next.currentBlock().type);
		assertEquals(List.of("t", "u"), next.currentBlock().labels);
		assertEquals(0, next.currentBlock().depth);
		assertEquals(1, next.blockStack().size());

		String end = "resource \"a\" \"b\" {\nx = 1\nresource";
		HclLexer tail = scan(end, end.length(), null);
		assertEquals("resource", tail.currentBlock().type);
		assertEquals(List.of("a", "b"), tail.currentBlock().labels);

		String spaces = "resource \"a\" \"b\" {\nx = 1\nresource   ";
		HclLexer spaced = scan(spaces, spaces.length(), null);
		assertEquals("resource", spaced.currentBlock().type);
		assertEquals("b", spaced.currentBlock().labels.get(1));
	}

	@Test
	void equalsSignsThatAreNotAssignDoNotOpenAnAttribute() {
		String text = "resource \"a\" \"b\" {\n  x == 1\n  y => 2\n  z = 3\n}";
		Rec rec = new Rec();
		scan(text, text.length(), rec);
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"attr resource z @" + (text.lastIndexOf('=') + 1),
				"close resource[a, b] @" + text.indexOf('}')), rec.ev);
	}
}
