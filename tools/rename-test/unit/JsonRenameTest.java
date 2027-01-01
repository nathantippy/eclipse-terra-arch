package net.terraarch.refactor.rename;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import com.javanut.terraform.parse.ParseBuffer;
import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;

// r[verify editor.json] r[verify rename.references] r[verify rename.batch]
public class JsonRenameTest {

	private static boolean isValidJsonConfig(String text) {
		final List<String> errors = new ArrayList<>();
		boolean ok = JsonConfigReader.read(text.getBytes(StandardCharsets.UTF_8), new JsonConfigSink() {
			@Override
			public void onError(String message, int start, int stop, int lineNumber) {
				errors.add(message);
			}
		});
		return ok && errors.isEmpty();
	}

	@Test
	public void renamesVariableAcrossHclAndJsonPreservingCommentsEscapesAndCrlfEmoji() {
		String hcl = "variable \"old_v\" {}\noutput \"o\" { value = var.old_v }\n";
		String json = "{\r\n"
				+ "  \"//\": \"comment ${var.old_v} untouched\",\r\n"
				+ "  \"variable\": {\r\n"
				+ "    \"old\\u005fv\": { \"description\": \"${var.old_v}\" },\r\n"
				+ "    \"old_v_other\": {}\r\n"
				+ "  },\r\n"
				+ "  \"locals\": {\r\n"
				+ "    \"e\": \"\uD83D\uDE00 $${var.old_v} ${var.old_v} %{if var.old_v}yes%{endif} ${var.old_v_other}\"\r\n"
				+ "  }\r\n"
				+ "}\r\n";

		RenameRequests req = new RenameRequests();
		req.addVariableReplacement("old_v", "new_v");

		String hclRenamed = HeadlessRename.renameFile(new ParseBuffer(), "/mod/main.tf", hcl, req);
		assertEquals("variable \"new_v\" {}\noutput \"o\" { value = var.new_v }\n", hclRenamed);

		String jsonRenamed = RenameFieldGatherJson.renameText(json, req);
		String expectedJson = "{\r\n"
				+ "  \"//\": \"comment ${var.old_v} untouched\",\r\n"
				+ "  \"variable\": {\r\n"
				+ "    \"new_v\": { \"description\": \"${var.old_v}\" },\r\n"
				+ "    \"old_v_other\": {}\r\n"
				+ "  },\r\n"
				+ "  \"locals\": {\r\n"
				+ "    \"e\": \"\uD83D\uDE00 $${var.old_v} ${var.new_v} %{if var.new_v}yes%{endif} ${var.old_v_other}\"\r\n"
				+ "  }\r\n"
				+ "}\r\n";
		assertEquals(expectedJson, jsonRenamed);
		assertTrue("Renamed JSON must parse cleanly", isValidJsonConfig(jsonRenamed));

		StringBuilder sb = new StringBuilder(json);
		List<int[]> spans = new ArrayList<>();
		List<String> repls = new ArrayList<>();
		assertTrue(RenameFieldGatherJson.collectCharEdits(json.getBytes(StandardCharsets.UTF_8), req, (off, len, txt) -> {
			spans.add(new int[] { off, len });
			repls.add(txt);
		}));
		for (int i = spans.size() - 1; i >= 0; i--) {
			sb.replace(spans.get(i)[0], spans.get(i)[0] + spans.get(i)[1], repls.get(i));
		}
		assertEquals(expectedJson, sb.toString());
	}

	@Test
	public void renamesLocalModuleResourceDataAndProviderAliasInJson() {
		String json = "{\n"
				+ "  \"provider\": { \"aws\": [ { \"alias\": \"west\", \"region\": \"us-west-2\" } ] },\n"
				+ "  \"locals\": { \"env\": \"prod\" },\n"
				+ "  \"module\": { \"net\": { \"source\": \"./net\" } },\n"
				+ "  \"data\": { \"aws_ami\": { \"u\": {} } },\n"
				+ "  \"resource\": {\n"
				+ "    \"aws_s3_bucket\": { \"b1\": { \"provider\": \"aws.west\" } },\n"
				+ "    \"aws_instance\": {\n"
				+ "      \"web\": {\n"
				+ "        \"depends_on\": [\"aws_s3_bucket.b1\", \"module.net\", \"data.aws_ami.u\"],\n"
				+ "        \"ami\": \"${data.aws_ami.u.id}\",\n"
				+ "        \"tags\": { \"e\": \"${local.env}\", \"m\": \"${module.net.id}\", \"b\": \"${aws_s3_bucket.b1.arn}\" }\n"
				+ "      }\n"
				+ "    }\n"
				+ "  }\n"
				+ "}\n";

		RenameRequests req = new RenameRequests();
		req.addProviderReplacement("aws", "west", "us_west");
		req.addLocalReplacement("env", "stage");
		req.addModuleReplacement("net", "vpc_net");
		req.addDataReplacement("aws_ami", "u", "ubuntu");
		req.addResourceReplacement("aws_s3_bucket", "b1", "logs");

		String renamed = RenameFieldGatherJson.renameText(json, req);
		assertTrue(renamed.contains("\"alias\": \"us_west\""));
		assertTrue(renamed.contains("\"provider\": \"aws.us_west\""));
		assertTrue(renamed.contains("\"stage\": \"prod\""));
		assertTrue(renamed.contains("${local.stage}"));
		assertTrue(renamed.contains("\"vpc_net\": { \"source\": \"./net\" }"));
		assertTrue(renamed.contains("\"module.vpc_net\""));
		assertTrue(renamed.contains("${module.vpc_net.id}"));
		assertTrue(renamed.contains("\"ubuntu\": {}"));
		assertTrue(renamed.contains("\"data.aws_ami.ubuntu\""));
		assertTrue(renamed.contains("${data.aws_ami.ubuntu.id}"));
		assertTrue(renamed.contains("\"logs\": { \"provider\": \"aws.us_west\" }"));
		assertTrue(renamed.contains("\"aws_s3_bucket.logs\""));
		assertTrue(renamed.contains("${aws_s3_bucket.logs.arn}"));
		assertTrue("Renamed JSON must parse cleanly", isValidJsonConfig(renamed));
	}

	@Test
	public void escapesSpecialCharsAndNeverCorruptsMalformedJson() {
		assertEquals("a\\\"b\\\\c\\n\\t\\u0001", RenameFieldGatherJson.escapeJsonString("a\"b\\c\n\t\u0001"));

		String json = "{\"variable\":{\"x\":{}}}";
		RenameRequests req = new RenameRequests();
		req.addVariableReplacement("x", "a\"b");
		String renamed = RenameFieldGatherJson.renameText(json, req);
		assertEquals("{\"variable\":{\"a\\\"b\":{}}}", renamed);
		assertTrue("Escaped JSON must remain valid JSON", isValidJsonConfig(renamed));

		String broken = "{\"variable\":{\"x\":{";
		assertEquals(broken, RenameFieldGatherJson.renameText(broken, req));
		assertFalse(RenameFieldGatherJson.collectCharEdits(broken.getBytes(StandardCharsets.UTF_8), req, (o, l, t) -> {
			throw new AssertionError("Should not emit edits for malformed JSON");
		}));
	}
}
