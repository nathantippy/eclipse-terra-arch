package net.terraarch.quickfix;

import static net.terraarch.quickfix.JsonVersionQuickFixMutationTest.apply;
import static net.terraarch.quickfix.JsonVersionQuickFixMutationTest.check;
import static net.terraarch.quickfix.JsonVersionQuickFixMutationTest.valid;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Covers the token scan of JsonVersionQuickFixEdit.Scan (the "gap" that the
 * mutation run of /tmp/np/surv-scan.txt left open).
 *
 * The scan decides three things for a fix:
 * 1. which object is the root, the terraform object, required_providers, and the
 *    provider object (containerValueStart, parentIs, markMembers);
 * 2. whether the object that receives the new member already has members, because
 *    that decides if a comma follows the inserted text (markMembers, bracket close);
 * 3. the exact inner byte span of a version string, which is decoded first so
 *    escaped keys such as "terra\u0066orm" still match (setKey, decode).
 *
 * Every test asserts the whole edited JSON text, because the scan bug shows up as
 * a misplaced comma or an edit in the wrong block, not as a wrong offset alone.
 */
// r[verify quickfix.versions] r[verify editor.json]
public class JsonVersionQuickFixScanGapTest {

	// ------------------------------------------------------------------
	// empty objects: the whole member has to be created
	// ------------------------------------------------------------------

