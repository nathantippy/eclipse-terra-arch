package net.terraarch.refactor.rename;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import com.javanut.terraform.structure.GatheredFieldType;
import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;
import com.javanut.terraform.structure.walker.GatherSelection;

// r[verify editor.json] r[verify rename.references] r[verify rename.batch]
public class JsonRenameMutationTest {

	/**
	 * One file that holds every renameable kind: a variable, a local, a module,
	 * a data source, a provider alias, two resources and an output. The output is
	 * named "old_v" on purpose: an output name is not renameable, so it must stay.
	 */
	static final String ALL = "{"
			+ "\"variable\": { \"old_v\": {} },"
			+ "\"locals\": { \"env\": \"prod\" },"
			+ "\"module\": { \"net\": { \"source\": \"./net\" } },"
			+ "\"data\": { \"aws_ami\": { \"ubuntu\": {} } },"
			+ "\"provider\": { \"aws\": [ { \"alias\": \"west\" } ] },"
			+ "\"resource\": {"
			+ "\"aws_s3_bucket\": { \"b1\": { \"provider\": \"aws.west\" } },"
			+ "\"aws_instance\": { \"web\": {"
			+ "\"depends_on\": [\"aws_s3_bucket.b1\", \"module.net\", \"data.aws_ami.ubuntu\"],"
			+ "\"tags\": { \"e\": \"${local.env} ${var.old_v} ${module.net.id} ${aws_s3_bucket.b1.arn} "
			+ "${data.aws_ami.ubuntu.id}\" }"
			+ "} }"
			+ "},"
			+ "\"output\": { \"old_v\": { \"value\": \"${var.old_v}\" } }"
			+ "}";

	/** The same text after every kind of rename, with the output name left alone. */
	static final String ALL_RENAMED = "{"
			+ "\"variable\": { \"new_v\": {} },"
			+ "\"locals\": { \"stage\": \"prod\" },"
			+ "\"module\": { \"vpc\": { \"source\": \"./net\" } },"
			+ "\"data\": { \"aws_ami\": { \"noble\": {} } },"
			+ "\"provider\": { \"aws\": [ { \"alias\": \"east\" } ] },"
			+ "\"resource\": {"
			+ "\"aws_s3_bucket\": { \"logs\": { \"provider\": \"aws.east\" } },"
			+ "\"aws_instance\": { \"app\": {"
			+ "\"depends_on\": [\"aws_s3_bucket.logs\", \"module.vpc\", \"data.aws_ami.noble\"],"
			+ "\"tags\": { \"e\": \"${local.stage} ${var.new_v} ${module.vpc.id} ${aws_s3_bucket.logs.arn} "
			+ "${data.aws_ami.noble.id}\" }"
			+ "} }"
			+ "},"
			+ "\"output\": { \"old_v\": { \"value\": \"${var.new_v}\" } }"
			+ "}";

	static RenameRequests allKinds() {
		RenameRequests req = new RenameRequests();
		req.addVariableReplacement("old_v", "new_v");
		req.addLocalReplacement("env", "stage");
		req.addModuleReplacement("net", "vpc");
		req.addDataReplacement("aws_ami", "ubuntu", "noble");
		req.addProviderReplacement("aws", "west", "east");
		req.addResourceReplacement("aws_s3_bucket", "b1", "logs");
		req.addResourceReplacement("aws_instance", "web", "app");
		return req;
	}

	static String rename(String json, RenameRequests req) {
		return RenameFieldGatherJson.renameText(json, req);
	}

	static boolean isValidJson(String text) {
		final boolean[] bad = { false };
		boolean ok = JsonConfigReader.read(text.getBytes(StandardCharsets.UTF_8), new JsonConfigSink() {
			@Override
			public void onError(String message, int start, int stop, int lineNumber) {
				bad[0] = true;
			}
		});
		return ok && !bad[0];
	}

