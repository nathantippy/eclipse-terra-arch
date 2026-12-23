package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Scans that pin HCL lexer results the previous mutation run left alive.
 * Lookahead uses the full text, so several cases stop the scan before the end
 * of the buffer or at a trailing operator.
 */
class HclLexerMutantsR13Test {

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
	void lookaheadAtTheEndOfTheBufferDoesNotThrow() {
		assertEquals(HclLexer.Mode.STRING, atEnd("x = \"$").mode());
		assertEquals(HclLexer.Mode.STRING, atEnd("x = \"%").mode());
		assertEquals(HclLexer.Mode.STRING, atEnd("x = \"$$").mode());
		assertEquals(HclLexer.Mode.STRING, atEnd("x = \"$%").mode());
		assertEquals(HclLexer.Mode.CODE, atEnd("x = /").mode());
		assertEquals(HclLexer.Mode.CODE, atEnd("x = <").mode());
		assertEquals(HclLexer.Mode.CODE, atEnd("x = <<").mode());
		assertEquals(HclLexer.Mode.CODE, atEnd("x = <<-").mode());
		assertEquals(HclLexer.Mode.CODE, atEnd("x =").mode());
		assertEquals(HclLexer.Mode.HEREDOC, atEnd("x = <<EOT\n$").mode());
		assertEquals(HclLexer.Mode.HEREDOC, atEnd("x = <<EOT\n%").mode());
		assertEquals(HclLexer.Mode.HEREDOC, atEnd("x = <<EOT\n$$").mode());
		assertNotNull(atEnd("x = \"$"));
		assertTrue(atEnd("x =").exprPosition());
	}

	@Test
	// r[verify assist.lexer-no-throw]
	void lookaheadUsesCharactersPastTheScanLimit() {
		String escaped = "x = \"$${a}\"";
		int dollar = escaped.indexOf('$');
		assertEquals(HclLexer.Mode.STRING, scan(escaped, dollar + 1).mode());
		assertEquals(HclLexer.Mode.STRING, scan(escaped, dollar + 2).mode());
		assertEquals(HclLexer.Mode.CODE, atEnd(escaped).mode());
		assertTrue(atEnd(escaped).exprPosition());

		String interp = "x = \"${a}\"";
		int open = interp.indexOf('$');
		HclLexer afterDollar = scan(interp, open + 1);
		assertEquals(HclLexer.Mode.CODE, afterDollar.mode());
		assertTrue(afterDollar.exprPosition());
		HclLexer inside = scan(interp, open + 2);
		assertEquals(HclLexer.Mode.CODE, inside.mode());
		assertTrue(inside.exprPosition());

		String slash = "x = 1 // c";
		assertEquals(HclLexer.Mode.CODE, scan(slash, slash.indexOf('/')).mode());
		assertEquals(HclLexer.Mode.COMMENT, scan(slash, slash.indexOf('/') + 1).mode());

		String block = "x = 1 /* c */";
		assertEquals(HclLexer.Mode.COMMENT, scan(block, block.indexOf("/*") + 1).mode());
		assertEquals(HclLexer.Mode.COMMENT, scan(block, block.indexOf("/*") + 2).mode());

		String heredoc = "x = <<EOT\nbody\nEOT\n";
		assertEquals(HclLexer.Mode.CODE, scan(heredoc, heredoc.indexOf('<') + 1).mode());
		assertEquals(HclLexer.Mode.HEREDOC, scan(heredoc, heredoc.indexOf('\n') + 2).mode());
	}

	@Test
	@Timeout(2)
	void blockCommentCloseAdvancesPastTheSlash() {
		String text = "/*ab*/x = 1";
		HclLexer lx = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertTrue(lx.exprPosition());
		assertEquals(HclLexer.Mode.COMMENT, scan(text, 5).mode());
		assertEquals(HclLexer.Mode.CODE, scan("/*ab*/", 6).mode());
		String after = "/*c*/resource \"a\" \"b\" {\n  n = 1\n}";
		assertEquals("resource", scan(after, after.lastIndexOf('}')).currentBlock().type);
	}

