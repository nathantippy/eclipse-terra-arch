package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.StringReader;
import java.nio.file.Files;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

class SchemaTest {

	@Test
	void jsonParsesAttributesBlocksAndObjectTypes() throws Exception {
		Schema s = SchemaJson.parse(new StringReader(CompletionEngineTest.SCHEMA_JSON));
		assertEquals(3, s.resources.size());
		assertEquals(2, s.dataSources.size());
		Schema.Block b = s.resource("aws_s3_bucket");
		assertTrue(b.attrs.get("arn").computed);
		assertTrue(b.attrs.get("bucket").optional);
		assertEquals("map(string)", b.attrs.get("tags").type);
		assertEquals("list", b.blocks.get("versioning").nesting);
		assertNotNull(s.resource("aws_instance").attrs.get("root_block_device").objectAttrs.attrs.get("volume_size"));
		assertTrue(s.resource("aws_instance").attrs.get("ami").required);
	}

	@Test
	void jsonHandlesEscapesAndEmptyInput() throws Exception {
		String j = "{\"provider_schemas\":{\"x/y/z\":{\"resource_schemas\":{\"z_a\":{\"block\":{\"attributes\":{\"q\":{\"type\":\"string\",\"description\":\"line\\none \\u0041 \\\"q\\\"\",\"optional\":true}}}}}}}}";
		Schema s = SchemaJson.parse(new StringReader(j));
		assertTrue(s.resource("z_a").attrs.get("q").description.contains("one A \"q\""));
		assertEquals(0, SchemaJson.parse(new StringReader("{}")).resources.size());
	}

	@Test
	void binaryCacheRoundTrip() throws Exception {
		Schema s = SchemaJson.parse(new StringReader(CompletionEngineTest.SCHEMA_JSON));
		ByteArrayOutputStream bo = new ByteArrayOutputStream();
		s.write(new DataOutputStream(bo));
		Schema t = Schema.read(new DataInputStream(new ByteArrayInputStream(bo.toByteArray())));
		assertEquals(s.resources.keySet(), t.resources.keySet());
		assertEquals(s.resource("aws_s3_bucket").attrs.get("arn").description, t.resource("aws_s3_bucket").attrs.get("arn").description);
		assertNotNull(t.resource("aws_instance").attrs.get("root_block_device").objectAttrs);
	}

	/** The real program on a project that needs no download (terraform_data is built in). */
	@Test
	void realTofuSchemaOfAnInitializedProject() throws Exception {
		File cli = TofuSchemaSource.findCli(null);
		Assumptions.assumeTrue(cli != null, "tofu or terraform not installed");
		ProjectFixture f = new ProjectFixture();
		f.write("builtin.tf", "resource \"terraform_data\" \"x\" {\n  input = 1\n}\n");
		File cache = Files.createTempDirectory("ta-schema-cache").toFile();
		TofuSchemaSource src = new TofuSchemaSource(cache, null, 120);

		// not initialized: nothing is run, nothing is created
		SchemaSource.Result r0 = src.get(f.dir);
		assertEquals(SchemaSource.State.NOT_INITIALIZED, r0.state);
		assertTrue(!new File(f.dir, ".terraform").exists());

		// the test (not the plugin) runs init in its own temp folder
		ProcessBuilder pb = new ProcessBuilder(cli.getAbsolutePath(), "init", "-input=false", "-no-color");
		pb.directory(f.dir);
		pb.redirectErrorStream(true);
		Process p = pb.start();
		byte[] out = p.getInputStream().readAllBytes();
		assertEquals(0, p.waitFor(), new String(out));

		SchemaSource.Result r = src.await(f.dir, 60000);
		assertEquals(SchemaSource.State.READY, r.state, r.message);
		assertNotNull(r.schema.resource("terraform_data"));
		assertTrue(r.schema.resource("terraform_data").attrs.containsKey("input"));
		assertTrue(cache.list().length >= 1, "a cache file was written");

		// a second source (a new session) reads the cache file
		TofuSchemaSource src2 = new TofuSchemaSource(cache, null, 120);
		SchemaSource.Result r2 = src2.await(f.dir, 60000);
		assertEquals(SchemaSource.State.READY, r2.state, r2.message);
		assertTrue(r2.message.contains("cache"), r2.message);

		// the engine uses it
		CompletionEngine e = new CompletionEngine(src);
		String text = "x = terraform_data.x.";
		CompletionEngine.Result cr = e.compute(text, text.length(), f.file("new.tf"));
		assertTrue(cr.texts().contains("input") && cr.texts().contains("output") && cr.texts().contains("id"), cr.texts().toString());
	}

	/**
	 * Regression: the schema command used to run in the project folder, where it also opens the backend
	 * (S3, ...) and reads the state. That needs credentials and the network and can stall. It must run in a
	 * private folder instead. Here a backend that would fail if it were opened is added after init.
	 */
	@Test
	// r[verify assist.schema-probe]
	void schemaNeverOpensTheBackendOfTheProject() throws Exception {
		File cli = TofuSchemaSource.findCli(null);
		Assumptions.assumeTrue(cli != null, "tofu or terraform not installed");
		ProjectFixture f = new ProjectFixture();
		f.write("builtin.tf", "resource \"terraform_data\" \"x\" {\n  input = 1\n}\n");
		ProcessBuilder pb = new ProcessBuilder(cli.getAbsolutePath(), "init", "-input=false", "-no-color");
		pb.directory(f.dir);
		pb.redirectErrorStream(true);
		Process p = pb.start();
		byte[] out = p.getInputStream().readAllBytes();
		assertEquals(0, p.waitFor(), new String(out));
		// a backend that is not initialized: running the command in the project folder fails with "Backend initialization required"
		f.write("backend.tf", "terraform {\n  backend \"s3\" {\n    bucket = \"no-such-bucket-ta-test\"\n    key    = \"k\"\n    region = \"us-east-1\"\n  }\n}\n");
		ProcessBuilder direct = new ProcessBuilder(cli.getAbsolutePath(), "providers", "schema", "-json");
		direct.directory(f.dir);
		direct.redirectErrorStream(true);
		Process dp = direct.start();
		dp.getOutputStream().close();
		dp.getInputStream().readAllBytes();
		assertTrue(dp.waitFor() != 0, "the direct command is expected to fail here, which proves the backend is read");
		File cache = Files.createTempDirectory("ta-schema-cache2").toFile();
		TofuSchemaSource src = new TofuSchemaSource(cache, null, 120);
		SchemaSource.Result r = src.await(f.dir, 60000);
		assertEquals(SchemaSource.State.READY, r.state, r.message);
		assertNotNull(r.schema.resource("terraform_data"));
		// the project folder was not touched: only the files the test wrote and init made
		assertTrue(!new File(f.dir, "probe.tf").exists());
	}

	@Test
	void missingCliOrFolderIsReportedNotThrown() {
		TofuSchemaSource src = new TofuSchemaSource(null, () -> "/nonexistent/tofu", 5);
		assertEquals(SchemaSource.State.NOT_INITIALIZED, src.get(new File("/nonexistent/folder")).state);
		assertEquals(SchemaSource.State.NOT_INITIALIZED, src.get(null).state);
	}
}
