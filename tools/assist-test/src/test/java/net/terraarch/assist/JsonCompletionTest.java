package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

// r[verify editor.json]
public class JsonCompletionTest {

	@Test
	void completionInsideJsonTemplatesDirectivesDirectRefsAndRootKeys() throws Exception {
		Path dir = Files.createTempDirectory("ta-json-comp-");
		File tf = dir.resolve("defs.tf").toFile();
		Files.write(tf.toPath(), (""
				+ "variable \"tf_region\" {}\n"
				+ "locals { tf_env = \"prod\" }\n"
				+ "module \"tf_net\" { source = \"./net\" }\n"
				+ "resource \"aws_s3_bucket\" \"tf_bucket\" {}\n"
				+ "data \"aws_ami\" \"tf_ami\" {}\n").getBytes(StandardCharsets.UTF_8));

		File jsonFile = dir.resolve("main.tf.json").toFile();
		CompletionEngine engine = new CompletionEngine(SchemaSource.NONE);

		String s1 = "{\"locals\":{\"a\":\"${var.\"}}";
		List<String> p1 = engine.compute(s1, s1.indexOf("var.") + 4, jsonFile).texts();
		assertTrue(p1.contains("tf_region"), "Expected tf_region in " + p1);

		String s2 = "{\"locals\":{\"a\":\"${local.\"}}";
		List<String> p2 = engine.compute(s2, s2.indexOf("local.") + 6, jsonFile).texts();
		assertTrue(p2.contains("tf_env"), "Expected tf_env in " + p2);

		String s3 = "{\"locals\":{\"a\":\"%{if var.\"}}";
		List<String> p3 = engine.compute(s3, s3.indexOf("var.") + 4, jsonFile).texts();
		assertTrue(p3.contains("tf_region"), "Expected tf_region in " + p3);

		String s4 = "{\"resource\":{\"aws_instance\":{\"w\":{\"depends_on\":[\"aws_s3_bucket.\"]}}}}";
		List<String> p4 = engine.compute(s4, s4.indexOf("aws_s3_bucket.") + "aws_s3_bucket.".length(), jsonFile).texts();
		assertTrue(p4.contains("tf_bucket"), "Expected tf_bucket in " + p4);

		String s5 = "{\"locals\":{\"a\":\"${data.aws_ami.\"}}";
		List<String> p5 = engine.compute(s5, s5.indexOf("data.aws_ami.") + "data.aws_ami.".length(), jsonFile).texts();
		assertTrue(p5.contains("tf_ami"), "Expected tf_ami in " + p5);

		String s6 = "{\"re\"}";
		List<String> p6 = engine.compute(s6, 4, jsonFile).texts();
		assertTrue(p6.contains("resource"), "Expected resource in " + p6);
		assertTrue(p6.contains("removed"), "Expected removed in " + p6);
		assertFalse(p6.contains("variable"));

		String s7 = "{\"variable\":{\"v\":{\"description\":\"hello var.\"}}}";
		assertTrue(engine.compute(s7, s7.indexOf("var.") + 4, jsonFile).texts().isEmpty());

		String s8 = "{\"locals\":{\"a\":\"$${var.\"}}";
		assertTrue(engine.compute(s8, s8.indexOf("var.") + 4, jsonFile).texts().isEmpty());

		String s9 = "{\"//\":\"${var.\"}";
		assertTrue(engine.compute(s9, s9.indexOf("var.") + 4, jsonFile).texts().isEmpty());
	}
}