	@Test
	@Timeout(2)
	void unterminatedStringNewlineStartsAFreshStatement() {
		String text = "resource \"a\" \"b\" {\n  x = \"unterminated\n  y = 1\n}";
		Rec rec = new Rec();
		HclLexer.scan(text, text.length(), rec);
		assertEquals(List.of(
				"open resource[a, b] d0 @" + text.indexOf('{'),
				"attr resource x @" + (text.indexOf('=') + 1),
				"attr resource y @" + (text.lastIndexOf('=') + 1),
				"close resource[a, b] @" + text.indexOf('}')), rec.ev);

		String recovered = "x = \"abc\ny = 2";
		HclLexer lx = atEnd(recovered);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertTrue(lx.exprPosition());
	}

	@Test
	void closedStringClearsTheBufferBeforeTheNextLabel() {
		String text = "resource \"one\" \"two\" {\n  n = 1\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals(List.of("one", "two"), lx.currentBlock().labels);
		assertEquals("attr resource n @" + (text.indexOf("n =") + 3), rec.ev.get(1));
	}

	@Test
	void heredocMarkerAtEndOfFileWithoutNewlineStillCloses() {
		String text = "x = <<EOT\nbody\nEOT";
		HclLexer lx = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertFalse(lx.exprPosition());

		String indented = "x = <<-EOT\n  body\n  EOT";
		HclLexer ind = atEnd(indented);
		assertEquals(HclLexer.Mode.CODE, ind.mode());
		assertFalse(ind.exprPosition());
	}