	static int byteIndexOf(byte[] data, String needle) {
		byte[] n = needle.getBytes(StandardCharsets.UTF_8);
		outer:
		for (int i = 0; i + n.length <= data.length; i++) {
			for (int j = 0; j < n.length; j++) {
				if (data[i + j] != n[j]) {
					continue outer;
				}
			}
			return i;
		}
		return -1;
	}

	/** Selects at {@code caret}, which is a UTF-16 char offset into {@code json}. */
	static GatherSelection sel(String json, int caret) {
		GatherSelection v = new GatherSelection();
		boolean ok = JsonRenameSelection.select(json.getBytes(StandardCharsets.UTF_8), json, caret, v);
		if (!ok) {
			assertTrue("a failed selection must add no data", v.data.isEmpty());
			return null;
		}
		assertEquals("a selection adds exactly one row", 1, v.data.size());
		return v;
	}

	/** The char offset of the first {@code needle} in {@code json}, plus {@code plus}. */
	static int caret(String json, String needle, int plus) {
		int at = json.indexOf(needle);
		assertTrue("needle missing: " + needle, at >= 0);
		return at + plus;
	}

	static void expect(GatherSelection v, GatheredFieldType type, String category, String name) {
		assertTrue("expected a selection", v != null);
		assertEquals(type, v.getType());
		assertEquals(name, v.getNameValue());
		assertEquals(category, v.getTypeValue());
		assertTrue(type.supportsRename);
	}

	// ------------------------------------------------------------------
	// RenameFieldGatherJson: the exact renamed text
	// ------------------------------------------------------------------

	@Test
	public void everyKindOfNameIsRenamedExactlyAndTheOutputNameIsNot() {
		String renamed = rename(ALL, allKinds());
		assertEquals(ALL_RENAMED, renamed);
		assertTrue("the renamed text must stay valid JSON", isValidJson(renamed));
		assertFalse("the output name must keep its own name", renamed.contains("\"output\": { \"new_v\""));
	}

	@Test
	public void multibyteAndEmojiTextBeforeTheEditsIsKeptAndTheEditsStillLand() {
		String json = "{\"//\":\"caf\u00e9 \uD83D\uDE00\",\"variable\":{\"x\":{}},"
				+ "\"output\":{\"o\":{\"value\":\"${var.x}\"}}}";
		RenameRequests req = new RenameRequests();
		req.addVariableReplacement("x", "y");
		String expected = "{\"//\":\"caf\u00e9 \uD83D\uDE00\",\"variable\":{\"y\":{}},"
				+ "\"output\":{\"o\":{\"value\":\"${var.y}\"}}}";
		assertEquals(expected, rename(json, req));
		assertTrue(isValidJson(rename(json, req)));
	}

	@Test
	public void anEscapedNameIsReplacedOverItsWholeSourceSpan() {
		// "old\u005fv" decodes to old_v and the escape must be replaced as well.
		String json = "{\"variable\":{\"old\\u005fv\":{}},"
				+ "\"output\":{\"o\":{\"value\":\"${var.old_v}\"}}}";
		RenameRequests req = new RenameRequests();
		req.addVariableReplacement("old_v", "new");
		assertEquals("{\"variable\":{\"new\":{}},\"output\":{\"o\":{\"value\":\"${var.new}\"}}}",
				rename(json, req));

		byte[] data = json.getBytes(StandardCharsets.UTF_8);
		List<RenameFieldGatherJson.ByteEdit> edits = RenameFieldGatherJson.collectByteEdits(data, req);
		assertEquals(2, edits.size());
		int defAt = byteIndexOf(data, "old\\u005fv");
		assertEquals(defAt, edits.get(0).byteStart);
		assertEquals("the span covers the six escaped bytes as well", defAt + 10, edits.get(0).byteEnd);
	}

	@Test
	public void newNamesWithQuoteBackslashNewlineAndControlCharsAreJsonEscaped() {
		String json = "{\"variable\":{\"x\":{}}}";
		RenameRequests req = new RenameRequests();
		req.addVariableReplacement("x", "a\"b\\c\nd\u0001");
		String renamed = rename(json, req);
		assertEquals("{\"variable\":{\"a\\\"b\\\\c\\nd\\u0001\":{}}}", renamed);
		assertTrue("escaped names must keep the JSON valid", isValidJson(renamed));
	}

