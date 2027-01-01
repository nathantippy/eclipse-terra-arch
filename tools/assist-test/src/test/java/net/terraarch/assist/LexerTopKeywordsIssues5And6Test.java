package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * When a block is left open while typing, a new top-level block at column 0
 * closes it. The newer block keywords must take part in that recovery.
 */
// r[verify assist.top-keywords]
class LexerTopKeywordsIssues5And6Test {

	private static String blockAfterUnclosed(String keyword, String header) {
		String s = "resource \"a\" \"b\" {\n" + header + "\n  x = @\n";
		int c = s.indexOf('@');
		HclLexer l = HclLexer.scan(s.replace("@", ""), c, null);
		HclLexer.Block b = l.currentBlock();
		return b == null ? "none" : b.type + "@" + b.depth;
	}

	@Test
	void knownKeywordRecovers() {
		assertEquals("check@0", blockAfterUnclosed("check", "check \"c\" {"));
	}

	@Test
	void ephemeralRecovers() {
		assertEquals("ephemeral@0", blockAfterUnclosed("ephemeral", "ephemeral \"random_password\" \"p\" {"));
	}

	@Test
	void actionRecovers() {
		assertEquals("action@0", blockAfterUnclosed("action", "action \"aws_lambda_invoke\" \"a\" {"));
	}

	@Test
	void listRecovers() {
		assertEquals("list@0", blockAfterUnclosed("list", "list \"aws_instance\" \"all\" {"));
	}

	@Test
	void languageRecovers() {
		assertEquals("language@0", blockAfterUnclosed("language", "language {"));
	}

	@Test
	void unknownWordDoesNotRecover() {
		assertEquals("frobnicate@1", blockAfterUnclosed("frobnicate", "frobnicate \"x\" {"));
	}
}
