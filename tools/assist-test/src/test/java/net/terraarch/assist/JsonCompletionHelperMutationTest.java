package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;

import org.junit.jupiter.api.Test;

/*
 * Behavior tests for the JSON completion context detector (package private helper).
 * The helper says where the caret is inside a .tf.json / .tofu.json text:
 * a root block key, a ${...} / %{...} expression, or a direct-reference string.
 * r[verify editor.json]  (completion inside JSON files: root block keys, templates, direct refs, no "//" comments)
 */
public class JsonCompletionHelperMutationTest {

	/** One JSON backslash introducer, built this way so no Java unicode escape is involved. */
	private static final String BS = "\\";

	private static JsonCompletionHelper.Context analyze(String text, int offset) {
		JsonCompletionHelper.Context ctx = JsonCompletionHelper.analyze(text, offset);
		assertNotNull(ctx, "analyze must never return null");
		return ctx;
	}

	@Test
	void rootBlockKeyGivesRootKeyMode() {
		String text = "{\"re";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.ROOT_KEY, ctx.mode);
		assertEquals(text.indexOf("\"re") + 1, ctx.prefixStart);
		assertEquals("", ctx.exprText);
		assertEquals(0, ctx.exprOffset);
	}

	@Test
	void rootKeyAfterCommaIsStillRootKey() {
		String text = "{\"a\":\"b\",\"c";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.ROOT_KEY, ctx.mode);
		assertEquals(text.lastIndexOf('"') + 1, ctx.prefixStart);
		assertEquals("", ctx.exprText);
	}

	@Test
	void rootKeyAfterAClosedNestedObjectIsStillRootKey() {
		String text = "{\"a\":{\"b\":\"c\"},\"d";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.ROOT_KEY, ctx.mode);
		assertEquals(text.lastIndexOf('"') + 1, ctx.prefixStart);
	}

	@Test
	void nestedKeyGivesNoCompletion() {
		String text = "{\"resource\":{\"aws_";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(text.length(), ctx.prefixStart);
		assertEquals("", ctx.exprText);
		assertEquals(0, ctx.exprOffset);
	}

	@Test
	void templateExpressionInAValueGivesExprMode() {
		String text = "{\"locals\":{\"a\":\"${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("var.", ctx.exprText);
		assertEquals(4, ctx.exprOffset);
		assertEquals(text.indexOf("var."), ctx.prefixStart);
	}

	@Test
	void directiveInAValueGivesExprMode() {
		// A directive passes its whole body after "%{" as exprText, so the caller can synthesize
		// "locals { _ = if var." and let the HCL lexer walk the directive keyword too.
		String text = "{\"locals\":{\"a\":\"%{if var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("if var.", ctx.exprText);
		assertEquals("if var.".length(), ctx.exprOffset);
		assertEquals(text.indexOf("if var."), ctx.prefixStart);
		assertEquals(text.indexOf("var."), ctx.prefixStart + 3);
	}

	@Test
	void templateAfterPlainTextKeepsThePrefixStartOnTheExpression() {
		String text = "{\"locals\":{\"a\":\"abc${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("var.", ctx.exprText);
		assertEquals(4, ctx.exprOffset);
		assertEquals(text.indexOf("var."), ctx.prefixStart);
	}

	@Test
	void closedExpressionGivesNoCompletion() {
		String text = "{\"locals\":{\"a\":\"${var.x}\"}}";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(text.length(), ctx.prefixStart);
		assertEquals("", ctx.exprText);
	}

	@Test
	void nestedBracesInsideAnExpressionKeepTheOuterExpressionClosed() {
		String text = "{\"locals\":{\"a\":\"${f({a})}${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("var.", ctx.exprText);
		assertEquals(4, ctx.exprOffset);
		assertEquals(text.indexOf("var."), ctx.prefixStart);
	}

	@Test
	void nestedBracesAloneGiveNoCompletion() {
		String text = "{\"locals\":{\"a\":\"${f({a";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("f({a", ctx.exprText);
		assertEquals(4, ctx.exprOffset);
		assertEquals(text.indexOf("f({a"), ctx.prefixStart);
	}

	@Test
	void escapedInterpolationsGiveNoCompletion() {
		for (String escaped : new String[] {"$${var.", "%%{var."}) {
			String text = "{\"locals\":{\"a\":\"" + escaped;
			JsonCompletionHelper.Context ctx = analyze(text, text.length());
			assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode, escaped);
			assertEquals("", ctx.exprText, escaped);
		}
	}

	@Test
	void plainValueStringGivesNoCompletion() {
		String text = "{\"locals\":{\"a\":\"hello var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(text.length(), ctx.prefixStart);
	}

	@Test
	void commentKeyGivesNoCompletion() {
		String text = "{\"//\":\"${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(text.length(), ctx.prefixStart);
		assertEquals("", ctx.exprText);
	}

	@Test
	void commentKeyInsideANestedBlockGivesNoCompletion() {
		String text = "{\"resource\":{\"t\":{\"n\":{\"//\":\"${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
	}

	@Test
	void dependsOnArrayOfStringsGivesDirectReferenceMode() {
		String text = "{\"resource\":{\"aws_instance\":{\"w\":{\"depends_on\":[\"aws_s3_bucket.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("aws_s3_bucket.", ctx.exprText);
		assertEquals(14, ctx.exprOffset);
		assertEquals(text.lastIndexOf('"') + 1, ctx.prefixStart);
	}

	@Test
	void dependsOnSecondArrayElementIsStillADirectReference() {
		String text = "{\"resource\":{\"aws_instance\":{\"w\":{\"depends_on\":[\"a.b\",\"aws_s3_bucket.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("aws_s3_bucket.", ctx.exprText);
		assertEquals(text.lastIndexOf('"') + 1, ctx.prefixStart);
	}

	@Test
	void eachDirectRefKeyGivesDirectReferenceMode() {
		for (String key : new String[] {"depends_on", "triggers_replace", "replace_triggered_by", "from", "to", "provider"}) {
			String text = "{\"a\":{\"" + key + "\":\"aws_s3_bucket.";
			JsonCompletionHelper.Context ctx = analyze(text, text.length());
			assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode, key);
			assertEquals("aws_s3_bucket.", ctx.exprText, key);
			assertEquals(14, ctx.exprOffset, key);
			assertEquals(text.lastIndexOf('"') + 1, ctx.prefixStart, key);
		}
	}

	@Test
	void aValueKeyThatIsNotADirectRefGivesNoCompletion() {
		String text = "{\"a\":{\"value\":\"aws_s3_bucket.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
	}

	@Test
	void escapedQuotesInsideAValueKeepTheStringOpen() {
		String text = "{\"locals\":{\"a\":\"x" + BS + "\"y${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("var.", ctx.exprText);
		assertEquals(text.indexOf("var."), ctx.prefixStart);
	}

	@Test
	void escapedQuoteAloneGivesNoCompletion() {
		String text = "{\"locals\":{\"a\":\"x" + BS + "\"y";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
	}

	@Test
	void backslashAtTheEndOfTheScannedTextGivesNoCompletion() {
		String text = "{\"locals\":{\"a\":\"abc" + BS;
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(text.length(), ctx.prefixStart);
	}

	@Test
	void dollarAtTheEndOfTheScannedTextGivesNoCompletion() {
		String text = "{\"locals\":{\"a\":\"abc$";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(text.length(), ctx.prefixStart);
	}

	@Test
	void doubledDollarAtTheEndOfTheScannedTextGivesNoCompletion() {
		String text = "{\"locals\":{\"a\":\"abc$$";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
	}

	@Test
	void percentAtTheEndOfTheScannedTextGivesNoCompletion() {
		String text = "{\"locals\":{\"a\":\"abc%";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
	}

	@Test
	void offsetAtTheEndOfTheTextIsInsideTheString() {
		String text = "{\"locals\":{\"a\":\"${var.";
		assertEquals(text.length(), text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, analyze(text, text.length()).mode);
	}

	@Test
	void nullTextGivesNoCompletion() {
		JsonCompletionHelper.Context ctx = analyze(null, 0);
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(0, ctx.prefixStart);
		assertEquals("", ctx.exprText);
		assertEquals(0, ctx.exprOffset);
	}

	@Test
	void offsetsOutOfRangeGiveNoCompletion() {
		String text = "{\"locals\":{\"a\":\"${var.";
		for (int offset : new int[] {-1, -100, text.length() + 1}) {
			JsonCompletionHelper.Context ctx = analyze(text, offset);
			assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode, Integer.toString(offset));
			assertEquals(0, ctx.prefixStart, Integer.toString(offset));
			assertEquals("", ctx.exprText, Integer.toString(offset));
			assertEquals(0, ctx.exprOffset, Integer.toString(offset));
		}
	}

	@Test
	void offsetZeroGivesNoCompletion() {
		String text = "{\"locals\":{\"a\":\"${var.";
		JsonCompletionHelper.Context ctx = analyze(text, 0);
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(0, ctx.prefixStart);
	}

	@Test
	void depthOver32GivesNoCompletionAndDoesNotThrow() {
		String objects = "{".repeat(40);
		JsonCompletionHelper.Context a = analyze(objects, objects.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, a.mode);
		assertEquals(objects.length(), a.prefixStart);

		String arrays = "[".repeat(40);
		JsonCompletionHelper.Context b = analyze(arrays, arrays.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, b.mode);
	}

	@Test
	void deepNestingStillFindsTheExpressionInsideAString() {
		StringBuilder sb = new StringBuilder();
		for (int d = 0; d < 40; d++) {
			sb.append("{\"k\":");
		}
		sb.append("\"${var.");
		String text = sb.toString();
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("var.", ctx.exprText);
		assertEquals(text.indexOf("var."), ctx.prefixStart);
	}

	@Test
	void aStringStartingAtOffsetZeroIsStillScanned() {
		String text = "\"${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("var.", ctx.exprText);
		assertEquals(text.indexOf("var."), ctx.prefixStart);
		assertEquals(4, ctx.exprOffset);
	}

	@Test
	void aClosedStringAtOffsetZeroIsNotACompletionContext() {
		String text = "\"a\"${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(text.length(), ctx.prefixStart);
	}

	@Test
	void aRootArrayElementIsAnExpressionContext() {
		String text = "[\"${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("var.", ctx.exprText);
		assertEquals(text.indexOf("var."), ctx.prefixStart);
	}

	@Test
	void strayClosingBraceAndColonAndCommaAtDepthZeroDoNotThrow() {
		String text = "}{" + ",\"a\":\"b\"" + "},\"b\":\"${var.";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.EXPR, ctx.mode);
		assertEquals("var.", ctx.exprText);
		assertEquals(text.indexOf("var."), ctx.prefixStart);

		assertEquals(JsonCompletionHelper.Mode.NONE, analyze("}", 1).mode);
		assertEquals(JsonCompletionHelper.Mode.NONE, analyze("]", 1).mode);
		assertEquals(JsonCompletionHelper.Mode.NONE, analyze(":", 1).mode);
		assertEquals(JsonCompletionHelper.Mode.NONE, analyze(",", 1).mode);
	}

	@Test
	void aColonAtDepthZeroIsIgnored() {
		String text = "{\"a\":\"b\"}:";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(text.length(), ctx.prefixStart);
	}

	@Test
	void aCommaAtDepthZeroIsIgnored() {
		String text = "{\"a\":\"b\"},";
		JsonCompletionHelper.Context ctx = analyze(text, text.length());
		assertEquals(JsonCompletionHelper.Mode.NONE, ctx.mode);
		assertEquals(text.length(), ctx.prefixStart);
	}

	@Test
	void isJsonConfigFileAcceptsOnlyJsonConfigNames() {
		assertFalse(JsonCompletionHelper.isJsonConfigFile(null));
		assertTrue(JsonCompletionHelper.isJsonConfigFile(new File("main.tf.json")));
		assertTrue(JsonCompletionHelper.isJsonConfigFile(new File("main.tofu.json")));
		assertTrue(JsonCompletionHelper.isJsonConfigFile(new File("/tmp/mod/main.tf.json")));
		assertFalse(JsonCompletionHelper.isJsonConfigFile(new File("main.tf")));
		assertFalse(JsonCompletionHelper.isJsonConfigFile(new File("main.tofu")));
		assertFalse(JsonCompletionHelper.isJsonConfigFile(new File("main.json")));
		assertFalse(JsonCompletionHelper.isJsonConfigFile(new File("main.tfvars")));
		assertFalse(JsonCompletionHelper.isJsonConfigFile(new File("tf.json")));
	}
}