	@Test
	public void escapeJsonStringLeavesSpaceAndDelAndEscapesTheByteBelowSpace() {
		assertEquals("a b", RenameFieldGatherJson.escapeJsonString("a b"));
		assertEquals("\u007f", RenameFieldGatherJson.escapeJsonString("\u007f"));
		assertEquals("\\u001f", RenameFieldGatherJson.escapeJsonString("\u001f"));
		assertEquals("", RenameFieldGatherJson.escapeJsonString(null));
	}

	@Test
	public void aCategoryMismatchLeavesResourcesDataSourcesAndProviderAliasesAlone() {
		String resources = "{\"resource\":{\"aws_s3_bucket\":{\"b1\":{}}}}";
		RenameRequests wrongResource = new RenameRequests();
		wrongResource.addResourceReplacement("aws_instance", "b1", "logs");
		assertEquals(resources, rename(resources, wrongResource));

		String data = "{\"data\":{\"aws_ami\":{\"u\":{}}}}";
		RenameRequests wrongData = new RenameRequests();
		wrongData.addDataReplacement("aws_instance", "u", "ubuntu");
		assertEquals(data, rename(data, wrongData));

		String alias = "{\"provider\":{\"aws\":[{\"alias\":\"west\"}]}}";
		RenameRequests wrongProvider = new RenameRequests();
		wrongProvider.addProviderReplacement("gcp", "west", "east");
		assertEquals(alias, rename(alias, wrongProvider));

		// The provider block name is the category of an alias, so it is never a name to rename.
		RenameRequests providerName = new RenameRequests();
		providerName.addProviderReplacement("aws", "aws", "amazon");
		assertEquals(alias, rename(alias, providerName));
	}

	@Test
	public void aNameThatOnlySharesAPrefixOrALengthIsNotRenamed() {
		String json = "{\"variable\":{\"ab\":{}}}";
		RenameRequests longer = new RenameRequests();
		longer.addVariableReplacement("abc", "y");
		assertEquals(json, rename(json, longer));

		RenameRequests sameLength = new RenameRequests();
		sameLength.addVariableReplacement("cd", "y");
		assertEquals(json, rename(json, sameLength));

		RenameRequests empty = new RenameRequests();
		empty.addVariableReplacement("", "y");
		assertEquals("{\"variable\":{\"\":{}}}", rename("{\"variable\":{\"\":{}}}", empty));
	}

	// ------------------------------------------------------------------
	// RenameFieldGatherJson: null, empty and broken input
	// ------------------------------------------------------------------

	@Test
	public void nullEmptyAndRequestlessInputGivesNoEdits() {
		byte[] data = ALL.getBytes(StandardCharsets.UTF_8);
		assertTrue(RenameFieldGatherJson.collectByteEdits(null, allKinds()).isEmpty());
		assertTrue(RenameFieldGatherJson.collectByteEdits(new byte[0], allKinds()).isEmpty());
		assertTrue(RenameFieldGatherJson.collectByteEdits(data, null).isEmpty());
		assertTrue(RenameFieldGatherJson.collectByteEdits(data, new RenameRequests()).isEmpty());

		final List<String> seen = new ArrayList<>();
		assertFalse(RenameFieldGatherJson.collectCharEdits(data, new RenameRequests(),
				(o, l, t) -> seen.add(t)));
		assertTrue(seen.isEmpty());

		assertEquals(ALL, rename(ALL, new RenameRequests()));
	}

