package net.terraarch.refactor.rename;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

import com.javanut.terraform.structure.GatheredFieldType;
import com.javanut.terraform.structure.walker.GatherSelection;

// r[verify editor.json] r[verify rename.references]
public class JsonRenameSelectionTest {

	static final String JSON = "{\r\n"
			+ "  \"//\": \"caf\\u00e9 \\uD83D\\uDE00 comment var.old_v\",\r\n"
			+ "  \"variable\": { \"old\\u005fv\": {}, \"other\": {} },\r\n"
			+ "  \"locals\": { \"env\": \"prod\" },\r\n"
			+ "  \"module\": { \"net\": { \"source\": \"./net\" } },\r\n"
			+ "  \"provider\": { \"aws\": [ { \"alias\": \"west\", \"region\": \"us-west-2\" } ] },\r\n"
			+ "  \"data\": { \"aws_ami\": { \"ubuntu\": {} } },\r\n"
			+ "  \"resource\": {\r\n"
			+ "    \"aws_s3_bucket\": { \"b1\": { \"provider\": \"aws.west\" } },\r\n"
			+ "    \"aws_instance\": { \"web\": {\r\n"
			+ "      \"depends_on\": [\"aws_s3_bucket.b1\", \"module.net\", \"data.aws_ami.ubuntu\"],\r\n"
			+ "      \"tags\": { \"e\": \"${local.env} ${module.net.id} ${aws_s3_bucket.b1.arn} ${var.old_v} $${var.other}\" }\r\n"
			+ "    } }\r\n"
			+ "  },\r\n"
			+ "  \"output\": { \"o\": { \"value\": \"${var.other}\" } }\r\n"
			+ "}\r\n";

	/** Selects at the caret that is {@code plus} chars after the start of {@code needle}, from occurrence {@code nth}. */
	static GatherSelection sel(String json, String needle, int nth, int plus) {
		int at = -1;
		for (int i = 0; i <= nth; i++) {
			at = json.indexOf(needle, at + 1);
		}
		assertTrue("needle missing: " + needle, at >= 0);
		GatherSelection v = new GatherSelection();
		boolean ok = JsonRenameSelection.select(json.getBytes(StandardCharsets.UTF_8), json, at + plus, v);
		if (!ok) {
			assertTrue(v.data.isEmpty());
			return null;
		}
		assertEquals(1, v.data.size());
		return v;
	}

	static void expect(GatherSelection v, GatheredFieldType type, String category, String name) {
		assertTrue("expected a selection", v != null);
		assertEquals(type, v.getType());
		assertEquals(name, v.getNameValue());
		assertEquals(category, v.getTypeValue());
		assertTrue(type.supportsRename);
	}

	@Test
	public void caretOnDefinitionsFindsVariableLocalModuleResourceDataAndProviderAlias() {
		expect(sel(JSON, "old\\u005fv", 0, 2), GatheredFieldType.VARIABLE, null, "old_v");
		expect(sel(JSON, "\"env\"", 0, 2), GatheredFieldType.LOCAL, null, "env");
		expect(sel(JSON, "\"net\"", 0, 2), GatheredFieldType.MODULE_NAME, null, "net");
		expect(sel(JSON, "\"b1\"", 0, 2), GatheredFieldType.RESOURCE_NAME, "aws_s3_bucket", "b1");
		expect(sel(JSON, "\"web\"", 0, 2), GatheredFieldType.RESOURCE_NAME, "aws_instance", "web");
		expect(sel(JSON, "\"ubuntu\"", 0, 3), GatheredFieldType.DATASOURCE_NAME, "aws_ami", "ubuntu");
		expect(sel(JSON, "\"west\"", 0, 2), GatheredFieldType.PROVIDER_NAME, "aws", "west");
	}

