package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HclLexerTest {

	private static HclLexer at(String s) {
		int c = s.indexOf('§');
		String t = s.replace("§", "");
		return HclLexer.scan(t, c, null);
	}

	@Test
	void codeAfterAssign() {
		HclLexer l = at("resource \"a\" \"b\" {\n  x = var.§\n}");
		assertEquals(HclLexer.Mode.CODE, l.mode());
		assertTrue(l.exprPosition());
		assertEquals("resource", l.currentBlock().type);
		assertEquals("b", l.currentBlock().labels.get(1));
	}

	@Test
	void argumentNamePositionIsNotExpression() {
		HclLexer l = at("resource \"a\" \"b\" {\n  buck§\n}");
		assertFalse(l.exprPosition());
	}

	@Test
	void commentsAndStringsAreNotCode() {
		assertEquals(HclLexer.Mode.COMMENT, at("# var.§").mode());
		assertEquals(HclLexer.Mode.COMMENT, at("x = 1 // var.§").mode());
		assertEquals(HclLexer.Mode.COMMENT, at("/* var.\n var.§ */").mode());
		assertEquals(HclLexer.Mode.CODE, at("/* c */ x = var.§").mode());
		assertEquals(HclLexer.Mode.STRING, at("x = \"hello var.§\"").mode());
	}

	@Test
	void interpolationInsideStringIsCode() {
		HclLexer l = at("x = \"name-${var.§}\"");
		assertEquals(HclLexer.Mode.CODE, l.mode());
		assertTrue(l.exprPosition());
		HclLexer after = at("x = \"name-${var.a} text §\"");
		assertEquals(HclLexer.Mode.STRING, after.mode());
	}

	@Test
	void escapedInterpolationIsText() {
		assertEquals(HclLexer.Mode.STRING, at("x = \"$${var.§}\"").mode());
	}

	@Test
	void heredocTextAndInterpolation() {
		String h = "x = <<EOT\nline var.\nline ${var.§}\nEOT\n";
		assertEquals(HclLexer.Mode.CODE, at(h).mode());
		assertEquals(HclLexer.Mode.HEREDOC, at("x = <<EOT\nline var.§\nEOT\n").mode());
		// after the heredoc ends we are in code again
		assertEquals(HclLexer.Mode.CODE, at("x = <<-EOT\n  text\n  EOT\ny = var.§").mode());
	}

	@Test
	void unterminatedStringDoesNotHideTheRestOfTheFile() {
		HclLexer l = at("x = \"abc\ny = var.§");
		assertEquals(HclLexer.Mode.CODE, l.mode());
		assertTrue(l.exprPosition());
	}

	@Test
	void objectAndListValuesAreExpressions() {
		assertTrue(at("x = {\n  a = 1\n  b = §\n}").exprPosition());
		assertTrue(at("x = [\n  var.a,\n  §\n]").exprPosition());
		assertTrue(at("x = foo(\n  §\n)").exprPosition());
	}

	@Test
	void nestedBlocksAreTracked() {
		HclLexer l = at("resource \"aws_instance\" \"web\" {\n  provisioner \"local-exec\" {\n    command = self.§\n  }\n}");
		assertEquals(2, l.blockStack().size());
		assertEquals("provisioner", l.currentBlock().type);
		assertEquals("resource", l.currentBlock().parent.type);
	}

	@Test
	void braceAfterAssignIsObjectNotBlock() {
		HclLexer l = at("locals {\n  t = {\n    a = §\n  }\n}");
		assertEquals("locals", l.currentBlock().type);
	}


	@Test
	void unterminatedInterpolationRecoversOnTheNextLine() {
		HclLexer l = at("v9 = \"pre-${var.alpha\nresource \"t\" \"z\" {\n  provisioner \"p\" {\n    c = self.§");
		assertEquals(2, l.blockStack().size());
		assertEquals("provisioner", l.currentBlock().type);
		assertEquals("z", l.currentBlock().parent.labels.get(1));
	}

	@Test
	void aTopLevelBlockInColumnZeroClosesBlocksLeftOpenWhileTyping() {
		HclLexer l = at("resource \"a\" \"b\" {\n  x = 1\nresource \"t\" \"z\" {\n  c = self.§");
		assertEquals(1, l.blockStack().size());
		assertEquals("z", l.currentBlock().labels.get(1));
		assertEquals(0, l.currentBlock().depth);
	}

	@Test
	void indentedKeywordsDoNotCloseBlocks() {
		HclLexer l = at("resource \"a\" \"b\" {\n  data \"x\" {\n    c = §");
		assertEquals(2, l.blockStack().size());
	}

	@Test
	// r[verify assist.lexer-no-throw]
	void lexerNeverThrowsOnGarbage() {
		String junk = "}}}{{ \"\"\" ${ ${ <<< <<A\n  /* # // \\ \" ] ) [ ( = == => $${ %{ ";
		for (int i = 0; i <= junk.length(); i++) {
			assertNotNull(HclLexer.scan(junk, i, null));
		}
		assertNull(HclLexer.scan("", 0, null).currentBlock());
	}
}