	@Test
	public void malformedJsonGivesNoEdits() {
		RenameRequests req = allKinds();
		String[] broken = {
				"{ \"variable\": { \"old_v\": {} }",
				"{ \"variable\": { \"old_v\": {} }, }",
				"5",
				"[]",
		};
		for (String json : broken) {
			assertEquals("no change for: " + json, json, rename(json, req));
			assertTrue("no byte edits for: " + json,
					RenameFieldGatherJson.collectByteEdits(json.getBytes(StandardCharsets.UTF_8), req).isEmpty());
		}

		// Nesting past the fixed depth limit is rejected by the reader as well.
		StringBuilder deep = new StringBuilder("{ \"variable\": { \"old_v\": ");
		for (int i = 0; i < 40; i++) {
			deep.append('[');
		}
		for (int i = 0; i < 40; i++) {
			deep.append(']');
		}
		deep.append(" } }");
		assertEquals(deep.toString(), rename(deep.toString(), req));
	}

	@Test
	public void aRepeatedRequestForTheSameNameYieldsOneEditAndTheFirstNewNameWins() {
		String json = "{\"variable\":{\"x\":{}},\"output\":{\"o\":{\"value\":\"${var.x}\"}}}";
		RenameRequests req = new RenameRequests();
		req.addVariableReplacement("x", "first");
		req.addVariableReplacement("x", "second");
		// Two requests match the same two spans, so four edits are found and the
		// overlapping ones are dropped: the first new name of each span wins.
		List<RenameFieldGatherJson.ByteEdit> edits =
				RenameFieldGatherJson.collectByteEdits(json.getBytes(StandardCharsets.UTF_8), req);
		assertEquals(2, edits.size());
		assertEquals("first", edits.get(0).escapedReplacement);
		assertEquals("first", edits.get(1).escapedReplacement);
		assertEquals("{\"variable\":{\"first\":{}},\"output\":{\"o\":{\"value\":\"${var.first}\"}}}",
				rename(json, req));

		final List<String> texts = new ArrayList<>();
		assertTrue(RenameFieldGatherJson.collectCharEdits(json.getBytes(StandardCharsets.UTF_8), req,
				(o, l, t) -> texts.add(t)));
		assertEquals(2, texts.size());
	}

	// ------------------------------------------------------------------
	// RenameFieldGatherJson: byte spans and char spans
	// ------------------------------------------------------------------

	@Test
	public void collectByteEditsReturnsAscendingNonOverlappingByteSpans() {
		byte[] data = ALL.getBytes(StandardCharsets.UTF_8);
		List<RenameFieldGatherJson.ByteEdit> edits =
				RenameFieldGatherJson.collectByteEdits(data, allKinds());
		assertEquals("every definition and every reference is one edit", 17, edits.size());

		int lastEnd = 0;
		for (RenameFieldGatherJson.ByteEdit e : edits) {
			assertTrue("edits must ascend: " + e.byteStart, e.byteStart >= lastEnd);
			assertTrue("a span is never empty", e.byteEnd > e.byteStart);
			assertTrue("a span stays inside the file", e.byteEnd <= data.length);
			lastEnd = e.byteEnd;
		}

		// The first edit is the variable definition, and its span is the name bytes only.
		int varDef = byteIndexOf(data, "\"old_v\"") + 1;
		assertEquals(varDef, edits.get(0).byteStart);
		assertEquals(varDef + "old_v".length(), edits.get(0).byteEnd);
		assertEquals("new_v", edits.get(0).escapedReplacement);
	}

