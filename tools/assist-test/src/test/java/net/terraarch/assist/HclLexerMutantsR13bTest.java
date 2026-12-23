package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Second-pass scans for HCL lexer mutants that the first R13 tests left alive.
 * Expression position is checked without a leftover assignment, and each scan
 * names the exact mode, block, and handler events.
 */
class HclLexerMutantsR13bTest {

	private static HclLexer scan(String text, int limit) {
		return HclLexer.scan(text, limit, null);
	}

	private static HclLexer atEnd(String text) {
		return scan(text, text.length());
	}

	private static final class Rec implements HclLexer.Handler {
		final List<String> ev = new ArrayList<>();

		public void blockOpen(HclLexer.Block b, int pos) {
			ev.add("open " + b.type + b.labels + " d" + b.depth + " @" + pos);
		}

		public void blockClose(HclLexer.Block b, int pos) {
			ev.add("close " + b.type + b.labels + " @" + pos);
		}

		public void attribute(HclLexer.Block enclosing, String name, int valueStart) {
			ev.add("attr " + enclosing.type + " " + name + " @" + valueStart);
		}
	}

	@Test
	// r[verify assist.lexer-no-throw]
	void identifierThatEndsAtTheScanLimitOpensTheBlockOnlyAfterTheBrace() {
		String text = "locals{ a = 1 }";
		HclLexer beforeBrace = scan(text, 6);
		assertEquals(HclLexer.Mode.CODE, beforeBrace.mode());
		assertFalse(beforeBrace.exprPosition());
		assertNull(beforeBrace.currentBlock());
		assertEquals(List.of(), beforeBrace.blockStack());

		HclLexer afterBrace = scan(text, 7);
		assertEquals(HclLexer.Mode.CODE, afterBrace.mode());
		assertFalse(afterBrace.exprPosition());
		assertEquals("locals", afterBrace.currentBlock().type);
		assertEquals(List.of(), afterBrace.currentBlock().labels);
		assertEquals(0, afterBrace.currentBlock().depth);
		assertEquals("locals[]", afterBrace.currentBlock().toString());
	}

