/*
 * Chooses the content assist path after the completion engine returns.
 * Comments, plain strings, and argument names get no proposal.
 */
package net.terraarch.assist;

/**
 * Pure Java decision used by ContentAssistProcessor. The engine owns a
 * recognized position. A comment, a plain string, a heredoc, or an argument
 * name inside a block gets no proposal. A top-level block type name keeps
 * the older proposal path, because the lexer can tell that case from an
 * argument name: currentBlock is null at the top level.
 */
public final class AssistProposalPath {

	public enum Choice { ENGINE, NONE, LEGACY }

	private AssistProposalPath() {
	}

	/**
	 * @param text    the document text, or null
	 * @param offset  the cursor offset
	 * @param result  the engine result, or null when the engine did not finish
	 */
	// r[impl assist.code-only]
	public static Choice choose(String text, int offset, CompletionEngine.Result result) {
		if (result != null && result.recognized) {
			return Choice.ENGINE;
		}
		if (text == null) {
			return Choice.LEGACY;
		}
		int at = Math.max(0, Math.min(offset, text.length()));
		HclLexer lx = HclLexer.scan(text, at, null);
		if (!lx.inCode()) {
			return Choice.NONE;
		}
		if (!lx.exprPosition() && lx.currentBlock() != null) {
			return Choice.NONE;
		}
		return Choice.LEGACY;
	}
}