	@Test
	public void collectCharEditsReturnsUtf16SpansWhenMultibyteTextComesFirst() {
		// The emoji is four UTF-8 bytes and two UTF-16 chars, so byte and char
		// offsets differ by three once the emoji is behind the caret.
		String json = "{\"//\":\"caf\u00e9 \uD83D\uDE00\",\"variable\":{\"x\":{},\"y\":{}},"
				+ "\"output\":{\"o\":{\"value\":\"${var.x} ${var.y}\"}}}";
		byte[] data = json.getBytes(StandardCharsets.UTF_8);
		RenameRequests req = new RenameRequests();
		req.addVariableReplacement("x", "long_name");
		req.addVariableReplacement("y", "q");

		final List<int[]> spans = new ArrayList<>();
		final List<String> texts = new ArrayList<>();
		assertTrue(RenameFieldGatherJson.collectCharEdits(data, req, (offset, length, text) -> {
			spans.add(new int[] { offset, length });
			texts.add(text);
		}));
		assertEquals(4, spans.size());

		assertEquals(json.indexOf("\"x\"") + 1, spans.get(0)[0]);
		assertEquals(1, spans.get(0)[1]);
		assertEquals("long_name", texts.get(0));
		assertEquals(json.indexOf("\"y\"") + 1, spans.get(1)[0]);
		assertEquals(1, spans.get(1)[1]);
		assertEquals("q", texts.get(1));
		assertEquals(json.indexOf("${var.x}") + 6, spans.get(2)[0]);
		assertEquals("x", json.substring(spans.get(2)[0], spans.get(2)[0] + spans.get(2)[1]));
		assertEquals(json.lastIndexOf("var.y") + 4, spans.get(3)[0]);
		assertEquals("y", json.substring(spans.get(3)[0], spans.get(3)[0] + spans.get(3)[1]));

		// Byte offsets are larger than char offsets after the multibyte text.
		List<RenameFieldGatherJson.ByteEdit> bytes = RenameFieldGatherJson.collectByteEdits(data, req);
		assertEquals(4, bytes.size());
		assertEquals(3, bytes.get(0).byteStart - spans.get(0)[0]);

		// Applying the char spans in reverse rebuilds the renamed text.
		StringBuilder sb = new StringBuilder(json);
		for (int i = spans.size() - 1; i >= 0; i--) {
			sb.replace(spans.get(i)[0], spans.get(i)[0] + spans.get(i)[1], texts.get(i));
		}
		assertEquals(rename(json, req), sb.toString());
		assertTrue(isValidJson(sb.toString()));
	}

	// ------------------------------------------------------------------
	// JsonRenameSelection: the caret boundaries
	// ------------------------------------------------------------------

	@Test
	public void theCaretOnTheFirstCharAndOnTheClosingQuoteOfANameSelectsIt() {
		String json = "{\"variable\":{\"abc\":{}}}";
		int start = json.indexOf("\"abc\"") + 1;
		expect(sel(json, start), GatheredFieldType.VARIABLE, null, "abc");
		// The parser reports nameEnd as the index of the closing quote, so the caret there is inside.
		expect(sel(json, start + 3), GatheredFieldType.VARIABLE, null, "abc");
		assertNull("one char before the name is outside", sel(json, start - 1));
		assertNull("one char after the closing quote is outside", sel(json, start + 4));
	}

	@Test
	public void theCaretOnTheDotOfAReferenceSelectsNothingButTheNameAfterItSelects() {
		String json = "{\"locals\":{\"env\":\"${local.env}\"}}";
		int dot = caret(json, "local.env", "local".length());
		assertEquals('.', json.charAt(dot));
		assertNull(sel(json, dot));
		expect(sel(json, dot + 1), GatheredFieldType.LOCAL, null, "env");

		String alias = "{\"provider\":{\"aws\":[{\"alias\":\"west\"}]},"
				+ "\"resource\":{\"a\":{\"b\":{\"provider\":\"aws.west\"}}}}";
		int aliasDot = alias.lastIndexOf("aws.west") + "aws".length();
		assertEquals('.', alias.charAt(aliasDot));
		assertNull(sel(alias, aliasDot));
		expect(sel(alias, aliasDot + 1), GatheredFieldType.PROVIDER_NAME, "aws", "west");
	}

	@Test
	public void theCaretOnANameEndsInsideEvenWhenTheNameHoldsMultibyteChars() {
		String json = "{\"variable\":{\"\u20ac\":{}}}";
		int start = json.indexOf("\"\u20ac\"") + 1;
		// "\u20ac" is three UTF-8 bytes but one UTF-16 char.
		expect(sel(json, start), GatheredFieldType.VARIABLE, null, "\u20ac");
		expect(sel(json, start + 1), GatheredFieldType.VARIABLE, null, "\u20ac");
		assertNull(sel(json, start + 2));
	}