	@Test
	void completedArgumentNameAtTheCursorIsNotYetAnAssignment() {
		String text = "resource \"a\" \"b\" {\n  bucket = 1\n}";
		int afterName = text.indexOf("bucket") + 6;
		Rec rec = new Rec();
		HclLexer named = HclLexer.scan(text, afterName, rec);
		assertEquals(HclLexer.Mode.CODE, named.mode());
		assertFalse(named.exprPosition());
		assertEquals("resource", named.currentBlock().type);
		assertEquals(List.of("open resource[a, b] d0 @" + text.indexOf('{')), rec.ev);

		Rec assigned = new Rec();
		HclLexer value = HclLexer.scan(text, text.indexOf('=') + 1, assigned);
		assertTrue(value.exprPosition());
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"attr resource bucket @" + (text.indexOf('=') + 1)), assigned.ev);
	}

	@Test
	void interpolationWithoutAssignIsAnExpression() {
		String bare = "\"${foo";
		HclLexer top = atEnd(bare);
		assertEquals(HclLexer.Mode.CODE, top.mode());
		assertTrue(top.exprPosition());
		assertTrue(top.inCode());
		assertNull(top.currentBlock());

		String nested = "resource \"a\" \"b\" {\n  \"${var.";
		HclLexer inBlock = atEnd(nested);
		assertEquals(HclLexer.Mode.CODE, inBlock.mode());
		assertTrue(inBlock.exprPosition());
		assertEquals("resource", inBlock.currentBlock().type);
		assertEquals(List.of("a", "b"), inBlock.currentBlock().labels);

		String percent = "resource \"a\" \"b\" {\n  \"%{ if true";
		assertEquals(HclLexer.Mode.CODE, atEnd(percent).mode());
		assertTrue(atEnd(percent).exprPosition());
	}

	@Test
	void parenthesesAndBracketsWithoutAssignAreExpressions() {
		String paren = "resource \"a\" \"b\" {\n  foo(";
		HclLexer open = atEnd(paren);
		assertEquals(HclLexer.Mode.CODE, open.mode());
		assertTrue(open.exprPosition());
		assertEquals("resource", open.currentBlock().type);

		String bracket = "resource \"a\" \"b\" {\n  foo[";
		assertTrue(atEnd(bracket).exprPosition());
		assertEquals("resource", atEnd(bracket).currentBlock().type);

		String closed = "resource \"a\" \"b\" {\n  foo() ";
		assertFalse(atEnd(closed).exprPosition());
		assertEquals("resource", atEnd(closed).currentBlock().type);
	}

	@Test
	void objectBracesWithoutAssignAreExpressions() {
		String bare = "{\n  foo";
		HclLexer top = atEnd(bare);
		assertEquals(HclLexer.Mode.CODE, top.mode());
		assertTrue(top.exprPosition());
		assertNull(top.currentBlock());

		String inBlock = "resource \"a\" \"b\" {\n  { k";
		HclLexer nested = atEnd(inBlock);
		assertEquals(HclLexer.Mode.CODE, nested.mode());
		assertTrue(nested.exprPosition());
		assertEquals("resource", nested.currentBlock().type);

		String closed = "resource \"a\" \"b\" {\n  { }";
		assertFalse(atEnd(closed).exprPosition());
		assertEquals("resource", atEnd(closed).currentBlock().type);
	}

	@Test
	void nestedObjectInsideInterpolationWithoutAssignStaysAnExpression() {
		String text = "resource \"a\" \"b\" {\n  \"${ { x";
		HclLexer lx = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertTrue(lx.exprPosition());
		assertEquals("resource", lx.currentBlock().type);
		assertEquals(1, lx.blockStack().size());

		String closedInner = "\"${ { }";
		HclLexer after = atEnd(closedInner);
		assertEquals(HclLexer.Mode.CODE, after.mode());
		assertTrue(after.exprPosition());
		assertNull(after.currentBlock());
	}

	@Test
	@Timeout(2)
	void unterminatedStringInterpolationUnwindsThenTheNextAttributeIsSeen() {
		String text = "resource \"a\" \"b\" {\n  x = \"${n\n  y = 2\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertFalse(lx.exprPosition());
		assertEquals("resource", lx.currentBlock().type);
		assertEquals(List.of("a", "b"), lx.currentBlock().labels);
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"attr resource x @" + (text.indexOf('=') + 1),
				"attr resource y @" + (text.lastIndexOf('=') + 1)), rec.ev);
	}

	@Test
	@Timeout(2)
	void interpolationUnwindsAfterAClosedInnerObject() {
		String text = "resource \"a\" \"b\" {\n  x = \"${ { k = 1 }\n  y = 2\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertFalse(lx.exprPosition());
		assertEquals("resource", lx.currentBlock().type);
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"attr resource x @" + (text.indexOf('=') + 1),
				"attr resource y @" + (text.lastIndexOf('=') + 1)), rec.ev);
	}

	@Test
	@Timeout(2)
	void interpolationUnwindsWhenAParenIsStillOpen() {
		String text = "resource \"a\" \"b\" {\n  x = \"${ foo(\n  y = 2\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.length(), rec);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertFalse(lx.exprPosition());
		assertNull(lx.currentBlock());
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"attr resource x @" + (text.indexOf('=') + 1),
				"attr resource y @" + (text.lastIndexOf('=') + 1),
				"close resource[a, b] @" + text.indexOf('}')), rec.ev);
	}

	@Test
	@Timeout(2)
	void columnZeroRecoveryAfterAnOpenParenKeepsTheNewResourceHeader() {
		String text = "resource \"a\" \"b\" {\n  foo(\nresource \"t\" \"z\" {\n  y = 1\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertFalse(lx.exprPosition());
		assertEquals("resource", lx.currentBlock().type);
		assertEquals(List.of("t", "z"), lx.currentBlock().labels);
		assertEquals(0, lx.currentBlock().depth);
		assertEquals(1, lx.blockStack().size());
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"close resource[a, b] @" + (text.indexOf("\nresource") + 1),
				"open resource[t, z] d0 @" + text.lastIndexOf('{'),
				"attr resource y @" + (text.lastIndexOf('=') + 1)), rec.ev);
	}

	@Test
	void closingBraceResetsTokensSoTheNextAssignmentIsAnAttribute() {
		String text = "resource \"a\" \"b\" {\n  n { x } y = 1\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals("resource", lx.currentBlock().type);
		assertEquals(List.of("a", "b"), lx.currentBlock().labels);
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"open n[] d1 @" + (text.indexOf("n {") + 2),
				"close n[] @" + text.indexOf('}'),
				"attr resource y @" + (text.lastIndexOf('=') + 1)), rec.ev);
	}

	@Test
	void emptyHeredocMarkerIsNotAHeredoc() {
		String empty = "x = <<\nhello\nworld";
		HclLexer lx = atEnd(empty);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertFalse(lx.exprPosition());
		assertNull(lx.currentBlock());

		String only = "<<\n";
		assertEquals(HclLexer.Mode.CODE, atEnd(only).mode());
		assertFalse(atEnd(only).exprPosition());

		String spaced = "x = << EOT\nhello\n";
		assertEquals(HclLexer.Mode.CODE, atEnd(spaced).mode());
		assertFalse(atEnd(spaced).exprPosition());
	}

	@Test
	void heredocMarkerAtTheEndOfTheFileStaysOnTheMarkerLine() {
		String text = "x = <<EOT";
		HclLexer lx = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertTrue(lx.exprPosition());
		assertNull(lx.currentBlock());

		String indented = "x = <<-EOF";
		assertEquals(HclLexer.Mode.CODE, atEnd(indented).mode());
		assertTrue(atEnd(indented).exprPosition());
	}

	@Test
	@Timeout(2)
	void heredocBodyStartsOnTheLineAfterTheMarker() {
		String text = "x = <<EOT\nbody\nEOT\n";
		int firstBody = text.indexOf('\n') + 1;
		assertEquals('b', text.charAt(firstBody));
		HclLexer body = scan(text, firstBody);
		assertEquals(HclLexer.Mode.HEREDOC, body.mode());
		assertFalse(body.exprPosition());

		HclLexer still = scan(text, firstBody + 3);
		assertEquals(HclLexer.Mode.HEREDOC, still.mode());
		assertFalse(still.exprPosition());

		HclLexer done = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, done.mode());
		assertFalse(done.exprPosition());
	}

	@Test
	@Timeout(2)
	void closingInterpolationBraceReturnsToTheQuotedString() {
		String text = "\"pre${a}post\"";
		int afterBrace = text.indexOf('}') + 1;
		HclLexer mid = scan(text, afterBrace);
		assertEquals(HclLexer.Mode.STRING, mid.mode());
		assertFalse(mid.exprPosition());
		assertFalse(mid.inCode());

		HclLexer inTail = scan(text, text.indexOf("post") + 2);
		assertEquals(HclLexer.Mode.STRING, inTail.mode());
		assertFalse(inTail.exprPosition());

		HclLexer closed = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, closed.mode());
		assertFalse(closed.exprPosition());
	}

	@Test
	@Timeout(2)
	void heredocInterpolationCloseReturnsToHeredocText() {
		String text = "x = <<EOT\n${a}tail\nEOT\n";
		int afterBrace = text.indexOf('}') + 1;
		assertEquals(HclLexer.Mode.HEREDOC, scan(text, afterBrace).mode());
		assertFalse(scan(text, afterBrace).exprPosition());
		assertEquals(HclLexer.Mode.HEREDOC, scan(text, text.indexOf("tail") + 2).mode());
		assertEquals(HclLexer.Mode.CODE, atEnd(text).mode());
		assertFalse(atEnd(text).exprPosition());
	}

	@Test
	@Timeout(2)
	void unterminatedQuotedStringRecoversOnTheNewline() {
		String text = "x = \"abc\ny = 2";
		HclLexer lx = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertTrue(lx.exprPosition());
		assertTrue(lx.inCode());
		assertNull(lx.currentBlock());
	}

	@Test
	@Timeout(2)
	void richScanWalksEscapesNewlinesHeredocsOperatorsAndBrackets() {
		String text = "resource \"a\" \"b\" {\n\tx = \"p\\\\q\\\"r\"\n  y == 1\n  z => 2\n  n = foo(a.b, [c])\n  h = <<EOT\n$${k}\n${m}t\nEOT\n  p = 3\n}\n";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertFalse(lx.exprPosition());
		assertEquals("resource", lx.currentBlock().type);
		assertEquals(List.of("a", "b"), lx.currentBlock().labels);
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"attr resource x @" + (text.indexOf("x =") + 3),
				"attr resource n @" + (text.indexOf("n =") + 3),
				"attr resource h @" + (text.indexOf("h =") + 3),
				"attr resource p @" + (text.indexOf("p =") + 3)), rec.ev);

		assertEquals(HclLexer.Mode.STRING, scan("x = \"a\\nb\"", 6).mode());
		assertEquals(HclLexer.Mode.STRING, atEnd("x = \"ab\\").mode());
		assertEquals(HclLexer.Mode.CODE, atEnd("x = \"ab\\\"\"").mode());
		assertTrue(atEnd("x = \"ab\\\"\"").exprPosition());
		assertEquals(HclLexer.Mode.HEREDOC, scan("x = <<EOT\n$${k}\nEOT\n", "x = <<EOT\n$${k}\nEOT\n".indexOf("$${") + 3).mode());
		assertEquals(HclLexer.Mode.CODE, atEnd("a.b").mode());
		assertFalse(atEnd("a.b").exprPosition());
		assertTrue(atEnd("foo(a, b").exprPosition());
		assertTrue(atEnd("n =\rq = 1").exprPosition());
		assertTrue(atEnd("n =\tq").exprPosition());
	}

	@Test
	@Timeout(2)
	void heredocInterpolationRecoveryOpensTheColumnZeroResource() {
		String text = "x = <<EOT\n${foo\nresource \"t\" \"z\" {\n  y = 1\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertFalse(lx.exprPosition());
		assertEquals("resource", lx.currentBlock().type);
		assertEquals(List.of("t", "z"), lx.currentBlock().labels);
		assertEquals(0, lx.currentBlock().depth);
		assertEquals(List.of(
				"open resource[t, z] d0 @" + text.lastIndexOf('{'),
				"attr resource y @" + (text.lastIndexOf('=') + 1)), rec.ev);
	}

	@Test
	void nestedRealBlockDepthIsVisibleOnTheCurrentBlock() {
		String text = "resource \"a\" \"b\" {\n  provisioner \"p\" {\n    c = 1\n";
		HclLexer lx = atEnd(text);
		assertEquals("provisioner", lx.currentBlock().type);
		assertEquals(1, lx.currentBlock().depth);
		assertEquals("resource", lx.currentBlock().parent.type);
		assertEquals(0, lx.currentBlock().parent.depth);
		assertEquals(2, lx.blockStack().size());
		assertEquals("resource", lx.blockStack().get(0).type);
		assertEquals("provisioner", lx.blockStack().get(1).type);
	}

	@Test
	// r[verify assist.lexer-no-throw]
	void argumentNameAfterAClosedStringStaysOutOfExpressionPosition() {
		String text = "resource \"one\" \"two\" {\n  n = \"v\"\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals(List.of("one", "two"), lx.currentBlock().labels);
		assertEquals(List.of(
				"open resource[one, two] d0 @" + text.indexOf('{'),
				"attr resource n @" + (text.indexOf("n =") + 3)), rec.ev);

		HclLexer name = atEnd("resource \"a\" \"b\" {\nbuck");
		assertFalse(name.exprPosition());
		assertEquals("resource", name.currentBlock().type);
	}
}