	@Test
	public void emptyRootAndEmptyTerraformObjectsGetTheWholeMember() {
		// An empty root has no members, so no comma may follow the new member.
		check("{ \"terraform\": { \"required_version\": \"2\" } }", "{}", null, "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }",
				"{}", "aws", "5.0.0", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \"~> 5.0.0\" } } } }", "{}", "aws", "5.0.0", true);

		// An empty terraform object takes the member directly, again with no comma.
		check("{ \"terraform\": { \"required_version\": \"2\" } }",
				"{ \"terraform\": {} }", null, "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }",
				"{ \"terraform\": {} }", "aws", "5.0.0", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \"~> 5.0.0\" } } } }", "{ \"terraform\": {} }", "aws", "5.0.0", true);

		// The two inner containers: required_providers and the provider object.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 2\" } } }",
				"{ \"terraform\": { \"required_providers\": {} } }", "aws", "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": {} } } }", "aws", "2", false);
	}

	@Test
	public void aRootWithMembersGetsACommaAfterTheInsertedTerraformObject() {
		// The empty sibling object still counts as a root member, so a comma is needed.
		check("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": {} }", "{ \"a\": {} }", null, "2", false);
		// A scalar root member does the same.
		check("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": 1 }", "{ \"a\": 1 }", null, "2", false);
	}

	// ------------------------------------------------------------------
	// sibling objects
	// ------------------------------------------------------------------

	/**
	 * A sibling object after an empty terraform object must not mark terraform as
	 * "has members". The scan compares the live depth with the recorded container
	 * depth and the recorded open position, so a foreign object is ignored. When the
	 * comma was wrongly added the text below ended in a trailing comma and the JSON
	 * was invalid.
	 */
	@Test
	public void siblingObjectsAfterTheTerraformObjectDoNotAddATrailingComma() {
		check("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": { \"x\": 1 } }",
				"{ \"terraform\": {}, \"a\": { \"x\": 1 } }", null, "2", false);
		// The sibling object holds a nested object, so its own depth grows as well.
		check("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": { \"b\": { \"c\": 1 } } }",
				"{ \"terraform\": {}, \"a\": { \"b\": { \"c\": 1 } } }", null, "2", false);
		// A sibling array marks the array, not the terraform object.
		check("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": [ 1 ] }",
				"{ \"terraform\": {}, \"a\": [ 1 ] }", null, "2", false);
		// Two siblings after the empty terraform object.
		check("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": { \"x\": 1 }, \"b\": { \"y\": 2 } }",
				"{ \"terraform\": {}, \"a\": { \"x\": 1 }, \"b\": { \"y\": 2 } }", null, "2", false);
		// The same object placed before the terraform object.
		check("{ \"a\": { \"b\": [ 1 ] }, \"terraform\": { \"required_version\": \"2\" } }",
				"{ \"a\": { \"b\": [ 1 ] }, \"terraform\": {} }", null, "2", false);
	}

	@Test
	public void siblingObjectsAfterRequiredProvidersAndTheProviderObjectDoNotAddAComma() {
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 2\" } }, \"a\": { \"b\": 1 } }",
				"{ \"terraform\": { \"required_providers\": {} }, \"a\": { \"b\": 1 } }", "aws", "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 2\" } }, \"a\": [ 1 ] }",
				"{ \"terraform\": { \"required_providers\": {} }, \"a\": [ 1 ] }", "aws", "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\" } } }, "
				+ "\"b\": { \"q\": 1 } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": {} } }, \"b\": { \"q\": 1 } }",
				"aws", "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\" } } }, \"b\": [ 1 ] }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": {} } }, \"b\": [ 1 ] }",
				"aws", "2", false);
		// An empty object next to an empty required_providers, inside the terraform object.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 2\" }, \"x\": {} } }",
				"{ \"terraform\": { \"required_providers\": {}, \"x\": {} } }", "aws", "2", false);
	}

	/**
	 * required_providers in a sibling object of the root is not the provider list.
	 * The scan requires the recorded depth and the recorded open position, so the
	 * entry goes into the terraform object and the foreign block stays as it is.
	 */
	@Test
	public void requiredProvidersInASiblingObjectIsNotUsed() {
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 2\" } }, "
				+ "\"a\": { \"required_providers\": { \"aws\": \"1\" } } }",
				"{ \"terraform\": {}, \"a\": { \"required_providers\": { \"aws\": \"1\" } } }",
				"aws", "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 2\" } }, "
				+ "\"a\": { \"required_providers\": { \"aws\": \"1\" } } }",
				"{ \"terraform\": { \"required_providers\": {} }, "
						+ "\"a\": { \"required_providers\": { \"aws\": \"1\" } } }",
				"aws", "2", false);
	}

	// ------------------------------------------------------------------
	// nested objects
	// ------------------------------------------------------------------

	@Test
	public void nestedObjectsDoNotCountAsTheTerraformOrProviderObject() {
		// An object inside terraform is not terraform, so the member goes into terraform.
		check("{ \"terraform\": { \"required_version\": \"2\", \"x\": { \"y\": {} } } }",
				"{ \"terraform\": { \"x\": { \"y\": {} } } }", null, "2", false);
		// A nested required_version is not the file constraint.
		check("{ \"terraform\": { \"required_version\": \"2\", \"a\": { \"required_version\": \"9\" } } }",
				"{ \"terraform\": { \"a\": { \"required_version\": \"9\" } } }", null, "2", false);
		// An object inside an array inside terraform.
		check("{ \"terraform\": { \"required_version\": \"2\", \"a\": [ {} ] } }",
				"{ \"terraform\": { \"a\": [ {} ] } }", null, "2", false);
		// A nested version member below the provider object is not its version.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\", "
				+ "\"x\": { \"version\": \"9\" } } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"x\": { \"version\": \"9\" } } } } }",
				"aws", "2", false);
		// An array inside the provider object still leaves the object with members.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\", \"a\": [ {} ] } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"a\": [ {} ] } } } }",
				"aws", "2", false);
		// A terraform object below a root member is not the root terraform object.
		check("{ \"terraform\": { \"required_version\": \"2\" }, \"a\": [ { \"terraform\": {} } ] }",
				"{ \"a\": [ { \"terraform\": {} } ] }", null, "2", false);
		// A provider that is not in required_providers does not change the entry list.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5\", "
				+ "\"google\": { \"source\": \"hashicorp/google\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"google\": { \"source\": \"hashicorp/google\" } } } }",
				"aws", "5", false);
		// Deeply nested sibling object before the empty terraform object.
		check("{ \"a\": { \"b\": { \"c\": {} } }, \"terraform\": { \"required_version\": \"2\" } }",
				"{ \"a\": { \"b\": { \"c\": {} } }, \"terraform\": {} }", null, "2", false);
	}

	// ------------------------------------------------------------------
	// escaped keys
	// ------------------------------------------------------------------

	/**
	 * The scan decodes a key before it compares the key with "terraform",
	 * "required_version", "required_providers" and "version". Each case below writes
	 * the key with a \\u escape, so a scan that matched the raw bytes would miss the
	 * container and put the text in the wrong place.
	 */
	@Test
	public void escapedKeysAreDecodedInsideTheScan() {
		// "terra\u0066orm" is terraform, so the member lands inside it.
		check("{ \"terra\\u0066orm\": { \"required_version\": \"2\" } }",
				"{ \"terra\\u0066orm\": {} }", null, "2", false);
		// "requi\u0072ed_version" is required_version, so only its text is replaced.
		check("{ \"terraform\": { \"requi\\u0072ed_version\": \"2\" } }",
				"{ \"terraform\": { \"requi\\u0072ed_version\": \"1\" } }", null, "2", false);
		// "required_provide\u0072s" is required_providers.
		check("{ \"terraform\": { \"required_provide\\u0072s\": { \"aws\": \"~> 2\" } } }",
				"{ \"terraform\": { \"required_provide\\u0072s\": {} } }", "aws", "2", false);
		// "a\u0077s" is aws, in the legacy string form and in the object form.
		check("{ \"terraform\": { \"required_providers\": { \"a\\u0077s\": \"~> 2\" } } }",
				"{ \"terraform\": { \"required_providers\": { \"a\\u0077s\": \"1\" } } }", "aws", "2", false);
		check("{ \"terraform\": { \"required_providers\": { \"a\\u0077s\": { \"version\": \"~> 2\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"a\\u0077s\": { \"version\": \"1\" } } } }",
				"aws", "2", false);
		// The escape is at the very end of the key, so the decoded key is complete.
		check("{ \"terrafor\\u006d\": { \"required_version\": \"2\" } }",
				"{ \"terrafor\\u006d\": {} }", null, "2", false);
		check("{ \"terraform\": { \"required_versio\\u006e\": \"2\" } }",
				"{ \"terraform\": { \"required_versio\\u006e\": \"1\" } }", null, "2", false);
		// A decoded key that is not terraform must not be taken for terraform.
		check("{ \"terraform\": { \"required_version\": \"2\" }, \"terra\\u0066orm\\u0078\": {} }",
				"{ \"terra\\u0066orm\\u0078\": {} }", null, "2", false);
		// A multibyte key is decoded as well, so the byte and char offsets stay right.
		check("{ \"caf\u00e9\": 1, \"terraform\": { \"required_version\": \"2\" } }",
				"{ \"caf\u00e9\": 1, \"terraform\": {} }", null, "2", false);
	}

	@Test
	public void anEscapedVersionTextIsReplacedAsAWholeSpan() {
		// The scan reports the inner span of the raw text, so the escape is replaced too.
		JsonVersionQuickFixEdit.Edit rv = JsonVersionQuickFixEdit.editFor(
				"{ \"terraform\": { \"required_version\": \"a\\u002eb\" } }", null, "2", false);
		assertEquals("the whole raw text is replaced, not just one char", 8, rv.length);
		assertEquals("2", rv.newText);
		check("{ \"terraform\": { \"required_version\": \"2\" } }",
				"{ \"terraform\": { \"required_version\": \"a\\u002eb\" } }", null, "2", false);

		JsonVersionQuickFixEdit.Edit prov = JsonVersionQuickFixEdit.editFor(
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"a\\u002eb\" } } } }",
				"aws", "2", false);
		assertEquals(8, prov.length);
		assertEquals("~> 2", prov.newText);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"a\\u002eb\" } } } }",
				"aws", "2", false);
	}

	// ------------------------------------------------------------------
	// provider version forms
	// ------------------------------------------------------------------

	/**
	 * The three shapes of a provider entry, plus the two shapes of a missing provider:
	 * the legacy string "aws": "1", the object { "version": "1" } with and without a
	 * version member, and the inserted string or object form.
	 */
	@Test
	public void providerVersionFormsReplaceOrInsertTheExactText() {
		// String form: only the inner text changes.
		JsonVersionQuickFixEdit.Edit str = JsonVersionQuickFixEdit.editFor(
				"{ \"terraform\": { \"required_providers\": { \"aws\": \"1\" } } }", "aws", "5.0.0", false);
		assertEquals(1, str.length);
		assertEquals("~> 5.0.0", str.newText);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 5.0.0\" } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": \"1\" } } }", "aws", "5.0.0", false);

		// Object form with a version: only the inner text changes.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 5.0.0\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"1\" } } } }",
				"aws", "5.0.0", false);

		// Object form without a version: the version member is inserted first, with a comma.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\", "
				+ "\"source\": \"hashicorp/aws\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\" } } } }",
				"aws", "2", false);

		// A missing provider in a filled required_providers: string form and object form.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 5\", "
				+ "\"source\": \"hashicorp/aws\" }, \"google\": \"2\" } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\" }, "
						+ "\"google\": \"2\" } } }",
				"aws", "5", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \"~> 5\" }, \"google\": \"2\" } } }",
				"{ \"terraform\": { \"required_providers\": { \"google\": \"2\" } } }", "aws", "5", true);
	}

	@Test
	public void providerVersionFormsKeepTheOperatorAndTheEmptyText() {
		// An operator at the start of the version text is kept as written.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \">= 4.0\" } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": \"1\" } } }", "aws", ">= 4.0", false);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \">= 4.0\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"1\" } } } }",
				"aws", ">= 4.0", false);

		// An empty version string is a zero length inner span in both forms.
		JsonVersionQuickFixEdit.Edit emptyStr = JsonVersionQuickFixEdit.editFor(
				"{ \"terraform\": { \"required_providers\": { \"aws\": \"\" } } }", "aws", "2", false);
		assertEquals(0, emptyStr.length);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 2\" } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": \"\" } } }", "aws", "2", false);
		JsonVersionQuickFixEdit.Edit emptyObj = JsonVersionQuickFixEdit.editFor(
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"\" } } } }",
				"aws", "2", false);
		assertEquals(0, emptyObj.length);
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 2\" } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"\" } } } }",
				"aws", "2", false);

		// A version member that is not a string is not replaced, so a string member is added.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": \"~> 5\", "
				+ "\"version\": 5 } } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": { \"version\": 5 } } } }",
				"aws", "5", false);
		// A provider value that is an array is not a string either.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": \"~> 2\", \"aws\": [ \"1\" ] } } }",
				"{ \"terraform\": { \"required_providers\": { \"aws\": [ \"1\" ] } } }", "aws", "2", false);

		// An empty version text in the object form adds no operator.
		check("{ \"terraform\": { \"required_providers\": { \"aws\": { \"source\": \"hashicorp/aws\", "
				+ "\"version\": \"\" } } } }",
				"{ \"terraform\": {} }", "aws", "", true);
	}

	@Test
	public void theEditedTextIsValidJsonForEveryForm() {
		// The helper check() already validates, so this guards the no-change path too.
		assertTrue(valid(apply("{ \"terraform\": {}, \"a\": { \"x\": 1 } }", null, "2", false)));
		assertTrue(valid(apply("{ \"terraform\": { \"required_providers\": {} } }", "aws", "2", true)));
		assertTrue(valid(apply("{ \"terra\\u0066orm\": {} }", null, "2", false)));
	}
}
