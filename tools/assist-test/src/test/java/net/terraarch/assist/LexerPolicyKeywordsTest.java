package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Terraform policy blocks close a block that was left open while typing. */
// r[verify assist.top-keywords]
class LexerPolicyKeywordsTest {

	private static String afterUnclosed(String header) {
		String s = "resource_policy \"a\" \"b\" {\n  enforce {\n" + header + "\n  x = @\n";
		int c = s.indexOf('@');
		HclLexer l = HclLexer.scan(s.replace("@", ""), c, null);
		HclLexer.Block b = l.currentBlock();
		return b == null ? "none" : b.type + "@" + b.depth;
	}

	@Test
	void policyRecovers() {
		assertEquals("policy@0", afterUnclosed("policy {"));
	}

	@Test
	void resourcePolicyRecovers() {
		assertEquals("resource_policy@0", afterUnclosed("resource_policy \"a\" \"b\" {"));
	}

	@Test
	void providerPolicyRecovers() {
		assertEquals("provider_policy@0", afterUnclosed("provider_policy \"aws\" \"b\" {"));
	}

	@Test
	void modulePolicyRecovers() {
		assertEquals("module_policy@0", afterUnclosed("module_policy \"*\" \"b\" {"));
	}

	@Test
	void inputRecovers() {
		assertEquals("input@0", afterUnclosed("input \"env\" {"));
	}

	@Test
	void nestedEnforceDoesNotResetToTopLevel() {
		assertEquals("enforce@2", afterUnclosed("enforce {"));
	}
}

