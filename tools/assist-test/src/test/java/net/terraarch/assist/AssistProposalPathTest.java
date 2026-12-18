package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * ContentAssistProcessor needs Eclipse classes. This test calls
 * AssistProposalPath.choose, which is the decision the processor uses after
 * CompletionEngine.compute.
 */
class AssistProposalPathTest {

	private static AssistProposalPath.Choice path(String marked) {
		int offset = marked.indexOf('§');
		String text = marked.replace("§", "");
		CompletionEngine.Result r = new CompletionEngine(SchemaSource.NONE).compute(text, offset, null);
		return AssistProposalPath.choose(text, offset, r);
	}

	@Test
	// r[verify assist.code-only]
	void commentsStringsAndArgumentNamesGiveNoProposal() {
		assertEquals(AssistProposalPath.Choice.NONE, path("# x = var.§"));
		assertEquals(AssistProposalPath.Choice.NONE, path("x = 1 // var.§"));
		assertEquals(AssistProposalPath.Choice.NONE, path("/* var.§ */"));
		assertEquals(AssistProposalPath.Choice.NONE, path("x = \"plain var.§\""));
		assertEquals(AssistProposalPath.Choice.NONE, path("resource \"a\" \"b\" {\n  buck§\n}"));
		assertEquals(AssistProposalPath.Choice.NONE, path("resource \"a\" \"b\" {\n  ami§ = 1\n}"));
	}

	@Test
	void expressionPositionsStayOnTheEngine() {
		assertEquals(AssistProposalPath.Choice.ENGINE, path("x = var.§"));
		CompletionEngine.Result r = new CompletionEngine(SchemaSource.NONE).compute("x = var.", 8, null);
		assertTrue(r.recognized);
		assertEquals(AssistProposalPath.Choice.ENGINE, AssistProposalPath.choose("x = var.", 8, r));
	}

	@Test
	void topLevelBlockTypeNameKeepsTheOlderPath() {
		String marked = "prov§";
		int offset = marked.indexOf('§');
		String text = marked.replace("§", "");
		HclLexer lx = HclLexer.scan(text, offset, null);
		assertTrue(lx.inCode());
		assertFalse(lx.exprPosition());
		assertEquals(null, lx.currentBlock());
		CompletionEngine.Result r = new CompletionEngine(SchemaSource.NONE).compute(text, offset, null);
		assertFalse(r.recognized);
		assertEquals(AssistProposalPath.Choice.LEGACY, AssistProposalPath.choose(text, offset, r));
	}

	@Test
	void nestedBlockTypeNameInsideABlockGivesNoProposal() {
		// The lexer cannot tell a nested block type from an argument name.
		assertEquals(AssistProposalPath.Choice.NONE, path("resource \"a\" \"b\" {\n  version§\n}"));
	}
}
