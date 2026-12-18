package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CompletionEngineTest {

	static ProjectFixture fx;
	static final String SCHEMA_JSON = "{\"format_version\":\"1.0\",\"provider_schemas\":{\"registry.opentofu.org/hashicorp/aws\":{"
			+ "\"provider\":{\"version\":0,\"block\":{}},"
			+ "\"resource_schemas\":{"
			+ "\"aws_s3_bucket\":{\"version\":0,\"block\":{\"attributes\":{"
			+ "\"arn\":{\"type\":\"string\",\"description\":\"The ARN\",\"computed\":true},"
			+ "\"bucket\":{\"type\":\"string\",\"description_kind\":\"plain\",\"optional\":true,\"computed\":true},"
			+ "\"id\":{\"type\":\"string\",\"optional\":true,\"computed\":true},"
			+ "\"tags\":{\"type\":[\"map\",\"string\"],\"optional\":true}},"
			+ "\"block_types\":{\"versioning\":{\"nesting_mode\":\"list\",\"block\":{\"attributes\":{\"enabled\":{\"type\":\"bool\",\"optional\":true},\"mfa_delete\":{\"type\":\"bool\",\"optional\":true}}},\"max_items\":1}}}},"
			+ "\"aws_instance\":{\"version\":1,\"block\":{\"attributes\":{"
			+ "\"ami\":{\"type\":\"string\",\"required\":true},"
			+ "\"public_ip\":{\"type\":\"string\",\"computed\":true},"
			+ "\"root_block_device\":{\"type\":[\"list\",[\"object\",{\"volume_id\":\"string\",\"volume_size\":\"number\"}]],\"computed\":true}}}},"
			+ "\"aws_vpc\":{\"version\":1,\"block\":{\"attributes\":{\"cidr_block\":{\"type\":\"string\",\"optional\":true}}}}"
			+ "},"
			+ "\"data_source_schemas\":{"
			+ "\"aws_ami\":{\"version\":0,\"block\":{\"attributes\":{\"id\":{\"type\":\"string\",\"computed\":true},\"name\":{\"type\":\"string\",\"computed\":true},\"most_recent\":{\"type\":\"bool\",\"optional\":true}}}},"
			+ "\"aws_region\":{\"version\":0,\"block\":{\"attributes\":{\"name\":{\"type\":\"string\",\"computed\":true}}}}"
			+ "}}}}";

	static SchemaSource withSchema() throws IOException {
		final Schema s = SchemaJson.parse(new StringReader(SCHEMA_JSON));
		return f -> new SchemaSource.Result(SchemaSource.State.READY, s, "ok");
	}

	@BeforeAll
	static void setUp() throws IOException {
		fx = new ProjectFixture();
	}

	private static final class Pos {
		final String text;
		final int offset;
		Pos(String marked) {
			offset = marked.indexOf('§');
			text = marked.replace("§", "");
		}
	}

	private List<String> complete(CompletionEngine e, String marked) {
		Pos p = new Pos(marked);
		CompletionEngine.Result r = e.compute(p.text, p.offset, fx.file("new.tf"));
		assertTrue(r.recognized, "recognized: " + marked);
		return r.texts();
	}

	private List<String> noSchema(String marked) {
		return complete(new CompletionEngine(SchemaSource.NONE), marked);
	}

	private List<String> schema(String marked) throws IOException {
		return complete(new CompletionEngine(withSchema()), marked);
	}

	@Test
	// r[verify assist.var-names]
	void varNamesFromWholeProject() {
		assertEquals(Arrays.asList("env", "region"), noSchema("x = var.§"));
		assertEquals(Arrays.asList("region"), noSchema("x = var.r§"));
		assertEquals(Arrays.asList("region"), noSchema("x = \"a-${var.re§}\""));
	}

	@Test
	void varIncludesNamesOfTheUnsavedCurrentFile() {
		assertEquals(Arrays.asList("env", "newvar", "region"),
				noSchema("variable \"newvar\" {}\nx = var.§"));
	}

	@Test
	void localNames() {
		assertEquals(Arrays.asList("prefix", "second", "tags"), noSchema("x = local.§"));
		assertEquals(Arrays.asList("second"), noSchema("x = local.se§"));
	}

	@Test
	void moduleNames() {
		assertEquals(Arrays.asList("net", "other"), noSchema("x = module.§"));
	}

	@Test
	void moduleOutputsOfALocalModule() {
		assertEquals(Arrays.asList("subnet_ids", "vpc_id"), noSchema("x = module.net.§"));
		assertEquals(Arrays.asList("vpc_id"), noSchema("x = module.net.vp§"));
	}

	@Test
	void moduleOutputsOfARemoteModuleNeedInit() {
		Pos p = new Pos("x = module.other.§");
		CompletionEngine.Result r = new CompletionEngine(SchemaSource.NONE).compute(p.text, p.offset, fx.file("new.tf"));
		assertTrue(r.items.isEmpty());
		assertTrue(r.note.contains("tofu init"));
	}

	@Test
	void moduleOutputsOfARemoteModuleUseModulesJson() throws IOException {
		ProjectFixture f2 = new ProjectFixture();
		f2.write(".terraform/modules/modules.json",
				"{\"Modules\":[{\"Key\":\"\",\"Source\":\"\",\"Dir\":\".\"},{\"Key\":\"other\",\"Source\":\"registry.terraform.io/x\",\"Dir\":\".terraform/modules/other\"}]}");
		f2.write(".terraform/modules/other/outputs.tf", "output \"vpc_arn\" {}\n");
		Pos p = new Pos("x = module.other.§");
		CompletionEngine.Result r = new CompletionEngine(SchemaSource.NONE).compute(p.text, p.offset, f2.file("new.tf"));
		assertEquals(Arrays.asList("vpc_arn"), r.texts());
	}

	@Test
	void dataTypesNamesAndAttributes() throws IOException {
		assertEquals(Arrays.asList("aws_ami.", "aws_caller_identity."), noSchema("x = data.§"));
		assertEquals(Arrays.asList("aws_ami.", "aws_caller_identity.", "aws_region."), schema("x = data.§"));
		assertEquals(Arrays.asList("aws_ami."), noSchema("x = data.aws_a§"));
		assertEquals(Arrays.asList("ubuntu"), noSchema("x = data.aws_ami.§"));
		assertEquals(Arrays.asList("id", "most_recent", "name"), schema("x = data.aws_ami.ubuntu.§"));
		assertEquals(Arrays.asList("name"), schema("x = data.aws_ami.ubuntu.na§"));
		// no schema: the project already uses data.aws_ami.ubuntu.id and sets most_recent
		assertEquals(Arrays.asList("id", "most_recent"), noSchema("x = data.aws_ami.ubuntu.§"));
	}

	@Test
	void resourceNames() {
		assertEquals(Arrays.asList("data", "logs"), noSchema("x = aws_s3_bucket.§"));
		assertEquals(Arrays.asList("logs"), noSchema("x = aws_s3_bucket.lo§"));
		assertEquals(Arrays.asList("web"), noSchema("depends_on = [aws_instance.§]"));
	}

	@Test
	void resourceAttributesFromSchema() throws IOException {
		assertEquals(Arrays.asList("arn", "bucket", "id", "tags", "versioning"), schema("x = aws_s3_bucket.logs.§"));
		assertEquals(Arrays.asList("arn"), schema("x = aws_s3_bucket.logs.ar§"));
		assertEquals(Arrays.asList("enabled", "mfa_delete"), schema("x = aws_s3_bucket.logs.versioning.§"));
		assertEquals(Arrays.asList("enabled", "mfa_delete"), schema("x = aws_s3_bucket.logs.versioning[0].§"));
		assertEquals(Arrays.asList("volume_id", "volume_size"), schema("x = aws_instance.web.root_block_device[0].§"));
		assertEquals(Arrays.asList("ami", "id", "public_ip", "root_block_device"), schema("x = aws_instance.web.§"));
	}

	@Test
	void resourceAttributesWithoutSchemaUseTheProject() {
		// bucket and versioning are set in the project, arn is read by aws_instance.web, id is built in
		assertEquals(Arrays.asList("arn", "bucket", "id", "versioning"), noSchema("x = aws_s3_bucket.logs.§"));
	}

	@Test
	void resourceTypeFromSchemaOnlyStillGivesAttributes() throws IOException {
		assertEquals(Arrays.asList("cidr_block", "id"), schema("x = aws_vpc.main.§"));
	}

	@Test
	void bareReferencesNoPrefix() throws IOException {
		List<String> r = noSchema("x = §");
		assertTrue(r.containsAll(Arrays.asList("var.", "local.", "module.", "data.", "aws_s3_bucket.", "aws_instance.")), r.toString());
		assertEquals(Arrays.asList("aws_s3_bucket."), noSchema("x = aws_s3§"));
		List<String> s = schema("x = aws_v§");
		assertEquals(Arrays.asList("aws_vpc."), s);
		assertTrue(noSchema("x = va§").contains("var."));
	}

	@Test
	void selfInsideResource() throws IOException {
		List<String> r = schema("resource \"aws_instance\" \"web\" {\n  provisioner \"local-exec\" {\n    command = self.§\n  }\n}");
		assertEquals(Arrays.asList("ami", "id", "public_ip", "root_block_device"), r);
	}

	@Test
	void eachCountPathTerraform() {
		assertEquals(Arrays.asList("key", "value"), noSchema("x = each.§"));
		assertEquals(Arrays.asList("index"), noSchema("x = count.§"));
		assertEquals(Arrays.asList("cwd", "module", "root"), noSchema("x = path.§"));
		assertEquals(Arrays.asList("workspace"), noSchema("x = terraform.§"));
	}

	@Test
	// r[verify assist.code-only]
	void notInCommentsOrPlainStringsOrArgumentNames() {
		CompletionEngine e = new CompletionEngine(SchemaSource.NONE);
		for (String m : new String[] { "# x = var.§", "x = \"plain var.§\"", "x = <<EOT\nvar.§\nEOT\n" }) {
			Pos p = new Pos(m);
			assertFalse(e.compute(p.text, p.offset, fx.file("new.tf")).recognized, m);
		}
		Pos p = new Pos("resource \"a\" \"b\" {\n  buck§\n}");
		assertFalse(e.compute(p.text, p.offset, fx.file("new.tf")).recognized);
	}

	@Test
	void unknownRootsGiveNothing() {
		assertTrue(noSchema("x = foo.§").isEmpty());
		assertTrue(noSchema("x = a_b.c.§").isEmpty());
		assertTrue(noSchema("x = 1.§").isEmpty());
		assertTrue(noSchema("x = foo(1).§").isEmpty());
		assertTrue(noSchema("x = var.region.§").isEmpty());
	}

	@Test
	void worksWhenTheCurrentLineDoesNotParse() {
		// the text after the cursor is broken, as it is while typing
		assertEquals(Arrays.asList("env", "region"), noSchema("resource \"a\" \"b\" {\n  x = var.§\n  y = \n"));
		assertEquals(Arrays.asList("env", "region"), noSchema("locals {\n  a = var.§"));
	}

	@Test
	void namesAfterAnUnclosedBlockAreStillFound() {
		assertEquals(Arrays.asList("env", "newvar", "region"),
				noSchema("resource \"a\" \"b\" {\n  x = 1\nvariable \"newvar\" {}\ny = var.§"));
	}

	@Test
	void replaceRangeIsThePrefix() {
		Pos p = new Pos("x = var.reg§");
		CompletionEngine.Result r = new CompletionEngine(SchemaSource.NONE).compute(p.text, p.offset, fx.file("new.tf"));
		assertEquals(p.offset - 3, r.replaceStart);
		assertEquals(3, r.replaceLength);
	}

	@Test
	void detailTextCarriesTypeAndDescription() throws IOException {
		Pos p = new Pos("x = var.§");
		CompletionEngine.Result r = new CompletionEngine(SchemaSource.NONE).compute(p.text, p.offset, fx.file("new.tf"));
		CompletionEngine.Candidate region = r.items.stream().filter(c -> c.text.equals("region")).findFirst().get();
		assertTrue(region.detail.contains("string") && region.detail.contains("AWS region"), region.detail);
		assertTrue(region.display.startsWith("region"));
		Pos q = new Pos("x = aws_s3_bucket.logs.§");
		CompletionEngine.Result r2 = new CompletionEngine(withSchema()).compute(q.text, q.offset, fx.file("new.tf"));
		CompletionEngine.Candidate arn = r2.items.stream().filter(c -> c.text.equals("arn")).findFirst().get();
		assertTrue(arn.detail.contains("computed") && arn.detail.contains("The ARN"), arn.detail);
	}

	@Test
	void anUnsavedFileOutsideAnyFolderStillWorks() {
		CompletionEngine e = new CompletionEngine(SchemaSource.NONE);
		Pos p = new Pos("variable \"zz\" {}\nx = var.§");
		CompletionEngine.Result r = e.compute(p.text, p.offset, null);
		assertEquals(Arrays.asList("zz"), r.texts());
	}

	@Test
	void testFileInTestsFolderUsesTheParentModuleFolder() throws IOException {
		java.nio.file.Path root = java.nio.file.Files.createTempDirectory("ta-ce-mod");
		java.nio.file.Files.writeString(root.resolve("main.tf"), "variable \"from_parent\" {}\n");
		java.nio.file.Path tests = java.nio.file.Files.createDirectory(root.resolve("tests"));
		java.nio.file.Path testFile = tests.resolve("app.tftest.hcl");
		String text = "run \"x\" {\n  command = plan\n}\nx = var.";
		java.nio.file.Files.writeString(testFile, text);
		CompletionEngine e = new CompletionEngine(SchemaSource.NONE);
		CompletionEngine.Result r = e.compute(text, text.length(), testFile.toFile());
		assertTrue(r.recognized);
		assertEquals(Arrays.asList("from_parent"), r.texts());
	}
}