	@Test
	void cursorOnTheNewlineAfterAHeredocEndsTheAssignment() {
		String text = "x = <<EOT\nbody\nEOT\n";
		int newlineAfterMarker = text.length() - 1;
		assertEquals('\n', text.charAt(newlineAfterMarker));
		HclLexer atMarkerEnd = scan(text, newlineAfterMarker);
		assertEquals(HclLexer.Mode.CODE, atMarkerEnd.mode());
		assertFalse(atMarkerEnd.exprPosition());

		HclLexer afterNewline = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, afterNewline.mode());
		assertFalse(afterNewline.exprPosition());
	}

	@Test
	void heredocInterpolationAndEscapesMatchTheStringRules() {
		String dollar = "x = <<EOT\n$${a}\nEOT\n";
		assertEquals(HclLexer.Mode.HEREDOC, scan(dollar, dollar.indexOf("$${") + 2).mode());
		assertEquals(HclLexer.Mode.HEREDOC, scan(dollar, dollar.indexOf('a')).mode());

		String pct = "x = <<EOT\n%%{a}\nEOT\n";
		assertEquals(HclLexer.Mode.HEREDOC, scan(pct, pct.indexOf("%%{") + 2).mode());

		String real = "x = <<EOT\n${a}\nEOT\n";
		HclLexer in = scan(real, real.indexOf('a') + 1);
		assertEquals(HclLexer.Mode.CODE, in.mode());
		assertTrue(in.exprPosition());
		assertEquals(HclLexer.Mode.HEREDOC, scan(real, real.indexOf('}') + 1).mode());
		assertEquals(HclLexer.Mode.CODE, atEnd(real).mode());

		String nested = "x = <<OUT\n${ <<IN\nz\nIN\n }\nOUT\n";
		assertEquals(HclLexer.Mode.CODE, atEnd(nested).mode());
	}

	@Test
	@Timeout(2)
	void heredocMarkerLineHonorsTheScanLimitAndCarriageReturn() {
		String text = "x = <<EOT\nbody\nEOT\n";
		int marker = text.lastIndexOf("EOT");
		assertEquals(HclLexer.Mode.HEREDOC, scan(text, marker).mode());
		assertEquals(HclLexer.Mode.HEREDOC, scan(text, marker + 2).mode());
		assertEquals(HclLexer.Mode.CODE, scan(text, marker + 3).mode());

		String cr = "x = <<EOT\r\nbody\nEOT\n";
		assertEquals(HclLexer.Mode.CODE, scan(cr, cr.indexOf('\r') + 1).mode());
		assertEquals(HclLexer.Mode.HEREDOC, scan(cr, cr.indexOf('\n') + 2).mode());
		assertEquals(HclLexer.Mode.CODE, atEnd(cr).mode());

		String dash = "x = <<-EOF\n  hi\n  EOF\n";
		assertEquals(HclLexer.Mode.HEREDOC, scan(dash, dash.indexOf('\n') + 1).mode());
		assertEquals(HclLexer.Mode.HEREDOC, scan(dash, dash.indexOf("hi") + 1).mode());
		assertEquals(HclLexer.Mode.CODE, atEnd(dash).mode());
	}

	@Test
	void sameLineBracesResetTheStatement() {
		String open = "resource \"a\" \"b\" { x = 1 }";
		Rec openRec = new Rec();
		HclLexer.scan(open, open.length(), openRec);
		assertEquals(List.of(
				"open resource[a, b] d0 @" + open.indexOf('{'),
				"attr resource x @" + (open.indexOf('=') + 1),
				"close resource[a, b] @" + open.indexOf('}')), openRec.ev);

		String nested = "resource \"a\" \"b\" { n { } x = 1 }";
		Rec nestedRec = new Rec();
		HclLexer.scan(nested, nested.length(), nestedRec);
		assertTrue(nestedRec.ev.contains("attr resource x @" + (nested.lastIndexOf('=') + 1)), nestedRec.ev.toString());
		assertNull(atEnd(nested).currentBlock());
	}

	@Test
	void objectConstructorDepthAndPushAreVisibleToTheHandler() {
		String text = "resource \"a\" \"b\" {\n  t = {\n    k = 1\n  }\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.length(), rec);
		assertNull(lx.currentBlock());
		assertEquals("open resource[a, b] d0 @" + text.indexOf('{'), rec.ev.get(0));
		assertTrue(rec.ev.contains("attr resource t @" + (text.indexOf("t =") + 3)), rec.ev.toString());

		final int[] objectDepth = { -99 };
		HclLexer.scan("x = { a = 1 }", "x = { a = 1 }".length(), new HclLexer.Handler() {
			@Override
			public void blockOpen(HclLexer.Block b, int pos) {
				if (b.type == null) {
					objectDepth[0] = b.depth;
				}
			}
		});
		// object constructors are not real blocks, so the handler never sees them
		assertEquals(-99, objectDepth[0]);

		HclLexer inObject = scan("x = {\n  a = ", "x = {\n  a = ".length());
		assertTrue(inObject.exprPosition());
		assertNull(inObject.currentBlock());
	}

	@Test
	void parenthesesWithoutAssignAreAnExpression() {
		String text = "resource \"a\" \"b\" {\n  foo(";
		HclLexer open = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, open.mode());
		assertTrue(open.exprPosition());
		assertEquals("resource", open.currentBlock().type);

		String closed = "resource \"a\" \"b\" {\n  foo() ";
		HclLexer after = atEnd(closed);
		assertFalse(after.exprPosition());

		String extra = "resource \"a\" \"b\" {\n  )(";
		assertTrue(atEnd(extra).exprPosition());

		String brackets = "resource \"a\" \"b\" {\n  foo[";
		assertTrue(atEnd(brackets).exprPosition());
		assertFalse(atEnd("resource \"a\" \"b\" {\n  foo[] ").exprPosition());
	}

	@Test
	void equalsEqualsLooksAtTheNextCharacterOnly() {
		String eq = "resource \"a\" \"b\" {\n  x ==";
		assertFalse(atEnd(eq).exprPosition());
		String assign = "resource \"a\" \"b\" {\n  x =";
		assertTrue(atEnd(assign).exprPosition());
		String arrow = "resource \"a\" \"b\" {\n  x =>";
		assertFalse(atEnd(arrow).exprPosition());
	}

	@Test
	void columnZeroKeywordRecoveryReportsCloseAndClearsInterpolation() {
		String text = "resource \"a\" \"b\" {\n  x = \"${var.n\nresource \"t\" \"z\" {\n  y = 1\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals("resource", lx.currentBlock().type);
		assertEquals(List.of("t", "z"), lx.currentBlock().labels);
		assertEquals(0, lx.currentBlock().depth);
		assertTrue(rec.ev.stream().anyMatch(s -> s.startsWith("close resource[a, b]")), rec.ev.toString());
		assertTrue(rec.ev.contains("attr resource y @" + (text.lastIndexOf('=') + 1)), rec.ev.toString());

		String top = "resource \"a\" \"b\" {\n";
		HclLexer still = atEnd(top);
		assertEquals(1, still.blockStack().size());
	}

	@Test
	@Timeout(2)
	void unterminatedInterpolationUnwindsOnTheNewlineOnly() {
		String live = "x = \"pre-${var.alpha} post\"";
		HclLexer inside = scan(live, live.indexOf("alpha") + 5);
		assertEquals(HclLexer.Mode.CODE, inside.mode());
		assertTrue(inside.exprPosition());

		String broken = "x = \"pre-${var.alpha\ny = 1";
		HclLexer recovered = atEnd(broken);
		assertEquals(HclLexer.Mode.CODE, recovered.mode());
		assertTrue(recovered.exprPosition());
		assertNull(recovered.currentBlock());

		String nested = "resource \"a\" \"b\" {\n  x = \"pre-${var.n\n  y = 2\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(nested, nested.lastIndexOf('}'), rec);
		assertEquals("resource", lx.currentBlock().type);
		assertTrue(rec.ev.contains("attr resource y @" + (nested.lastIndexOf('=') + 1)), rec.ev.toString());
	}

	@Test
	void interpolationInsideANestedObjectStaysAnExpression() {
		String text = "x = \"${ { a = ";
		HclLexer lx = atEnd(text);
		assertEquals(HclLexer.Mode.CODE, lx.mode());
		assertTrue(lx.exprPosition());

		String call = "x = \"${ foo(";
		assertTrue(atEnd(call).exprPosition());

		String plain = "x = \"${ foo";
		assertTrue(atEnd(plain).exprPosition());
	}

	@Test
	@Timeout(2)
	void closingInterpolationBraceAdvancesAndRestoresTheHeredoc() {
		String text = "x = <<EOT\n${a}tail\nEOT\n";
		int afterBrace = text.indexOf('}') + 1;
		assertEquals(HclLexer.Mode.HEREDOC, scan(text, afterBrace).mode());
		assertEquals(HclLexer.Mode.HEREDOC, scan(text, text.indexOf("tail") + 2).mode());
		assertEquals(HclLexer.Mode.CODE, atEnd(text).mode());
		assertFalse(atEnd(text).exprPosition());
	}

	@Test
	void objectConstructorIsPushedSoAClosingBraceDoesNotEndTheResource() {
		String text = "resource \"a\" \"b\" {\n  t = { k = 1 }\n  n = 2\n}";
		Rec rec = new Rec();
		HclLexer lx = HclLexer.scan(text, text.lastIndexOf('}'), rec);
		assertEquals("resource", lx.currentBlock().type);
		assertTrue(rec.ev.contains("attr resource n @" + (text.lastIndexOf('=') + 1)), rec.ev.toString());
	}

	@Test
	void aNormalNewlineDoesNotUnwindAnOpenBlock() {
		String text = "resource \"a\" \"b\" {\n  n = 1\n}";
		HclLexer lx = scan(text, text.lastIndexOf('}'));
		assertEquals("resource", lx.currentBlock().type);
		assertEquals(1, lx.blockStack().size());
	}

	@Test
	void identifierPastTheCursorIsNotACompletedToken() {
		String text = "resource \"a\" \"b\" {\n  bucket = 1\n}";
		int mid = text.indexOf("bucket") + 3;
		HclLexer lx = scan(text, mid);
		assertFalse(lx.exprPosition());
		assertEquals("resource", lx.currentBlock().type);

		String header = "locals { a = 1 }";
		assertEquals("locals", scan(header, header.length() - 1).currentBlock().type);
	}

	@Test
	void emptyQuotedLabelStillOpensABlock() {
		String text = "resource \"\" \"n\" {\n  x = 1\n}";
		HclLexer lx = scan(text, text.lastIndexOf('}'));
		assertEquals("resource", lx.currentBlock().type);
		assertEquals("", lx.currentBlock().labels.get(0));
		assertEquals("n", lx.currentBlock().labels.get(1));
	}

	@Test
	void topLevelKeywordNeedsAQuoteOrBraceAfterTheName() {
		String kept = "resource \"a\" \"b\" {\nx = 1\nresourceX \"z\" {\n";
		HclLexer lx = atEnd(kept);
		assertEquals("resourceX", lx.currentBlock().type);
		assertEquals("resource", lx.currentBlock().parent.type);
		assertEquals(List.of("a", "b"), lx.currentBlock().parent.labels);

		String locals = "locals {\n  a = 1\n";
		assertEquals("locals", atEnd(locals).currentBlock().type);
	}
}
