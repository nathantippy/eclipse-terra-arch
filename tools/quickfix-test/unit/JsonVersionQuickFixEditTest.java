package net.terraarch.quickfix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;

// r[verify quickfix.versions] r[verify editor.json]
public class JsonVersionQuickFixEditTest {

	static String apply(String body, String provider, String version, boolean useNew) {
		JsonVersionQuickFixEdit.Edit e = JsonVersionQuickFixEdit.editFor(body, provider, version, useNew);
		return body.substring(0, e.offset) + e.newText + body.substring(e.offset + e.length);
	}

	static long lookup(JsonVersionQuickFixEdit.Facts f, String key) {
		byte[] k = key.getBytes(StandardCharsets.UTF_8);
		com.javanut.pronghorn.util.TrieParserReader r = new com.javanut.pronghorn.util.TrieParserReader();
		com.javanut.pronghorn.util.TrieParserReader.parseSetup(r, k, 0, k.length, Integer.MAX_VALUE);
		return com.javanut.pronghorn.util.TrieParserReader.parseNext(r, f.definedProviders, -1, -2);
	}

	static boolean valid(String text) {
		final boolean[] bad = { false };
		boolean ok = JsonConfigReader.read(text.getBytes(StandardCharsets.UTF_8), new JsonConfigSink() {
			@Override
			public void onError(String m, int a, int b, int l) {
				bad[0] = true;
			}
		});
		return ok && !bad[0];
	}

	static void check(String expected, String body, String provider, String version, boolean useNew) {
		String out = apply(body, provider, version, useNew);
		assertEquals(expected, out);
		assertTrue("result must be valid JSON: " + out, valid(out));
	}

	@Test
	public void terraformFixInsertsOrReplacesRequiredVersion() {
		check("{ \"terraform\": { \"required_version\": \"~> 1.0.0\" } }", "{}", null, "~> 1.0.0", false);
		check("{ \"terraform\": { \"required_version\": \"~> 1.0.0\" },\n  \"variable\": { \"x\": {} }\n}\n",
				"{\n  \"variable\": { \"x\": {} }\n}\n", null, "~> 1.0.0", false);
		check("{ \"terraform\": { \"required_version\": \"~> 1.0.0\" } }", "{ \"terraform\": {} }", null, "~> 1.0.0", false);
		check("{ \"terraform\": { \"required_version\": \"~> 1.0.0\", \"required_providers\": {} } }",
				"{ \"terraform\": { \"required_providers\": {} } }", null, "~> 1.0.0", false);
		check("{ \"terraform\": { \"required_version\": \"~> 0.15.0\" } }",
				"{ \"terraform\": { \"required_version\": \">= 1.0, < 2.0\" } }", null, "~> 0.15.0", false);
	}

	@Test
	public void terraformFixKeepsMultibyteTextAndCrlfAndUsesCharOffsets() {
		String body = "{\r\n  \"//\": \"caf\u00e9 \uD83D\uDE00\",\r\n  \"locals\": { \"a\": \"\u00e9\" }\r\n}\r\n";
		String out = apply(body, null, "~> 1.0.0", false);
		assertEquals("{ \"terraform\": { \"required_version\": \"~> 1.0.0\" },\r\n  \"//\": \"caf\u00e9 \uD83D\uDE00\",\r\n  \"locals\": { \"a\": \"\u00e9\" }\r\n}\r\n", out);
		assertTrue(valid(out));
		String body2 = "{ \"locals\": { \"\u00e9\": \"x\" }, \"terraform\": { \"required_version\": \"1.0\" } }";
		assertEquals("{ \"locals\": { \"\u00e9\": \"x\" }, \"terraform\": { \"required_version\": \"~> 1.0.0\" } }",
				apply(body2, null, "~> 1.0.0", false));
	}

