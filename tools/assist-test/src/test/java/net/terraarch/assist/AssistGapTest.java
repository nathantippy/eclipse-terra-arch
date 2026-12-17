package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Exact checks for behavior that the first mutation run left alive.
 * No network. Tests that need the tofu program skip when it is absent.
 */
class AssistGapTest {

	private static HclLexer at(String s) {
		int c = s.indexOf('§');
		String t = s.replace("§", "");
		return HclLexer.scan(t, c < 0 ? t.length() : c, null);
	}

	private static File dir(String name) throws IOException {
		File d = Files.createTempDirectory(name).toFile();
		d.deleteOnExit();
		return d;
	}

	private static void write(File folder, String rel, String text) throws IOException {
		File f = new File(folder, rel);
		f.getParentFile().mkdirs();
		Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void attrFlagsUseTheFirstMatchingWord() {
		assertEquals("required", new Schema.Attr("n", "string", "d", true, true, true, null).flags());
		assertEquals("optional, computed", new Schema.Attr("n", "string", "", false, true, true, null).flags());
		assertEquals("optional", new Schema.Attr("n", "string", "", false, true, false, null).flags());
		assertEquals("computed", new Schema.Attr("n", "string", "", false, false, true, null).flags());
		assertEquals("", new Schema.Attr("n", "string", "", false, false, false, null).flags());
	}

	@Test
	void binaryCacheKeepsFlagsDataSourcesAndObjectAttrs() throws IOException {
		Schema s = new Schema();
		s.providers.put("aws", "hashicorp/aws");
		Schema.Block obj = new Schema.Block();
		obj.attrs.put("inner", new Schema.Attr("inner", "number", "in", false, false, true, null));
		Schema.Block b = new Schema.Block();
		b.attrs.put("req", new Schema.Attr("req", "string", "need", true, false, false, null));
		b.attrs.put("opt", new Schema.Attr("opt", "string", "", false, true, false, null));
		b.attrs.put("both", new Schema.Attr("both", "string", "", false, true, true, null));
		b.attrs.put("comp", new Schema.Attr("comp", "string", "", false, false, true, null));
		b.attrs.put("obj", new Schema.Attr("obj", "object", "o", false, true, false, obj));
		Schema.Block nested = new Schema.Block();
		nested.attrs.put("enabled", new Schema.Attr("enabled", "bool", "", false, true, false, null));
		b.blocks.put("net", new Schema.Nested("net", "list", nested));
		s.resources.put("t_a", b);
		Schema.Block data = new Schema.Block();
		data.attrs.put("id", new Schema.Attr("id", "string", "ident", false, false, true, null));
		s.dataSources.put("t_d", data);

		ByteArrayOutputStream bo = new ByteArrayOutputStream();
		s.write(new DataOutputStream(bo));
		Schema t = Schema.read(new DataInputStream(new ByteArrayInputStream(bo.toByteArray())));

		assertEquals("hashicorp/aws", t.providers.get("aws"));
		assertEquals("required", t.resource("t_a").attrs.get("req").flags());
		assertEquals("optional", t.resource("t_a").attrs.get("opt").flags());
		assertEquals("optional, computed", t.resource("t_a").attrs.get("both").flags());
		assertEquals("computed", t.resource("t_a").attrs.get("comp").flags());
		assertEquals("computed", t.resource("t_a").attrs.get("obj").objectAttrs.attrs.get("inner").flags());
		assertEquals("list", t.resource("t_a").blocks.get("net").nesting);
		assertEquals("optional", t.resource("t_a").blocks.get("net").block.attrs.get("enabled").flags());
		assertEquals("computed", t.dataSource("t_d").attrs.get("id").flags());
		assertEquals("ident", t.dataSource("t_d").attrs.get("id").description);
	}

	@Test
	void jsonWithSpacesParsesTypesFlagsAndNames() throws IOException {
		String j = "{\n"
				+ "  \"format_version\" : 1 ,\n"
				+ "  \"provider_schemas\" : {\n"
				+ "    \"hashicorp/aws\" : {\n"
				+ "      \"provider\" : { } ,\n"
				+ "      \"resource_schemas\" : {\n"
				+ "        \"z_a\" : {\n"
				+ "          \"block\" : {\n"
				+ "            \"attributes\" : {\n"
				+ "              \"on\" : { \"type\" : \"string\" , \"optional\" : true , \"computed\" : false } ,\n"
				+ "              \"weird\" : { \"type\" : [ \"nope\" ] , \"optional\" : true } ,\n"
				+ "              \"deep\" : { \"type\" : [ \"list\" , [ \"list\" , [ \"list\" , \"string\" ] ] ] } ,\n"
				+ "              \"three\" : { \"type\" : [ \"list\" , [ \"list\" , [ \"list\" , [ \"object\" , { \"b\" : \"string\" } ] ] ] ] } ,\n"
				+ "              \"four\" : { \"type\" : [ \"list\" , [ \"list\" , [ \"list\" , [ \"list\" , [ \"object\" , { \"c\" : \"string\" } ] ] ] ] ] } ,\n"
				+ "              \"mapped\" : { \"type\" : [ \"map\" , [ \"object\" , { \"k\" : \"string\" } ] ] } ,\n"
				+ "              \"bag\" : { \"type\" : [ \"set\" , [ \"object\" , { \"s\" : \"number\" } ] ] }\n"
				+ "            }\n"
				+ "          }\n"
				+ "        }\n"
				+ "      }\n"
				+ "    } ,\n"
				+ "    \"plain\" : { \"data_source_schemas\" : { } }\n"
				+ "  }\n"
				+ "}";
		Schema s = SchemaJson.parse(new StringReader(j));
		assertEquals("hashicorp/aws", s.providers.get("aws"));
		assertEquals("plain", s.providers.get("plain"));
		// A slash at index 0 is still removed from the short name.
		Schema slash = SchemaJson.parse(new StringReader("{\"provider_schemas\":{\"/aws\":{}}}"));
		assertEquals("/aws", slash.providers.get("aws"));
		Schema.Attr on = s.resource("z_a").attrs.get("on");
		assertTrue(on.optional);
		assertFalse(on.computed);
		assertEquals("any", s.resource("z_a").attrs.get("weird").type);
		assertEquals("list(list(list(...)))", s.resource("z_a").attrs.get("deep").type);
		assertNull(s.resource("z_a").attrs.get("deep").objectAttrs);
		assertNotNull(s.resource("z_a").attrs.get("three").objectAttrs);
		assertEquals("string", s.resource("z_a").attrs.get("three").objectAttrs.attrs.get("b").type);
		assertNull(s.resource("z_a").attrs.get("four").objectAttrs);
		assertEquals("string", s.resource("z_a").attrs.get("mapped").objectAttrs.attrs.get("k").type);
		assertEquals("number", s.resource("z_a").attrs.get("bag").objectAttrs.attrs.get("s").type);
		assertThrows(IOException.class, () -> SchemaJson.parse(new StringReader("{")));
	}

	@Test
	void descriptionIsCutAtTwoHundredCharacters() throws IOException {
		String keep = "d".repeat(200);
		String cut = "e".repeat(201);
		String esc = "line\\tA\\rB\\bC\\fD";
		String j = "{\"provider_schemas\":{\"h/aws\":{\"resource_schemas\":{\"z_a\":{\"block\":{\"attributes\":{"
				+ "\"keep\":{\"type\":\"string\",\"description\":\"" + keep + "\",\"optional\":true},"
				+ "\"cut\":{\"type\":\"string\",\"description\":\"" + cut + "\",\"optional\":true},"
				+ "\"esc\":{\"type\":\"string\",\"description\":\"" + esc + "\",\"optional\":true}"
				+ "}}}}}}}";
		Schema s = SchemaJson.parse(new StringReader(j));
		assertEquals(keep, s.resource("z_a").attrs.get("keep").description);
		assertEquals("e".repeat(197) + "...", s.resource("z_a").attrs.get("cut").description);
		assertEquals("line\tA\rB\bC\fD", s.resource("z_a").attrs.get("esc").description);
		assertEquals(200, s.resource("z_a").attrs.get("cut").description.length());
	}

	@Test
	void nestedTypeNamesTheObject() throws IOException {
		String j = "{\"provider_schemas\":{\"h/aws\":{\"resource_schemas\":{\"z_a\":{\"block\":{\"attributes\":{"
				+ "\"one\":{\"nested_type\":{\"nesting_mode\":\"single\",\"attributes\":{\"a\":{\"type\":\"string\",\"computed\":true}}}},"
				+ "\"many\":{\"nested_type\":{\"nesting_mode\":\"list\",\"attributes\":{\"b\":{\"type\":\"number\",\"optional\":true}}}}"
				+ "}}}}}}}";
		Schema s = SchemaJson.parse(new StringReader(j));
		assertEquals("object", s.resource("z_a").attrs.get("one").type);
		assertEquals("string", s.resource("z_a").attrs.get("one").objectAttrs.attrs.get("a").type);
		assertEquals("list(object)", s.resource("z_a").attrs.get("many").type);
		assertTrue(s.resource("z_a").attrs.get("many").objectAttrs.attrs.get("b").optional);
	}

	@Test
	void workerThreadIsADaemonBelowNormalPriority() {
		BoundedRunner r = new BoundedRunner("gap-worker");
		Thread[] th = new Thread[1];
		assertEquals("ok", r.call(() -> {
			th[0] = Thread.currentThread();
			return "ok";
		}, 500, "fb"));
		assertEquals("gap-worker", th[0].getName());
		assertTrue(th[0].isDaemon());
		assertEquals(Thread.NORM_PRIORITY - 1, th[0].getPriority());
		assertEquals(0L, r.fallbacks());
	}

	@Test
	void slowAndBusyCallsReturnTheGivenFallback() {
		BoundedRunner r = new BoundedRunner("gap-fallback");
		CountDownLatch never = new CountDownLatch(1);
		try {
			assertEquals("fb", r.call(() -> {
				never.await();
				return "late";
			}, 80, "fb"));
			assertEquals(1L, r.fallbacks());
			assertEquals("fb", r.call(() -> "nope", 500, "fb"));
			assertEquals(2L, r.fallbacks());
		} finally {
			never.countDown();
		}
	}

	@Test
	// r[verify assist.var-names]
	void unsavedTextBeatsTheCopyOnDisk() throws IOException {
		File root = dir("ta-gap-live");
		write(root, "main.tf", "variable \"region\" {\n  description = \"disk\"\n}\n");
		File cur = new File(root, "main.tf");
		String live = "variable \"region\" {\n  description = \"live\"\n}\n";
		ProjectSymbols ps = ProjectSymbols.load(root, cur, live);
		assertEquals("live", ps.variables.get("region").description);
	}

	@Test
	void cacheReloadsWhenTheTimeOrTheLengthChanges() throws IOException {
		File root = dir("ta-gap-cache");
		File f = new File(root, "main.tf");
		String one = "variable \"v\" {\n  description = \"one\"\n}\n";
		String two = "variable \"v\" {\n  description = \"two\"\n}\n";
		assertEquals(one.length(), two.length());
		write(root, "main.tf", one);
		assertEquals("one", ProjectSymbols.load(root, null, null).variables.get("v").description);
		long before = f.lastModified();
		write(root, "main.tf", two);
		assertTrue(f.setLastModified(before + 60_000));
		assertTrue(f.lastModified() != before);
		assertEquals(f.length(), (long) one.length());
		assertEquals("two", ProjectSymbols.load(root, null, null).variables.get("v").description);

		File root2 = dir("ta-gap-cache2");
		write(root2, "main.tf", one);
		File g = new File(root2, "main.tf");
		assertNotNull(ProjectSymbols.load(root2, null, null).variables.get("v"));
		long stamp = g.lastModified();
		long len = g.length();
		write(root2, "main.tf", one + "variable \"w\" {}\n");
		assertTrue(g.setLastModified(stamp));
		assertEquals(stamp, g.lastModified());
		assertTrue(g.length() != len);
		assertNotNull(ProjectSymbols.load(root2, null, null).variables.get("w"));
	}

	@Test
	void onlyTfAndTofuFilesAreIndexedAndTheFirstSortedNameWins() throws IOException {
		File root = dir("ta-gap-files");
		write(root, "b.tf", "variable \"v\" {\n  description = \"fromb\"\n}\noutput \"o\" {\n  description = \"ob\"\n  value = 1\n}\n");
		write(root, "a.tf", "variable \"v\" {\n  description = \"froma\"\n}\noutput \"o\" {\n  description = \"oa\"\n  value = 1\n}\n"
				+ "y = data.aws_ami.u.id\n");
		write(root, "notes.txt", "variable \"fromtxt\" {}\n");
		write(root, "extra.tofu", "variable \"fromtofu\" {}\n");
		ProjectSymbols ps = ProjectSymbols.load(root, null, null);
		assertEquals("froma", ps.variables.get("v").description);
		assertEquals("oa", ps.outputs.get("o").description);
		assertNull(ps.variables.get("fromtxt"));
		assertEquals("fromtofu", ps.variables.get("fromtofu").name);
		assertTrue(ps.usedDataAttrs.get("aws_ami").contains("id"));
	}

	@Test
	void moduleDirAcceptsAParentPath() throws IOException {
		File parent = dir("ta-gap-mod");
		File proj = new File(parent, "proj");
		File sib = new File(parent, "sib");
		File child = new File(proj, "child");
		proj.mkdirs();
		sib.mkdirs();
		child.mkdirs();
		write(proj, "main.tf", "module \"up\" {\n  source = \"../sib\"\n}\nmodule \"down\" {\n  source = \"./child\"\n}\n");
		write(sib, "out.tf", "output \"o\" {\n  description = \"d\"\n  value = 1\n}\n");
		write(child, "b.tf", "output \"z\" {\n  description = \"fromb\"\n  value = 1\n}\n");
		write(child, "a.tf", "output \"z\" {\n  description = \"froma\"\n  value = 1\n}\n");
		ProjectSymbols ps = ProjectSymbols.load(proj, null, null);
		assertEquals(sib.getCanonicalFile(), ps.moduleDir("up").getCanonicalFile());
		assertEquals(child.getCanonicalFile(), ps.moduleDir("down").getCanonicalFile());
		assertEquals("froma", ProjectSymbols.outputsOf(child).get("z").description);
		assertTrue(ProjectSymbols.outputsOf(null).isEmpty());
	}

	@Test
	void fileSymbolsRecordTypesDefaultsAndRefs() {
		String text = "variable \"region\" {\n  type = string\n  description = \"AWS region\"\n  default = \"us\"\n}\n"
				+ "variable \"bare\" {}\n"
				+ "output \"id\" {\n  description = \"the id\"\n  value = 1\n}\n"
				+ "module \"net\" {\n  source = \"./modules/net\"\n}\n"
				+ "locals {\n  prefix = \"x\"\n}\n"
				+ "resource \"aws_s3_bucket\" \"logs\" {\n  bucket = \"b\"\n  versioning {\n    enabled = true\n  }\n}\n"
				+ "data \"aws_ami\" \"u\" {\n  most_recent = true\n}\n"
				+ "x = aws_s3_bucket.logs.arn\n"
				+ "y = data.aws_ami.u.id\n"
				+ "variable \"A\" {}\nvariable \"Z\" {}\nvariable \"_a\" {}\n"
				+ "variable \"a0\" {}\nvariable \"a9\" {}\nvariable \"a-b\" {}\n";
		FileSymbols fs = FileSymbols.scan(text);
		FileSymbols.Sym region = fs.variables.get("region");
		assertEquals("string", region.type);
		assertEquals("AWS region", region.description);
		assertEquals("default", region.hasDefault);
		assertEquals("", fs.variables.get("bare").type);
		assertEquals("the id", fs.outputs.get("id").description);
		assertEquals("./modules/net", fs.modules.get("net").source);
		assertEquals("prefix", fs.locals.get("prefix").name);
		assertTrue(fs.resources.get("aws_s3_bucket").get("logs").argNames.contains("bucket"));
		assertTrue(fs.resources.get("aws_s3_bucket").get("logs").argNames.contains("versioning"));
		assertTrue(fs.data.get("aws_ami").get("u").argNames.contains("most_recent"));
		assertTrue(fs.usedResourceAttrs.get("aws_s3_bucket").contains("arn"));
		assertTrue(fs.usedDataAttrs.get("aws_ami").contains("id"));
		assertNull(fs.usedDataAttrs.get("aws_s3_bucket"));
		assertNull(fs.usedResourceAttrs.get("aws_ami"));
		assertNotNull(fs.variables.get("A"));
		assertNotNull(fs.variables.get("Z"));
		assertNotNull(fs.variables.get("_a"));
		assertNotNull(fs.variables.get("a0"));
		assertNotNull(fs.variables.get("a9"));
		assertNotNull(fs.variables.get("a-b"));
	}

	@Test
	void restOfLineAndUnquoteKeepTheExactText() {
		String eighty = "v".repeat(80);
		String eightyOne = "v".repeat(81);
		assertEquals(eighty, FileSymbols.restOfLine("x = " + eighty + "\n", 4));
		assertEquals(eighty.substring(0, 80), FileSymbols.restOfLine("x = " + eightyOne + "\n", 4));
		assertEquals("1", FileSymbols.restOfLine("x = 1 # comment\n", 4));
		assertEquals("\"a # b\"", FileSymbols.restOfLine("x = \"a # b\"\n", 4));
		assertEquals("", FileSymbols.unquote("\"\""));
		assertEquals("ab", FileSymbols.unquote("\"ab\""));
		assertEquals("abc", FileSymbols.unquote("\"abc"));
		assertEquals("plain", FileSymbols.unquote("plain"));
	}

	@Test
	void blockStackIsOuterFirstAndPercentInterpolationIsCode() {
		HclLexer l = at("resource \"a\" \"b\" {\n  provisioner \"p\" {\n    x = §");
		assertEquals(2, l.blockStack().size());
		assertEquals("resource", l.blockStack().get(0).type);
		assertEquals("provisioner", l.blockStack().get(1).type);
		assertEquals(HclLexer.Mode.CODE, at("x = \"n-%{var.§}\"").mode());
		assertTrue(at("x = \"n-%{var.§}\"").exprPosition());
		assertEquals(HclLexer.Mode.STRING, at("x = \"n-%%{var.§}\"").mode());
		assertEquals(HclLexer.Mode.CODE, at("x = <<EOT\nline %{var.§}\nEOT\n").mode());
	}

	@Test
	void openAndCloseAreReported() {
		final int[] open = { 0 };
		final int[] close = { 0 };
		String text = "resource \"a\" \"b\" {\n  x = 1\n}\n";
		HclLexer.scan(text, text.length(), new HclLexer.Handler() {
			@Override
			public void blockOpen(HclLexer.Block b, int pos) {
				open[0]++;
			}

			@Override
			public void blockClose(HclLexer.Block b, int pos) {
				close[0]++;
			}
		});
		assertEquals(1, open[0]);
		assertEquals(1, close[0]);
	}

	private static CompletionEngine.Result complete(String marked, Schema schema, File file) {
		int c = marked.indexOf('§');
		String text = marked.replace("§", "");
		SchemaSource src = schema == null ? SchemaSource.NONE : f -> new SchemaSource.Result(SchemaSource.State.READY, schema, "ok");
		return new CompletionEngine(src).compute(text, c, file);
	}

	private static CompletionEngine.Candidate one(CompletionEngine.Result r, String text) {
		for (CompletionEngine.Candidate c : r.items) {
			if (c.text.equals(text)) {
				return c;
			}
		}
		return null;
	}

	@Test
	void variableDetailUsesTypeDefaultAndDescription() throws IOException {
		File root = dir("ta-gap-detail");
		write(root, "main.tf", "");
		File file = new File(root, "main.tf");
		CompletionEngine.Result none = complete("variable \"a\" {}\nx = var.§", null, file);
		assertEquals("variable", one(none, "a").detail);
		CompletionEngine.Result onlyDef = complete("variable \"a\" {\n  default = 1\n}\nx = var.§", null, file);
		assertEquals("has default", one(onlyDef, "a").detail);
		CompletionEngine.Result onlyDesc = complete("variable \"a\" {\n  description = \"hello\"\n}\nx = var.§", null, file);
		assertEquals("hello", one(onlyDesc, "a").detail);
		CompletionEngine.Result all = complete(
				"variable \"a\" {\n  type = string\n  default = 1\n  description = \"hello\"\n}\nx = var.§", null, file);
		assertEquals("string, has default - hello", one(all, "a").detail);

		String d70 = "d".repeat(70);
		String d71 = "e".repeat(71);
		CompletionEngine.Result r70 = complete("variable \"a\" {\n  description = \"" + d70 + "\"\n}\nx = var.§", null, file);
		assertEquals("a  -  " + d70, one(r70, "a").display);
		CompletionEngine.Result r71 = complete("variable \"a\" {\n  description = \"" + d71 + "\"\n}\nx = var.§", null, file);
		assertEquals("a  -  " + d71.substring(0, 67) + "...", one(r71, "a").display);
	}

	@Test
	void keywordDisplayDropsTheTrailingDot() throws IOException {
		File root = dir("ta-gap-dot");
		write(root, "main.tf", "resource \"aws_instance\" \"web\" {\n  ami = \"a\"\n}\n");
		File file = new File(root, "cur.tf");
		CompletionEngine.Result outside = complete("x = §", null, file);
		CompletionEngine.Candidate var = one(outside, "var.");
		assertEquals("var.", var.toString());
		assertEquals("var  -  reference to var", var.display);
		assertNull(one(outside, "self."));
		CompletionEngine.Result inside = complete("resource \"aws_instance\" \"web\" {\n  x = §\n}\n", null, file);
		assertNotNull(one(inside, "self."));
	}

	@Test
	void schemaTypesNeedAPrefixOfTwoCharacters() throws IOException {
		Schema schema = SchemaJson.parse(new StringReader(CompletionEngineTest.SCHEMA_JSON));
		File root = dir("ta-gap-prefix");
		write(root, "main.tf", "resource \"aws_instance\" \"web\" {\n  ami = \"a\"\n}\n");
		File file = new File(root, "cur.tf");
		CompletionEngine.Result oneChar = complete("x = a§", schema, file);
		assertNull(one(oneChar, "aws_vpc."));
		assertNotNull(one(oneChar, "aws_instance."));
		CompletionEngine.Result two = complete("x = aw§", schema, file);
		assertNotNull(one(two, "aws_vpc."));
	}

	@Test
	void moduleAndOutputDetailsAreExact() throws IOException {
		File root = dir("ta-gap-moddetail");
		write(root, "main.tf", "module \"named\" {\n  source = \"./mod\"\n}\nmodule \"blank\" {\n}\n");
		write(root, "mod/out.tf", "output \"with\" {\n  description = \"The VPC\"\n  value = 1\n}\noutput \"bare\" {\n  value = 1\n}\n");
		File file = new File(root, "cur.tf");
		CompletionEngine.Result mods = complete("x = module.§", null, file);
		assertEquals("module, source ./mod", one(mods, "named").detail);
		assertEquals("module", one(mods, "blank").detail);
		CompletionEngine.Result outs = complete("x = module.named.§", null, file);
		assertEquals("output - The VPC", one(outs, "with").detail);
		assertEquals("output", one(outs, "bare").detail);
		CompletionEngine.Result missing = complete("x = module.nope.§", null, file);
		assertEquals("No module named nope in this project.", missing.note);
		assertTrue(missing.items.isEmpty());
	}

	@Test
	void sixIndexesWorkAndSevenDoNot() throws IOException {
		Schema schema = SchemaJson.parse(new StringReader(CompletionEngineTest.SCHEMA_JSON));
		File root = dir("ta-gap-idx");
		write(root, "main.tf", "resource \"aws_s3_bucket\" \"logs\" {\n  bucket = \"b\"\n}\n");
		File file = new File(root, "cur.tf");
		String six = "x = aws_s3_bucket.logs." + "versioning" + "[0]".repeat(6) + ".§";
		assertEquals("enabled", one(complete(six, schema, file), "enabled").text);
		String seven = "x = aws_s3_bucket.logs." + "versioning" + "[0]".repeat(7) + ".§";
		assertTrue(complete(seven, schema, file).items.isEmpty());
		String pad = "p".repeat(300);
		String far = pad + "\nx = aws_s3_bucket.logs[0].versioning.§";
		assertNotNull(one(complete(far, schema, file), "enabled"));
		String broken = "x = aws_s3_bucket.logs.versioning[\n0].§";
		assertTrue(complete(broken, schema, file).items.isEmpty());
	}

	@Test
	void namesMayUseDigitsHyphensAndTheEndsOfTheAlphabet() throws IOException {
		File root = dir("ta-gap-ident");
		write(root, "main.tf", "");
		File file = new File(root, "main.tf");
		String text = "variable \"a0\" {}\nvariable \"a9\" {}\nvariable \"a-b\" {}\nvariable \"A\" {}\nvariable \"Z\" {}\nx = var.a0§";
		CompletionEngine.Result r = complete(text, null, file);
		assertEquals("a0", one(r, "a0").text);
		CompletionEngine.Result all = complete(text.replace("var.a0§", "var.§"), null, file);
		assertNotNull(one(all, "a9"));
		assertNotNull(one(all, "a-b"));
		assertNotNull(one(all, "A"));
		assertNotNull(one(all, "Z"));
	}

	@Test
	void proposalListStopsAtFourHundred() throws IOException {
		File root = dir("ta-gap-cap");
		write(root, "main.tf", "");
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i <= 400; i++) {
			sb.append("variable \"v").append(String.format("%03d", i)).append("\" {}\n");
		}
		sb.append("x = var.§");
		CompletionEngine.Result r = complete(sb.toString(), null, new File(root, "main.tf"));
		assertEquals(400, r.items.size());
		assertNotNull(one(r, "v000"));
		assertNull(one(r, "v400"));
	}

