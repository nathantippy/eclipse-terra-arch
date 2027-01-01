package net.terraarch.quickfix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Test;

import com.javanut.pronghorn.util.TrieParserReader;
import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;
import com.javanut.terraform.structure.StructureDataFile;
import com.javanut.terraform.structure.StructureDataModule;

// r[verify quickfix.versions] r[verify editor.json]
public class JsonVersionQuickFixMutationTest {

	/** Applies the edit to the body so a test can compare the whole result text. */
	static String apply(String body, String provider, String version, boolean useNew) {
		JsonVersionQuickFixEdit.Edit e = JsonVersionQuickFixEdit.editFor(body, provider, version, useNew);
		return body.substring(0, e.offset) + e.newText + body.substring(e.offset + e.length);
	}

	/** True when the reader accepts the text with no error callback. */
	static boolean valid(String text) {
		final boolean[] bad = { false };
		boolean ok = JsonConfigReader.read(text.getBytes(StandardCharsets.UTF_8), new JsonConfigSink() {
			@Override
			public void onError(String message, int start, int stop, int lineNumber) {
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

	/** No-change edits must be a zero length edit at offset zero with empty text. */
	static void noChange(String body, String provider, String version, boolean useNew) {
		JsonVersionQuickFixEdit.Edit e = JsonVersionQuickFixEdit.editFor(body, provider, version, useNew);
		assertEquals("offset", 0, e.offset);
		assertEquals("length", 0, e.length);
		assertEquals("text", "", e.newText);
		assertEquals("the body must not change", body, apply(body, provider, version, useNew));
	}

	static long lookup(JsonVersionQuickFixEdit.Facts f, String key) {
		byte[] k = key.getBytes(StandardCharsets.UTF_8);
		TrieParserReader r = new TrieParserReader();
		TrieParserReader.parseSetup(r, k, 0, k.length, Integer.MAX_VALUE);
		return TrieParserReader.parseNext(r, f.definedProviders, -1, -2);
	}

	static long lookup(StructureDataFile sdr, String key) {
		assertNotNull("definedProviders must be set", sdr.getDefinedProviders());
		byte[] k = key.getBytes(StandardCharsets.UTF_8);
		TrieParserReader r = new TrieParserReader();
		TrieParserReader.parseSetup(r, k, 0, k.length, Integer.MAX_VALUE);
		return TrieParserReader.parseNext(r, sdr.getDefinedProviders(), -1, -2);
	}

	/** A fresh StructureDataFile for a temp file that does not have to exist. */
	static StructureDataFile sdr(String name) throws Exception {
		Path dir = Files.createTempDirectory("ta-qf-mut-");
		return new StructureDataFile(dir.resolve(name).toFile(), 1);
	}

	// ------------------------------------------------------------------
	// required_version fix
	// ------------------------------------------------------------------

	@Test
	public void requiredVersionFixCoversEmptyRootRootWithMembersEmptyAndFilledTerraform() {
		// Empty root: insert the whole terraform object.
		check("{ \"terraform\": { \"required_version\": \"~> 1.0.0\" } }", "{}", null, "~> 1.0.0", false);
		// Root with members: insert the terraform object and a comma.
		check("{ \"terraform\": { \"required_version\": \"~> 1.0.0\" }, \"variable\": { \"x\": {} } }",
				"{ \"variable\": { \"x\": {} } }", null, "~> 1.0.0", false);
		// Empty terraform object: insert the member inside it.
		check("{ \"terraform\": { \"required_version\": \"~> 1.0.0\" } }",
				"{ \"terraform\": {} }", null, "~> 1.0.0", false);
		// Terraform with members: insert the member and a comma after it.
		check("{ \"terraform\": { \"required_version\": \"~> 1.0.0\", \"required_providers\": {} } }",
				"{ \"terraform\": { \"required_providers\": {} } }", null, "~> 1.0.0", false);
		// Existing required_version: replace the inner text only, so the quotes stay.
		JsonVersionQuickFixEdit.Edit e = JsonVersionQuickFixEdit.editFor(
				"{ \"terraform\": { \"required_version\": \">= 1.0, < 2.0\" } }", null, "~> 0.15.0", false);
		assertEquals("{ \"terraform\": { \"required_version\": \"".length(), e.offset);
		assertEquals(">= 1.0, < 2.0".length(), e.length);
		assertEquals("~> 0.15.0", e.newText);
		check("{ \"terraform\": { \"required_version\": \"~> 0.15.0\" } }",
				"{ \"terraform\": { \"required_version\": \">= 1.0, < 2.0\" } }", null, "~> 0.15.0", false);
	}

	@Test
	public void requiredVersionFixIgnoresACommentKeyAndANonStringVersion() {
		// A "//" key is a comment, so it does not count as a member with content.
		check("{ \"terraform\": { \"required_version\": \"2\", \"//\": \"c\" } }",
				"{ \"terraform\": { \"//\": \"c\" } }", null, "2", false);
		// A number is not a string, so the fix inserts a string member next to it.
		check("{ \"terraform\": { \"required_version\": \"2\", \"required_version\": 1 } }",
				"{ \"terraform\": { \"required_version\": 1 } }", null, "2", false);
		// An array value is not a string either.
		check("{ \"terraform\": { \"required_version\": \"2\", \"required_version\": [\"1\"] } }",
				"{ \"terraform\": { \"required_version\": [\"1\"] } }", null, "2", false);
	}

	@Test
	public void requiredVersionFixLeavesAnArrayTerraformAlone() {
		String arr = "{ \"terraform\": [ { \"required_version\": \"1\" } ] }";
		noChange(arr, null, "~> 1.0.0", false);
	}

	// ------------------------------------------------------------------
	// provider fix
	// ------------------------------------------------------------------

	@Test
	public void providerFixCoversMissingProviderInEveryContainer() {
		// No terraform and no required_providers: insert both.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }",
				"{}", "aws", "5.0.0", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \"~> 5.0.0\" } } } }", "{}", "aws", "5.0.0", true);
		// Root with members: insert with a comma.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } }, \"a\": 1 }",
				"{ \"a\": 1 }", "aws", "5.0.0", false);
		// Empty terraform object: insert required_providers inside it.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }",
				"{ \"terraform\": {} }", "aws", "5.0.0", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \"~> 5.0.0\" } } } }", "{ \"terraform\": {} }", "aws", "5.0.0", true);
		// Empty required_providers: insert the entry only.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }",
				"{ \"terraform\": { \"required_providers\": {} } }", "aws", "5.0.0", false);
		// required_providers with other providers: insert the entry and a comma.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\", \"google\": {} } } }",
				"{ \"terraform\": { \"required_providers\": { \"google\": {} } } }", "aws", "5.0.0", false);
		// Terraform with other members but no required_providers.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" }, \"x\": 1 } }",
				"{ \"terraform\": { \"x\": 1 } }", "aws", "5.0.0", false);
	}

	@Test
	public void providerFixReplacesTheStringAndTheObjectVersionForms() {
		// Legacy string form: replace the inner text only.
		JsonVersionQuickFixEdit.Edit e = JsonVersionQuickFixEdit.editFor(
				"{ \"terraform\": { \"required_providers\": { \"aws\": \"1\" } } }", "aws", "5.0.0", false);
		assertEquals("{ \"terraform\": { \"required_providers\": { \"aws\": \"".length(), e.offset);
		assertEquals(1, e.length);
		assertEquals("~> 5.0.0", e.newText);

		// Object form with a version: replace the inner text only.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \"~> 5.0.0\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \">= 4\" } } } }", "aws", "5.0.0", true);

		// Object form with no version: insert the version member first.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 5.0.0\", "
				+ "\"source\": \"hashicorp/aws\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\" } } } }",
				"aws", "5.0.0", false);

		// An empty provider object gets the version member with no comma.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": {} } } }", "aws", "2", false);
	}

	@Test
	public void providerFixLeavesANonStringNonObjectProviderAlone() {
		String number = "{ \"terraform\": { \"required_providers\": { \"aws\": 5 } } }";
		noChange(number, "aws", "5.0.0", false);
		String bool = "{ \"terraform\": { \"required_providers\": { \"aws\": true } } }";
		noChange(bool, "aws", "5.0.0", true);
		String nul = "{ \"terraform\": { \"required_providers\": { \"aws\": null } } }";
		noChange(nul, "aws", "5.0.0", false);
	}

	@Test
	public void providerFixKeepsANonStringVersionMemberAndAddsAStringOne() {
		// The scan only records a string version, so a number version is not replaced.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 5\", \"version\": 5 } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": 5 } } } }", "aws", "5", false);
	}

	@Test
	public void providerFixIgnoresACommentEntryAndLeavesAnArrayTerraformAlone() {
		// A "//" entry is a comment and not a provider name.
		JsonVersionQuickFixEdit.Facts f = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"required_providers\": { \"//\": \"~> 9\", \"aws\": \"1\" } } }"
						.getBytes(StandardCharsets.UTF_8));
		assertTrue(f.clean);
		assertTrue(lookup(f, "aws_") > 0);
		assertFalse(lookup(f, "//_") > 0);

		String arr = "{ \"terraform\": [ { } ] }";
		noChange(arr, "aws", "5.0.0", false);
		noChange(arr, "aws", "5.0.0", true);
	}

	@Test
	public void useNewSelectsTheObjectOrTheStringFormForAMissingProvider() {
		String stringForm = apply("{}", "aws", "5.0.0", false);
		String objectForm = apply("{}", "aws", "5.0.0", true);
		assertEquals("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }", stringForm);
		assertEquals("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \"~> 5.0.0\" } } } }", objectForm);
		assertFalse(stringForm.contains("source"));
		assertTrue(objectForm.contains("\"source\": \"hashicorp/aws\""));
		assertTrue(valid(stringForm));
		assertTrue(valid(objectForm));

		// Inside an existing terraform block the same choice applies.
		assertEquals("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }",
				apply("{ \"terraform\": {} }", "aws", "5.0.0", false));
		assertEquals("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \"~> 5.0.0\" } } } }", apply("{ \"terraform\": {} }", "aws", "5.0.0", true));
	}

	// ------------------------------------------------------------------
	// version text and escaping
	// ------------------------------------------------------------------

	@Test
	public void aVersionWithAnOperatorIsKeptAndOneWithoutGetsTheTildeGreaterPrefix() {
		assertEquals("~> 5.0.0", JsonVersionQuickFixEdit.providerConstraint("5.0.0"));
		assertEquals(">= 4", JsonVersionQuickFixEdit.providerConstraint(">= 4"));
		assertEquals("< 3", JsonVersionQuickFixEdit.providerConstraint("< 3"));
		assertEquals("= 3", JsonVersionQuickFixEdit.providerConstraint("= 3"));
		assertEquals("!= 3", JsonVersionQuickFixEdit.providerConstraint("!= 3"));
		assertEquals("~> 4.0", JsonVersionQuickFixEdit.providerConstraint("~> 4.0"));
		assertEquals("", JsonVersionQuickFixEdit.providerConstraint(""));

		// The same rule shows up in the produced text.
		assertEquals("{ \"terraform\": { \"required_providers\": { \"aws\": \">= 4.0\" } } }",
				apply("{ \"terraform\": { \"required_providers\": { \"aws\": \"1\" } } }", "aws", ">= 4.0", false));
		assertEquals("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }",
				apply("{ \"terraform\": { \"required_providers\": { \"aws\": \"1\" } } }", "aws", "5.0.0", false));
		// required_version is written as given, with no operator added.
		assertEquals("{ \"terraform\": { \"required_version\": \"1.0.0\" } }",
				apply("{}", null, "1.0.0", false));
	}

	@Test
	public void versionTextIsEscapedSoTheJsonStaysValid() {
		String quote = apply("{}", null, "a\"b", false);
		assertEquals("{ \"terraform\": { \"required_version\": \"a\\\"b\" } }", quote);
		assertTrue(valid(quote));

		String newline = apply("{}", null, "x\ny", false);
		assertEquals("{ \"terraform\": { \"required_version\": \"x\\ny\" } }", newline);
		assertTrue(valid(newline));

		String control = apply("{}", null, "x\u0001y", false);
		assertEquals("{ \"terraform\": { \"required_version\": \"x\\u0001y\" } }", control);
		assertTrue(valid(control));

		// The provider name is escaped as well, in the key and in the source value.
		String provider = apply("{}", "a\"b", "1", true);
		assertEquals("{ \"terraform\": { \"required_providers\": { \"a\\\"b\": { \"source\": \"hashicorp/a\\\"b\", "
				+ "\"version\": \"~> 1\" } } } }", provider);
		assertTrue(valid(provider));
	}

	// ------------------------------------------------------------------
	// file shapes: pretty printed, CRLF and multibyte text
	// ------------------------------------------------------------------

	@Test
	public void prettyPrintedAndCrlfFilesKeepTheirLineEndings() {
		// The member goes right after the opening brace, so no newline is added there.
		String pretty = "{\n  \"locals\": {}\n}\n";
		assertEquals("{ \"terraform\": { \"required_version\": \"1\" },\n  \"locals\": {}\n}\n",
				apply(pretty, null, "1", false));

		String crlf = "{\r\n  \"locals\": {}\r\n}\r\n";
		assertEquals("{ \"terraform\": { \"required_version\": \"1\" },\r\n  \"locals\": {}\r\n}\r\n",
				apply(crlf, null, "1", false));

		String crlfReplace = "{\r\n  \"terraform\": {\r\n    \"required_version\": \"1\"\r\n  }\r\n}\r\n";
		assertEquals("{\r\n  \"terraform\": {\r\n    \"required_version\": \"2\"\r\n  }\r\n}\r\n",
				apply(crlfReplace, null, "2", false));

		String crlfProvider = "{\r\n  \"terraform\": {\r\n    \"required_providers\": {\r\n      \"aws\": {}\r\n"
				+ "    }\r\n  }\r\n}\r\n";
		assertEquals("{\r\n  \"terraform\": {\r\n    \"required_providers\": {\r\n      \"aws\": { \"version\": \"~> 2\" }\r\n"
				+ "    }\r\n  }\r\n}\r\n", apply(crlfProvider, "aws", "2", false));
	}

	@Test
	public void multibyteTextBeforeTheEditMakesCharOffsetsSmallerThanByteOffsets() {
		// "caf\u00e9 \uD83D\uDE00" is seven bytes but five UTF-16 chars, so a char
		// offset is three less than the byte offset at every later position.
		String body = "{ \"//\": \"caf\u00e9 \uD83D\uDE00\", \"terraform\": { \"required_version\": \"1\" } }";
		JsonVersionQuickFixEdit.Edit e = JsonVersionQuickFixEdit.editFor(body, null, "2", false);
		assertEquals("2", e.newText);
		assertEquals(1, e.length);
		assertEquals('1', body.charAt(e.offset));

		int byteStart = body.substring(0, e.offset).getBytes(StandardCharsets.UTF_8).length;
		assertEquals("char offsets are three smaller than byte offsets", e.offset + 3, byteStart);
		assertEquals(body.indexOf("\"1\"") + 1, e.offset);
		assertEquals("{ \"//\": \"caf\u00e9 \uD83D\uDE00\", \"terraform\": { \"required_version\": \"2\" } }",
				apply(body, null, "2", false));

		// The same holds for a replaced version string that holds multibyte text.
		String body2 = "{ \"//\": \"caf\u00e9 \uD83D\uDE00\", \"terraform\": { \"required_version\": \"caf\u00e9\" } }";
		JsonVersionQuickFixEdit.Edit e2 = JsonVersionQuickFixEdit.editFor(body2, null, "2", false);
		assertEquals(4, e2.length);
		assertEquals(body2.indexOf("\"caf\u00e9\"") + 1, e2.offset);
		assertEquals("{ \"//\": \"caf\u00e9 \uD83D\uDE00\", \"terraform\": { \"required_version\": \"2\" } }",
				apply(body2, null, "2", false));

		// And for an inserted member after multibyte text.
		String body3 = "{ \"//\": \"caf\u00e9 \uD83D\uDE00\", \"terraform\": { \"required_providers\": { \"aws\": {} } } }";
		JsonVersionQuickFixEdit.Edit e3 = JsonVersionQuickFixEdit.editFor(body3, "aws", "2", false);
		assertEquals('}', body3.charAt(e3.offset));
		assertEquals(body3.substring(0, e3.offset).getBytes(StandardCharsets.UTF_8).length, e3.offset + 3);
		assertTrue(valid(apply(body3, "aws", "2", false)));
	}

	// ------------------------------------------------------------------
	// escaped keys and nested members
	// ------------------------------------------------------------------

	@Test
	public void escapedKeysAreDecodedBeforeTheyAreMatched() {
		// The key "terra\u0066orm" decodes to terraform.
		check("{ \"terra\\u0066orm\": { \"required_version\": \"2\" } }",
				"{ \"terra\\u0066orm\": { \"required_version\": \"1\" } }", null, "2", false);
		// The key "required_\u0076ersion" decodes to required_version.
		check("{ \"terraform\": { \"required_\\u0076ersion\": \"2\" } }",
				"{ \"terraform\": { \"required_\\u0076ersion\": \"1\" } }", null, "2", false);
		// The provider key "aw\u0073" decodes to aws.
		check("{ \"terraform\": { \"required_providers\": { \"aw\\u0073\": \"~> 2\" } } }",
				"{ \"terraform\": { \"required_providers\": { \"aw\\u0073\": \"1\" } } }", "aws", "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"aw\\u0073\": { \"version\": \"~> 2\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aw\\u0073\": { \"version\": \"1\" } } } }",
				"aws", "2", false);
	}

	@Test
	public void aNestedObjectOrArrayInsideAnotherMemberDoesNotBreakTheScan() {
		// An array inside terraform must not be taken for the terraform array form.
		check("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": [1] }",
				"{ \"terraform\": {}, \"a\": [1] }", null, "2", false);
		check("{ \"a\": [1], \"terraform\": { \"required_version\": \"2\" } }",
				"{ \"a\": [1], \"terraform\": {} }", null, "2", false);
		// Arrays and objects nested inside terraform members.
		check("{ \"terraform\": { \"required_version\": \"2\", \"a\": [ [ ] ] }, \"z\": 1 }",
				"{ \"terraform\": { \"a\": [ [ ] ] }, \"z\": 1 }", null, "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\", \"a\": [1] } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"a\": [1] } } } }", "aws", "2", false);
		// A nested required_version below the terraform block is not used.
		check("{ \"terraform\": { \"required_version\": \"2\", \"a\": { \"required_version\": \"9\" } } }",
				"{ \"terraform\": { \"a\": { \"required_version\": \"9\" } } }", null, "2", false);
		// A sibling object after a filled required_providers is left alone.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\" } } }, \"b\": { \"q\": 1 } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": {} } }, \"b\": { \"q\": 1 } }",
				"aws", "2", false);
	}

	/**
	 * The scan used to let Scan.markMembers uses the live depth instead of
	 * the depth of the container it is inside, so an empty terraform object that is
	 * followed by any sibling object with members is marked as "has members". The fix
	 * then appends a comma that nothing follows, and the result is invalid JSON.
	 * The scan also keeps a stale required_providers offset from a sibling object, so a
	 * provider fix can land in the wrong block. These tests now assert the corrected result.
	 */
	@Test
	public void knownBugEmptyTerraformBeforeASiblingObjectGetsATrailingComma() {
		String body = "{ \"terraform\": {}, \"a\": { \"x\": 1 } }";
		String out = apply(body, null, "2", false);
		assertEquals("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": { \"x\": 1 } }", out);
		assertTrue(valid(out));

		// A sibling object with no members keeps the result valid, which shows the cause.
		String emptySibling = "{ \"terraform\": {}, \"a\": {} }";
		String ok = apply(emptySibling, null, "2", false);
		assertEquals("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": {} }", ok);
		assertTrue(valid(ok));
	}

	/**
	 * A required_providers block that sits in a sibling
	 * object of the root still counts, because Scan.rpDepth is only compared with the live
	 * depth. The provider entry is then inserted into that foreign block.
	 */
	@Test
	public void knownBugRequiredProvidersInASiblingObjectIsUsed() {
		String body = "{ \"terraform\": {}, \"a\": { \"required_providers\": {} } }";
		String out = apply(body, "aws", "2", false);
		assertEquals("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 2\" } }, \"a\": { \"required_providers\": {} } }", out);
		assertTrue("the entry went into terraform, not into the sibling object",
				out.contains("\"terraform\": { \"required_providers\""));
	}

	@Test
	public void malformedInputGivesNoChange() {
		noChange("{ \"terraform\": {", null, "~> 1.0.0", false);
		noChange("{ \"terraform\": { \"required_providers\": {", "aws", "5.0.0", false);
		noChange("", null, "~> 1.0.0", false);
		noChange("   ", null, "~> 1.0.0", false);
		noChange("[]", null, "~> 1.0.0", false);
		noChange("5", "aws", "5.0.0", true);
	}

	@Test
	public void nullArgumentsGiveNoChange() {
		JsonVersionQuickFixEdit.Edit e = JsonVersionQuickFixEdit.editFor(null, null, "~> 1.0.0", false);
		assertEquals(0, e.offset);
		assertEquals(0, e.length);
		assertEquals("", e.newText);
		e = JsonVersionQuickFixEdit.editFor("{}", null, null, false);
		assertEquals("", e.newText);
		e = JsonVersionQuickFixEdit.editFor("{}", "aws", null, true);
		assertEquals("", e.newText);
	}

	// ------------------------------------------------------------------
	// facts()
	// ------------------------------------------------------------------

	@Test
	public void factsReportTheCleanFlagAndTheRequiredVersionText() {
		String json = "{ \"terraform\": { \"required_version\": \">= 1.2\", \"required_providers\": { "
				+ "\"aws\": { \"source\": \"hashicorp/aws\", \"version\": \"~> 5\" }, \"google\": \"~> 4\", "
				+ "\"nullp\": { \"source\": \"x\" } } } }";
		JsonVersionQuickFixEdit.Facts f = JsonVersionQuickFixEdit.facts(json.getBytes(StandardCharsets.UTF_8));
		assertTrue(f.clean);
		assertTrue(f.hasRequiredVersion);
		assertEquals(">= 1.2", f.requiredVersionText);
		assertTrue("the object form provider with a version is known", lookup(f, "aws_") > 0);
		assertTrue("the string form provider is known", lookup(f, "google_") > 0);
		assertFalse("a provider without a version is not known", lookup(f, "nullp_") > 0);

		JsonVersionQuickFixEdit.Facts empty = JsonVersionQuickFixEdit.facts("{}".getBytes(StandardCharsets.UTF_8));
		assertTrue(empty.clean);
		assertFalse(empty.hasRequiredVersion);
		assertNull(empty.requiredVersionText);
		assertFalse(lookup(empty, "aws_") > 0);

		JsonVersionQuickFixEdit.Facts broken = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"required_version\": \"1\"".getBytes(StandardCharsets.UTF_8));
		assertFalse(broken.clean);
		assertFalse("a broken file reports no version facts", broken.hasRequiredVersion);
		assertNull(broken.requiredVersionText);
		assertFalse(lookup(broken, "aws_") > 0);

		assertFalse("null data is not clean", JsonVersionQuickFixEdit.facts(null).clean);
	}

	@Test
	public void factsCountARequiredVersionWhoseValueIsNotAString() {
		JsonVersionQuickFixEdit.Facts number = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"required_version\": 1 } }".getBytes(StandardCharsets.UTF_8));
		assertTrue("the key is present even when the value is a number", number.hasRequiredVersion);
		assertNull("a non string value has no text", number.requiredVersionText);

		JsonVersionQuickFixEdit.Facts emptyText = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"required_version\": \"\" } }".getBytes(StandardCharsets.UTF_8));
		assertTrue(emptyText.hasRequiredVersion);
		assertEquals("", emptyText.requiredVersionText);
	}

	@Test
	public void factsDecodeTheEscapesInsideTheVersionText() {
		JsonVersionQuickFixEdit.Facts f = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"required_version\": \"1\\u002e0\" } }".getBytes(StandardCharsets.UTF_8));
		assertEquals("1.0", f.requiredVersionText);

		JsonVersionQuickFixEdit.Facts tab = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"required_version\": \"a\\tb\" } }".getBytes(StandardCharsets.UTF_8));
		assertEquals("a\tb", tab.requiredVersionText);

		JsonVersionQuickFixEdit.Facts quote = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"required_version\": \"a\\\"b\" } }".getBytes(StandardCharsets.UTF_8));
		assertEquals("a\"b", quote.requiredVersionText);

		JsonVersionQuickFixEdit.Facts slash = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"required_version\": \"a\\/b\" } }".getBytes(StandardCharsets.UTF_8));
		assertEquals("a/b", slash.requiredVersionText);
	}

	@Test
	public void factsDecodeEscapedProviderKeys() {
		String json = "{ \"terraform\": { \"required_providers\": { \"aw\\u0073\": \"1\", "
				+ "\"goo\\u0067le\": { \"version\": \"2\" } } } }";
		JsonVersionQuickFixEdit.Facts f = JsonVersionQuickFixEdit.facts(json.getBytes(StandardCharsets.UTF_8));
		assertTrue(f.clean);
		assertTrue(lookup(f, "aws_") > 0);
		assertTrue(lookup(f, "google_") > 0);
	}

	@Test
	public void factsIgnoreKeysThatAreNotDirectMembersOfTheRightObject() {
		// required_version below the terraform block is not the file constraint.
		JsonVersionQuickFixEdit.Facts deep = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"a\": { \"required_version\": \"1\" } } }".getBytes(StandardCharsets.UTF_8));
		assertFalse(deep.hasRequiredVersion);

		// required_providers below the terraform block is not the provider list.
		JsonVersionQuickFixEdit.Facts deepRp = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": { \"a\": { \"required_providers\": { \"aws\": \"1\" } } } }"
						.getBytes(StandardCharsets.UTF_8));
		assertFalse(lookup(deepRp, "aws_") > 0);

		// An array form terraform has no direct members to read.
		JsonVersionQuickFixEdit.Facts arr = JsonVersionQuickFixEdit.facts(
				"{ \"terraform\": [ { \"required_version\": \"1\" } ] }".getBytes(StandardCharsets.UTF_8));
		assertTrue(arr.clean);
		assertFalse(arr.hasRequiredVersion);
	}

	// ------------------------------------------------------------------
	// applyJsonVersionFacts
	// ------------------------------------------------------------------

	@Test
	public void applyJsonVersionFactsLeavesNonJsonNamesNullArgumentsAndMalformedDataAlone() throws Exception {
		byte[] withVersion = "{\"terraform\":{\"required_version\":\"~> 1.0\"}}".getBytes(StandardCharsets.UTF_8);

		StructureDataFile tf = sdr("main.tf");
		JsonVersionQuickFixEdit.applyJsonVersionFacts(tf, "main.tf", withVersion);
		assertFalse("a .tf file keeps no JSON facts", tf.hasTerraformVersionConstraints());
		assertNull("a .tf file keeps no provider list", tf.getDefinedProviders());

		StructureDataFile nullData = sdr("main.tf.json");
		JsonVersionQuickFixEdit.applyJsonVersionFacts(nullData, "main.tf.json", null);
		assertFalse(nullData.hasTerraformVersionConstraints());
		assertNull(nullData.getDefinedProviders());

		StructureDataFile nullName = sdr("main.tf.json");
		JsonVersionQuickFixEdit.applyJsonVersionFacts(nullName, null, withVersion);
		assertFalse(nullName.hasTerraformVersionConstraints());
		assertNull(nullName.getDefinedProviders());

		StructureDataFile nullSdr = null;
		JsonVersionQuickFixEdit.applyJsonVersionFacts(nullSdr, "main.tf.json", withVersion);

		StructureDataFile broken = sdr("main.tf.json");
		JsonVersionQuickFixEdit.applyJsonVersionFacts(broken, "main.tf.json",
				"{\"terraform\":{".getBytes(StandardCharsets.UTF_8));
		assertFalse("malformed JSON sets no constraints", broken.hasTerraformVersionConstraints());
		assertNull("malformed JSON sets no provider list", broken.getDefinedProviders());
	}

	@Test
	public void applyJsonVersionFactsSetsTheConstraintsWhenRequiredVersionIsPresent() throws Exception {
		StructureDataFile sdr = sdr("main.tf.json");
		assertFalse("a fresh file has no constraints", sdr.hasTerraformVersionConstraints());

		JsonVersionQuickFixEdit.applyJsonVersionFacts(sdr, "main.tf.json",
				"{\"terraform\":{\"required_version\":\"~> 1.0\"}}".getBytes(StandardCharsets.UTF_8));
		assertTrue("required_version sets the constraint flag", sdr.hasTerraformVersionConstraints());
		assertNotNull("the provider list is always set for a clean JSON file", sdr.getDefinedProviders());

		// The .tofu.json name is a JSON config name as well.
		StructureDataFile tofu = sdr("main.tofu.json");
		JsonVersionQuickFixEdit.applyJsonVersionFacts(tofu, "main.tofu.json",
				"{\"terraform\":{\"required_version\":\"1\"}}".getBytes(StandardCharsets.UTF_8));
		assertTrue(tofu.hasTerraformVersionConstraints());
	}

	@Test
	public void applyJsonVersionFactsLeavesTheFlagFalseWhenRequiredVersionIsMissing() throws Exception {
		StructureDataFile sdr = sdr("main.tf.json");
		JsonVersionQuickFixEdit.applyJsonVersionFacts(sdr, "main.tf.json",
				"{\"terraform\":{}}".getBytes(StandardCharsets.UTF_8));
		assertFalse("no required_version keeps the flag false", sdr.hasTerraformVersionConstraints());
		assertNotNull("the provider list is still set", sdr.getDefinedProviders());
	}

	@Test
	public void applyJsonVersionFactsCountsARequiredVersionWhoseTextDoesNotParse() throws Exception {
		StructureDataFile sdr = sdr("main.tf.json");
		JsonVersionQuickFixEdit.applyJsonVersionFacts(sdr, "main.tf.json",
				"{\"terraform\":{\"required_version\":\"!!\"}}".getBytes(StandardCharsets.UTF_8));
		// The key is there, so the file counts as having a constraint even though the text is junk.
		assertTrue("an unparsable constraint text still counts", sdr.hasTerraformVersionConstraints());

		StructureDataFile empty = sdr("main.tf.json");
		JsonVersionQuickFixEdit.applyJsonVersionFacts(empty, "main.tf.json",
				"{\"terraform\":{\"required_version\":\"\"}}".getBytes(StandardCharsets.UTF_8));
		assertTrue("an empty constraint text still counts", empty.hasTerraformVersionConstraints());
	}

	@Test
	public void applyJsonVersionFactsSetsTheDefinedProviders() throws Exception {
		StructureDataFile sdr = sdr("main.tf.json");
		String json = "{\"terraform\":{\"required_providers\":{\"aws\":\"1\",\"google\":{\"version\":\"2\"},"
				+ "\"noversion\":{\"source\":\"x\"}}}}";
		JsonVersionQuickFixEdit.applyJsonVersionFacts(sdr, "main.tf.json", json.getBytes(StandardCharsets.UTF_8));
		assertFalse("no required_version here", sdr.hasTerraformVersionConstraints());
		assertTrue("the string form provider is defined", lookup(sdr, "aws_") > 0);
		assertTrue("the object form provider is defined", lookup(sdr, "google_") > 0);
		assertFalse("a provider with no version is not defined", lookup(sdr, "noversion_") > 0);
	}

	@Test
	public void applyJsonVersionFactsWorksOnTheFileThatIndexInMemoryDataReturns() throws Exception {
		Path dir = Files.createTempDirectory("ta-qf-index-");
		File file = dir.resolve("main.tf.json").toFile();
		String json = "{\"terraform\":{\"required_version\":\"~> 1.0\",\"required_providers\":{\"aws\":\"1\"}}}";
		byte[] data = json.getBytes(StandardCharsets.UTF_8);
		Files.write(file.toPath(), data);

		StructureDataModule module = new StructureDataModule(0, dir.toFile());
		StructureDataFile sdr = module.indexInMemoryData(data, file, null);
		assertNotNull("the index returns the file record", sdr);
		// The HCL marker pass gives no version facts for a JSON file, so they start empty.
		assertFalse(sdr.hasTerraformVersionConstraints());

		JsonVersionQuickFixEdit.applyJsonVersionFacts(sdr, file.getName(), data);
		assertTrue(sdr.hasTerraformVersionConstraints());
		assertTrue(lookup(sdr, "aws_") > 0);
	}
}