	@Test
	public void providerFixHandlesMissingExistingStringAndObjectForms() {
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", \"version\": \"~> 5.0.0\" } } } }",
				"{}", "aws", "5.0.0", true);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }", "{}", "aws", "5.0.0", false);
		check("{ \"variable\": { \"x\": {} }, \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", \"version\": \"~> 5.0.0\" } }, \"required_version\": \">= 1\" } }",
				"{ \"variable\": { \"x\": {} }, \"terraform\": { \"required_version\": \">= 1\" } }", "aws", "5.0.0", true);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 5.0.0\", \"source\": \"hashicorp/aws\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\" } } } }", "aws", "5.0.0", true);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", \"version\": \"~> 5.0.0\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", \"version\": \">= 4\" } } } }", "aws", "5.0.0", true);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\", \"google\": {} } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": \">= 4\", \"google\": {} } } }", "aws", "5.0.0", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", \"version\": \"~> 5.0.0\" }, \"google\": {} } } }",
				"{ \"terraform\": { \"required_providers\": { \"google\": {} } } }", "aws", "5.0.0", true);
		check("{ \"terraform\": { \"required_version\": \"~> 1.0.0\", \"required_providers\": {}, \"x\": 1 } }",
				"{ \"terraform\": { \"required_providers\": {}, \"x\": 1 } }", null, "~> 1.0.0", false);
	}

	@Test
	public void providerVersionKeepsAnOperatorAndAddsTildeGreaterOtherwise() {
		assertEquals("~> 5.0.0", JsonVersionQuickFixEdit.providerConstraint("5.0.0"));
		assertEquals(">= 4", JsonVersionQuickFixEdit.providerConstraint(">= 4"));
		assertEquals("~> 4.0", JsonVersionQuickFixEdit.providerConstraint("~> 4.0"));
		assertEquals("!= 3", JsonVersionQuickFixEdit.providerConstraint("!= 3"));
		assertEquals("< 3", JsonVersionQuickFixEdit.providerConstraint("< 3"));
		assertEquals("= 3", JsonVersionQuickFixEdit.providerConstraint("= 3"));
		assertEquals("", JsonVersionQuickFixEdit.providerConstraint(""));
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \">= 4.0\" } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": \"1\" } } }", "aws", ">= 4.0", false);
	}

	@Test
	public void versionTextIsEscapedAsAJsonString() {
		assertEquals("a\\\"b\\\\c\\n\\t\\r\\b\\f\\u0001", JsonVersionQuickFixEdit.escapeJsonString("a\"b\\c\n\t\r\b\f\u0001"));
		assertEquals("", JsonVersionQuickFixEdit.escapeJsonString(null));
		assertEquals("~> 1.0.0", JsonVersionQuickFixEdit.escapeJsonString("~> 1.0.0"));
		String out = apply("{ \"terraform\": { \"required_version\": \"1\" } }", null, "a\"b\\c", false);
		assertEquals("{ \"terraform\": { \"required_version\": \"a\\\"b\\\\c\" } }", out);
		assertTrue(valid(out));
		String out2 = apply("{}", null, "x\ny", false);
		assertEquals("{ \"terraform\": { \"required_version\": \"x\\ny\" } }", out2);
		assertTrue(valid(out2));
	}

	@Test
	public void malformedJsonArrayTerraformAndNullInputGetNoChange() {
		String broken = "{ \"terraform\": {";
		JsonVersionQuickFixEdit.Edit e = JsonVersionQuickFixEdit.editFor(broken, null, "~> 1.0.0", false);
		assertEquals(0, e.offset);
		assertEquals(0, e.length);
		assertEquals("", e.newText);
		String arr = "{ \"terraform\": [ { \"required_version\": \"1\" } ] }";
		assertEquals(arr, apply(arr, "aws", "5.0.0", true));
		assertEquals(arr, apply(arr, null, "~> 1.0.0", false));
		e = JsonVersionQuickFixEdit.editFor(null, null, "~> 1.0.0", false);
		assertEquals("", e.newText);
		e = JsonVersionQuickFixEdit.editFor("{}", null, null, false);
		assertEquals("", e.newText);
		assertEquals("", apply("[]", null, "~> 1.0.0", false).equals("[]") ? "" : "changed");
	}

	@Test
	public void factsReportRequiredVersionAndVersionedProviders() {
		String json = "{ \"terraform\": { \"required_version\": \">= 1.2\", \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", \"version\": \"~> 5\" }, \"google\": \"~> 4\", \"nullp\": { \"source\": \"x\" } } } }";
		JsonVersionQuickFixEdit.Facts f = JsonVersionQuickFixEdit.facts(json.getBytes(StandardCharsets.UTF_8));
		assertTrue(f.clean);
		assertTrue(f.hasRequiredVersion);
		assertEquals(">= 1.2", f.requiredVersionText);
		assertTrue(lookup(f, "aws_") > 0);
		assertTrue(lookup(f, "google_") > 0);
		assertFalse(lookup(f, "nullp_") > 0);

		JsonVersionQuickFixEdit.Facts g = JsonVersionQuickFixEdit.facts("{}".getBytes(StandardCharsets.UTF_8));
		assertTrue(g.clean);
		assertFalse(g.hasRequiredVersion);

		JsonVersionQuickFixEdit.Facts h = JsonVersionQuickFixEdit.facts("{ \"terraform\": { \"required_version\": \"1\"".getBytes(StandardCharsets.UTF_8));
		assertFalse(h.clean);
		assertFalse(h.hasRequiredVersion);

		JsonVersionQuickFixEdit.Facts k = JsonVersionQuickFixEdit.facts("{ \"terraform\": { \"required_\\u0076ersion\": \"1.1\" } }".getBytes(StandardCharsets.UTF_8));
		assertTrue(k.hasRequiredVersion);
		assertEquals("1.1", k.requiredVersionText);
	}
}