	@Test
	public void caretOnReferencesAfterMultibyteTextFindsTheReferencedName() {
		expect(sel(JSON, "local.env", 0, 7), GatheredFieldType.LOCAL, null, "env");
		expect(sel(JSON, "module.net.id", 0, 8), GatheredFieldType.MODULE_NAME, null, "net");
		expect(sel(JSON, "aws_s3_bucket.b1.arn", 0, 15), GatheredFieldType.RESOURCE_NAME, "aws_s3_bucket", "b1");
		expect(sel(JSON, "${var.old_v", 0, 6), GatheredFieldType.VARIABLE, null, "old_v");
		expect(sel(JSON, "data.aws_ami.ubuntu", 0, 14), GatheredFieldType.DATASOURCE_NAME, "aws_ami", "ubuntu");
		expect(sel(JSON, "\"aws.west\"", 0, 6), GatheredFieldType.PROVIDER_NAME, "aws", "west");
		expect(sel(JSON, "\"module.net\"", 0, 9), GatheredFieldType.MODULE_NAME, null, "net");
	}

	@Test
	public void caretOnCommentEscapedLiteralOutputOrPlainStringSelectsNothing() {
		assertNull(sel(JSON, "comment var.old_v", 0, 14));
		assertNull(sel(JSON, "$${var.other}", 0, 8));
		assertNull(sel(JSON, "\"o\":", 0, 1));
		assertNull(sel(JSON, "\"prod\"", 0, 2));
		assertNull(sel(JSON, "\"region\"", 0, 3));
		assertNull(sel(JSON, "\"aws\": [", 0, 2));
	}

	@Test
	public void malformedOrOverLimitJsonSelectsNothing() {
		String broken = "{ \"variable\": { \"x\": {} }";
		assertNull(sel(broken, "\"x\"", 0, 2));
		String trailing = "{ \"variable\": { \"x\": {} }, }";
		assertNull(sel(trailing, "\"x\"", 0, 2));
		StringBuilder deep = new StringBuilder("{ \"variable\": { \"x\": ");
		for (int i = 0; i < 40; i++) {
			deep.append('[');
		}
		for (int i = 0; i < 40; i++) {
			deep.append(']');
		}
		deep.append(" } }");
		assertNull(sel(deep.toString(), "\"x\"", 0, 2));
	}

	@Test
	public void charToByteCountsUtf8BytesAndClampsTheOffset() {
		String s = "a\u00e9\uD83D\uDE00b";
		assertEquals(0, JsonRenameSelection.charToByte(s, -5));
		assertEquals(1, JsonRenameSelection.charToByte(s, 1));
		assertEquals(3, JsonRenameSelection.charToByte(s, 2));
		assertEquals(7, JsonRenameSelection.charToByte(s, 4));
		assertEquals(8, JsonRenameSelection.charToByte(s, 5));
		assertEquals(8, JsonRenameSelection.charToByte(s, 99));
		assertEquals(0, JsonRenameSelection.charToByte(null, 3));
		String json = "{ \"variable\": { \"x\": {} } }";
		GatherSelection v = new GatherSelection();
		assertFalse(JsonRenameSelection.select(null, json, 0, v));
		assertFalse(JsonRenameSelection.select(json.getBytes(StandardCharsets.UTF_8), json, 0, null));
	}

	@Test
	public void selectionThenRenameChangesOnlyTheSelectedNameAndKeepsValidJson() {
		GatherSelection v = sel(JSON, "local.env", 0, 7);
		RenameRequests req = new RenameRequests();
		req.addLocalReplacement(v.getNameValue(), "stage\"x");
		String renamed = RenameFieldGatherJson.renameText(JSON, req);
		assertEquals(JSON.replace("\"env\": \"prod\"", "\"stage\\\"x\": \"prod\"")
				.replace("${local.env}", "${local.stage\\\"x}"), renamed);
		assertTrue(renamed.contains("\r\n"));
		final boolean[] bad = { false };
		com.javanut.terraform.structure.JsonConfigReader.read(renamed.getBytes(StandardCharsets.UTF_8),
				new com.javanut.terraform.structure.JsonConfigSink() {
					@Override
					public void onError(String m, int a, int b, int l) {
						bad[0] = true;
					}
				});
		assertFalse("renamed JSON must stay valid", bad[0]);
	}
}