	@Test
	void attributeDetailJoinsTypeFlagsAndDescription() throws IOException {
		Schema schema = SchemaJson.parse(new StringReader(CompletionEngineTest.SCHEMA_JSON));
		File root = dir("ta-gap-attr");
		write(root, "main.tf", "resource \"aws_s3_bucket\" \"logs\" {\n  bucket = \"b\"\n}\n");
		File file = new File(root, "cur.tf");
		CompletionEngine.Result r = complete("x = aws_s3_bucket.logs.§", schema, file);
		assertEquals("string, computed - The ARN", one(r, "arn").detail);
		assertEquals("string, optional, computed", one(r, "bucket").detail);
	}

	@Test
	void aFolderWithTerraformButNoProgramIsNoCli() throws IOException {
		File root = dir("ta-gap-nocli");
		new File(root, ".terraform").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(null, () -> "/nonexistent/tofu-gap", 5);
		assertEquals(SchemaSource.State.NO_CLI, src.get(root).state);
		SchemaSource.Result none = src.get(null);
		assertEquals(SchemaSource.State.NOT_INITIALIZED, none.state);
		assertEquals("No project folder", none.message);
	}

	@Test
	void findCliReturnsAnExecutableProgramOrNull() {
		File cli = TofuSchemaSource.findCli(null);
		Assumptions.assumeTrue(cli != null, "tofu or terraform not installed");
		assertTrue(cli.isFile() && cli.canExecute());
		assertTrue(cli.getName().equals("tofu") || cli.getName().equals("terraform"));
		File missing = TofuSchemaSource.findCli("/nonexistent/tofu-gap");
		assertNull(missing);
	}
}