	@Test
	public void theCaretOnAnOutputNameAProviderTypeOrACategorySelectsNothing() {
		String json = "{\"output\":{\"o\":{\"value\":\"${var.o}\"}},"
				+ "\"provider\":{\"aws\":[{\"alias\":\"west\"}]},"
				+ "\"resource\":{\"aws_s3_bucket\":{\"b1\":{}}}}";
		assertNull("an output name is not renameable", sel(json, caret(json, "\"o\"", 1)));
		assertNull("a provider type is not renameable", sel(json, caret(json, "\"aws\"", 1)));
		assertNull("a resource type is not renameable", sel(json, caret(json, "\"aws_s3_bucket\"", 1)));
		expect(sel(json, caret(json, "\"west\"", 1)), GatheredFieldType.PROVIDER_NAME, "aws", "west");
		expect(sel(json, caret(json, "\"b1\"", 1)), GatheredFieldType.RESOURCE_NAME, "aws_s3_bucket", "b1");
	}

	@Test
	public void nullArgumentsAndAnEmptyNameSelectNothing() {
		String json = "{\"variable\":{\"x\":{}}}";
		byte[] data = json.getBytes(StandardCharsets.UTF_8);
		GatherSelection v = new GatherSelection();
		assertFalse(JsonRenameSelection.select(null, json, 5, v));
		assertFalse(JsonRenameSelection.select(data, null, 5, v));
		assertFalse(JsonRenameSelection.select(data, json, 5, null));
		assertTrue(v.data.isEmpty());

		String emptyName = "{\"variable\":{\"\":{}}}";
		assertNull(sel(emptyName, emptyName.indexOf("\"\"") + 1));
	}

	@Test
	public void theCaretAfterMultibyteTextSelectsTheNameThatFollows() {
		String json = "{\"//\":\"caf\u00e9 \uD83D\uDE00\",\"variable\":{\"x\":{}},"
				+ "\"output\":{\"o\":{\"value\":\"${var.x}\"}}}";
		// The caret is a char offset; the reader reports byte spans, so this mixes the two units.
		expect(sel(json, json.indexOf("\"x\"") + 1), GatheredFieldType.VARIABLE, null, "x");
		expect(sel(json, json.indexOf("${var.x}") + 6), GatheredFieldType.VARIABLE, null, "x");
	}

	@Test
	public void escapedUnicodeNamesAreSelectedByTheirDecodedName() {
		String json = "{\"variable\":{\"old\\u005fv\":{}},"
				+ "\"output\":{\"o\":{\"value\":\"${var.old_v}\"}}}";
		expect(sel(json, caret(json, "old\\u005fv", 0)), GatheredFieldType.VARIABLE, null, "old_v");
		expect(sel(json, caret(json, "${var.old_v}", 6)), GatheredFieldType.VARIABLE, null, "old_v");
	}

	@Test
	public void dataSourceAndModuleDefinitionsAndReferencesAreSelected() {
		String json = "{\"data\":{\"aws_ami\":{\"u\":{}}},\"module\":{\"net\":{}},"
				+ "\"resource\":{\"a\":{\"b\":{\"x\":\"${data.aws_ami.u.id} ${module.net.id}\"}}}}";
		expect(sel(json, caret(json, "\"u\"", 1)), GatheredFieldType.DATASOURCE_NAME, "aws_ami", "u");
		expect(sel(json, caret(json, "data.aws_ami.u.id", "data.aws_ami.".length())),
				GatheredFieldType.DATASOURCE_NAME, "aws_ami", "u");
		expect(sel(json, caret(json, "\"net\"", 1)), GatheredFieldType.MODULE_NAME, null, "net");
		expect(sel(json, caret(json, "module.net.id", "module.".length())),
				GatheredFieldType.MODULE_NAME, null, "net");
	}

	@Test
	public void aCaretBeyondTheTextSelectsNothing() {
		String json = "{\"variable\":{\"x\":{}}}";
		assertNull(sel(json, json.length() + 5));
		assertNull(sel(json, -3));
	}
}
