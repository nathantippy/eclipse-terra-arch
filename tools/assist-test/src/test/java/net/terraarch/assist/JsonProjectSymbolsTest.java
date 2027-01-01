package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

// r[verify editor.json]
public class JsonProjectSymbolsTest {

	@Test
	void completionFromTfProposesSymbolsFromTfJsonAndTofuJson() throws Exception {
		Path dir = Files.createTempDirectory("ta-json-assist-");
		File json = dir.resolve("vars.tf.json").toFile();
		Files.write(json.toPath(), (""
				+ "{\n"
				+ "  \"variable\": { \"json_region\": { \"description\": \"AWS region\", \"default\": \"us-east-1\" } },\n"
				+ "  \"locals\": { \"json_env\": \"prod\" },\n"
				+ "  \"module\": { \"json_net\": { \"source\": \"./net\" } },\n"
				+ "  \"resource\": { \"aws_s3_bucket\": { \"json_bucket\": { \"bucket\": \"b1\" } } },\n"
				+ "  \"data\": { \"aws_ami\": { \"json_ami\": { \"most_recent\": true } } }\n"
				+ "}\n").getBytes(StandardCharsets.UTF_8));

		File tf = dir.resolve("main.tf").toFile();
		String tfText = "locals {\n  a = var.\n  b = local.\n  c = module.\n  d = aws_s3_bucket.\n  e = data.aws_ami.\n}\n";
		Files.write(tf.toPath(), tfText.getBytes(StandardCharsets.UTF_8));

		ProjectSymbols ps = ProjectSymbols.load(dir.toFile(), tf, tfText);
		assertTrue(ps.variables.containsKey("json_region"));
		assertEquals("AWS region", ps.variables.get("json_region").description);
		assertTrue(ps.locals.containsKey("json_env"));
		assertTrue(ps.modules.containsKey("json_net"));
		assertEquals("./net", ps.modules.get("json_net").source);
		assertTrue(ps.resources.containsKey("aws_s3_bucket"));
		assertTrue(ps.resources.get("aws_s3_bucket").containsKey("json_bucket"));
		assertTrue(ps.data.containsKey("aws_ami"));
		assertTrue(ps.data.get("aws_ami").containsKey("json_ami"));

		CompletionEngine engine = new CompletionEngine(SchemaSource.NONE);
		int varOff = tfText.indexOf("var.") + 4;
		assertTrue(engine.compute(tfText, varOff, tf).texts().contains("json_region"));
		int localOff = tfText.indexOf("local.") + 6;
		assertTrue(engine.compute(tfText, localOff, tf).texts().contains("json_env"));
	}

	@Test
	void overrideJsonIsSkippedAndTofuJsonHidesTfJsonTwin() throws Exception {
		Path dir = Files.createTempDirectory("ta-json-assist-twin-");
		Files.write(dir.resolve("override.tf.json"), "{\"variable\":{\"ov_var\":{}}}".getBytes(StandardCharsets.UTF_8));
		Files.write(dir.resolve("dev_override.tofu.json"), "{\"variable\":{\"ov_tofu\":{}}}".getBytes(StandardCharsets.UTF_8));
		Files.write(dir.resolve("main.tf.json"), "{\"variable\":{\"from_tf_json\":{}}}".getBytes(StandardCharsets.UTF_8));
		Files.write(dir.resolve("main.tofu.json"), "{\"variable\":{\"from_tofu_json\":{}}}".getBytes(StandardCharsets.UTF_8));

		ProjectSymbols ps = ProjectSymbols.load(dir.toFile(), null, null);
		assertFalse(ps.variables.containsKey("ov_var"));
		assertFalse(ps.variables.containsKey("ov_tofu"));
		assertFalse(ps.variables.containsKey("from_tf_json"));
		assertTrue(ps.variables.containsKey("from_tofu_json"));
	}
}
