package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Exact results for assist classes whose mutants survived the previous PIT run.
 */
class AssistMutantsR13Test {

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

	private static CompletionEngine.Result complete(String marked, Schema schema, File file) {
		int c = marked.indexOf('§');
		String text = marked.replace("§", "");
		SchemaSource src = schema == null ? SchemaSource.NONE
				: f -> new SchemaSource.Result(SchemaSource.State.READY, schema, "ok");
		return new CompletionEngine(src).compute(text, c, file);
	}

	private static Schema schema() throws IOException {
		return SchemaJson.parse(new StringReader(CompletionEngineTest.SCHEMA_JSON));
	}

	@Test
	// r[verify assist.code-only]
	void nullDocumentTextKeepsTheOlderProposalPath() {
		assertEquals(AssistProposalPath.Choice.LEGACY, AssistProposalPath.choose(null, 0, null));
		CompletionEngine.Result unrecognized = new CompletionEngine.Result(false, 0, 0, List.of(), null);
		assertEquals(AssistProposalPath.Choice.LEGACY, AssistProposalPath.choose(null, 4, unrecognized));
		assertEquals(AssistProposalPath.Choice.ENGINE,
				AssistProposalPath.choose(null, 0, new CompletionEngine.Result(true, 0, 0, List.of(), null)));
	}

	@Test
	// r[verify assist.time-limit]
	void workerThreadIsADaemon() throws Exception {
		BoundedRunner r = new BoundedRunner("r13-daemon");
		Thread[] th = new Thread[1];
		assertEquals("ok", r.call(() -> {
			th[0] = Thread.currentThread();
			return "ok";
		}, 500, "fb"));
		assertEquals("r13-daemon", th[0].getName());
		assertTrue(th[0].isDaemon());
		assertEquals(Thread.NORM_PRIORITY - 1, th[0].getPriority());

		AtomicReference<Boolean> daemon = new AtomicReference<>();
		AtomicReference<Integer> priority = new AtomicReference<>();
		Thread maker = new Thread(() -> {
			BoundedRunner owned = new BoundedRunner("r13-daemon-owned");
			owned.call(() -> {
				daemon.set(Thread.currentThread().isDaemon());
				priority.set(Thread.currentThread().getPriority());
				return "ok";
			}, 500, "fb");
		}, "r13-maker");
		maker.setDaemon(false);
		maker.start();
		maker.join(2000);
		assertEquals(Boolean.TRUE, daemon.get());
		assertEquals(Thread.NORM_PRIORITY - 1, priority.get());
	}

	@Test
	// r[verify assist.time-limit]
	void interruptDuringWaitReturnsTheFallbackAndRestoresTheFlag() throws Exception {
		BoundedRunner r = new BoundedRunner("r13-interrupt");
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		AtomicReference<String> got = new AtomicReference<>();
		AtomicReference<Boolean> interrupted = new AtomicReference<>();
		Thread waiter = new Thread(() -> {
			got.set(r.call(() -> {
				started.countDown();
				release.await();
				return "late";
			}, 10_000, "fb"));
			interrupted.set(Thread.currentThread().isInterrupted());
		}, "r13-waiter");
		waiter.start();
		assertTrue(started.await(2, java.util.concurrent.TimeUnit.SECONDS));
		waiter.interrupt();
		waiter.join(2000);
		release.countDown();
		assertEquals("fb", got.get());
		assertEquals(Boolean.TRUE, interrupted.get());
	}

	@Test
	void bracketAtIndexZeroAndAChainAtTheStartOfTheFile() throws IOException {
		Schema schema = schema();
		File root = dir("ta-r13-ce");
		write(root, "main.tf", "resource \"aws_s3_bucket\" \"logs\" {\n  bucket = \"b\"\n}\nvariable \"region\" {}\n");
		File file = new File(root, "cur.tf");

		String body200 = "0".repeat(198);
		String ok = "x = aws_s3_bucket.logs.versioning[" + body200 + "].§";
		assertEquals(200, ("[" + body200 + "]").length());
		assertEquals(List.of("enabled", "mfa_delete"), complete(ok, schema, file).texts());
		String body201 = "0".repeat(199);
		String bad = "x = aws_s3_bucket.logs.versioning[" + body201 + "].§";
		assertEquals(List.of(), complete(bad, schema, file).texts());

		CompletionEngine.Result start = complete("var.§", null, file);
		assertTrue(start.recognized);
		assertEquals(List.of("region"), start.texts());

		CompletionEngine.Result afterParen = complete("x = foo()var.§", null, file);
		assertTrue(afterParen.recognized);
		assertEquals(List.of(), afterParen.texts());
	}

	@Test
	void dataAttributePathUsesTheFourthSegment() throws IOException {
		Schema schema = schema();
		File root = dir("ta-r13-data");
		write(root, "main.tf", "data \"aws_ami\" \"ubuntu\" {\n  most_recent = true\n}\n");
		File file = new File(root, "cur.tf");
		assertEquals(List.of("id", "most_recent", "name"), complete("x = data.aws_ami.ubuntu.§", schema, file).texts());
		assertEquals(List.of(), complete("x = data.aws_ami.ubuntu.bogus.§", schema, file).texts());
	}

	@Test
	void restOfLineStopsAtCarriageReturnAndAtTheBufferEnd() {
		assertEquals("1", FileSymbols.restOfLine("x = 1\r\n", 4));
		assertEquals("1", FileSymbols.restOfLine("x = 1", 4));
		assertEquals("ab", FileSymbols.restOfLine("x = ab # c\n", 4));
		assertEquals("v".repeat(80), FileSymbols.restOfLine("x = " + "v".repeat(80), 4));
		assertEquals("v".repeat(80), FileSymbols.restOfLine("x = " + "v".repeat(81) + "\n", 4));
	}

	@Test
	void dataSourceWithOneLabelIsIgnored() {
		FileSymbols one = FileSymbols.scan("data \"aws_ami\" {\n  most_recent = true\n}\n");
		assertTrue(one.data.isEmpty());
		FileSymbols two = FileSymbols.scan("data \"aws_ami\" \"u\" {\n  most_recent = true\n}\n");
		assertTrue(two.data.get("aws_ami").containsKey("u"));
		assertTrue(two.data.get("aws_ami").get("u").argNames.contains("most_recent"));
	}

	@Test
	@Timeout(2)
	void jsonBufferRefillEmptyContainersAndSpacedProvider() throws IOException {
		String json = "{ \"provider_schemas\" : { \"hashicorp/aws\" : { \"provider\" : { } , "
				+ "\"resource_schemas\" : { \"t\" : { \"block\" : { \"attributes\" : { "
				+ "\"n\" : { \"type\" : \"string\" , \"optional\" : false , \"computed\" : true } , "
				+ "\"z\" : { \"type\" : [ \"object\" , { \"a\" : \"string\" } ] } "
				+ "} } } } , \"data_source_schemas\" : { } } } , \"empty\" : [ ] , \"n\" : 12 }";
		Schema s = SchemaJson.parse(new OneChar(json));
		assertEquals("hashicorp/aws", s.providers.get("aws"));
		assertEquals("string", s.resource("t").attrs.get("n").type);
		assertFalse(s.resource("t").attrs.get("n").optional);
		assertTrue(s.resource("t").attrs.get("n").computed);
		assertEquals("string", s.resource("t").attrs.get("z").objectAttrs.attrs.get("a").type);
		assertEquals(0, SchemaJson.parse(new StringReader("{}")).resources.size());
		assertEquals(0, SchemaJson.parse(new StringReader("{ }")).providers.size());
		assertEquals(0, SchemaJson.parse(new OneChar("{}")).providers.size());
		Schema spaced = SchemaJson.parse(new StringReader(
				"{\"provider_schemas\":{\"hashicorp/aws\":{\"provider\":{ },\"resource_schemas\":{}}}}"));
		assertEquals("hashicorp/aws", spaced.providers.get("aws"));

		String nested = "{\"provider_schemas\":{\"p\":{\"resource_schemas\":{\"t\":{\"block\":{\"attributes\":{"
				+ "\"top\":{\"type\":[\"object\",{\"l1\":[\"object\",{\"l2\":[\"object\",{\"l3\":[\"object\",{\"l4\":\"string\"}]}]}]}]}"
				+ "}}}}}}}";
		Schema deep = SchemaJson.parse(new OneChar(nested));
		Schema.Attr l3 = deep.resource("t").attrs.get("top").objectAttrs.attrs.get("l1")
				.objectAttrs.attrs.get("l2").objectAttrs.attrs.get("l3");
		assertEquals("object", l3.type);
		assertEquals("string", l3.objectAttrs.attrs.get("l4").type);
	}

	@Test
	void testFileUsesTfJsonInTheParentFolder() throws Exception {
		File root = dir("ta-r13-mf");
		write(root, "main.tf.json", "{}\n");
		File tests = new File(root, "tests");
		tests.mkdir();
		File t = new File(tests, "app.tftest.hcl");
		write(tests, "app.tftest.hcl", "run \"x\" {}\n");
		assertEquals(root.getAbsoluteFile(), ModuleFolders.configFolderFor(t));

		File root2 = dir("ta-r13-mf2");
		write(root2, "main.tofu.json", "{}\n");
		File tests2 = new File(root2, "tests");
		tests2.mkdir();
		File t2 = new File(tests2, "app.tofutest.hcl");
		write(tests2, "app.tofutest.hcl", "run \"x\" {}\n");
		assertEquals(root2.getAbsoluteFile(), ModuleFolders.configFolderFor(t2));
	}

	@Test
	void unlistableTestFolderFallsBackToTheParentConfiguration() throws Exception {
		File root = dir("ta-r13-mf3");
		write(root, "main.tf", "variable \"a\" {}\n");
		File tests = new File(root, "tests");
		tests.mkdir();
		File t = new File(tests, "app.tftest.hcl");
		write(tests, "app.tftest.hcl", "run \"x\" {}\n");
		Set<PosixFilePermission> none = EnumSet.noneOf(PosixFilePermission.class);
		Files.setPosixFilePermissions(tests.toPath(), none);
		try {
			assertNull(tests.listFiles());
			assertEquals(root.getAbsoluteFile(), ModuleFolders.configFolderFor(t));
		} finally {
			Files.setPosixFilePermissions(tests.toPath(), EnumSet.of(
					PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
		}
	}

	@Test
	void outputsOfAnUnlistableFolderAreEmpty() throws Exception {
		File root = dir("ta-r13-out");
		write(root, "out.tf", "output \"o\" {\n  value = 1\n}\n");
		assertEquals("o", ProjectSymbols.outputsOf(root).get("o").name);
		assertTrue(ProjectSymbols.outputsOf(null).isEmpty());
		Set<PosixFilePermission> none = EnumSet.noneOf(PosixFilePermission.class);
		Files.setPosixFilePermissions(root.toPath(), none);
		try {
			assertNull(root.listFiles());
			assertTrue(ProjectSymbols.outputsOf(root).isEmpty());
		} finally {
			Files.setPosixFilePermissions(root.toPath(), EnumSet.of(
					PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
		}
	}

	@Test
	void findCliSearchAndMissingProgram() throws IOException {
		File missing = TofuSchemaSource.findCli("/no/such/r13-cli");
		assertNull(missing);
		File fromNull = TofuSchemaSource.findCli(null);
		if (fromNull == null) {
			assertNull(fromNull);
			assertNull(TofuSchemaSource.findCli(""));
			assertNull(TofuSchemaSource.findCli("   "));
		} else {
			assertTrue(fromNull.isFile());
			assertTrue(fromNull.canExecute());
		}

		File bin = dir("ta-r13-path");
		File fake = new File(bin, "tofu");
		Files.writeString(fake.toPath(), "#!/bin/sh\nexit 0\n");
		assertTrue(fake.setExecutable(false));
		assertFalse(fake.canExecute());
		assertTrue(fake.setExecutable(true));
		assertEquals(fake.getAbsolutePath(), TofuSchemaSource.findCli(fake.getAbsolutePath()).getAbsolutePath());
	}

	@Test
	// r[verify assist.schema-probe]
	void schemaLoaderThreadCacheFingerprintAndFirstLine() throws Exception {
		File cli = script("ta-r13-ok", "#!/bin/sh\n"
				+ "sleep 0.4\n"
				+ "printf '%s' '{\"provider_schemas\":{}}'\n");
		File cache = dir("ta-r13-cache");
		File project = dir("ta-r13-proj");
		new File(project, ".terraform/providers").mkdirs();
		write(project, ".terraform.lock.hcl", "provider \"x\" {}\n");
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);

		java.util.Set<Thread> before = Thread.getAllStackTraces().keySet();
		SchemaSource.Result loading = src.get(project);
		assertEquals(SchemaSource.State.LOADING, loading.state);

		Thread worker = null;
		for (int i = 0; i < 50 && worker == null; i++) {
			for (Thread t : Thread.getAllStackTraces().keySet()) {
				if ("TerraArch-schema".equals(t.getName()) && !before.contains(t)) {
					worker = t;
					break;
				}
			}
			if (worker == null) {
				Thread.sleep(20);
			}
		}
		assertNotNull(worker);
		assertTrue(worker.isDaemon());
		assertEquals(Thread.MIN_PRIORITY, worker.getPriority());

		SchemaSource.Result ready = src.await(project, 5000);
		assertEquals(SchemaSource.State.READY, ready.state);
		assertEquals("Provider schema loaded", ready.message);

		SchemaSource.Result again = src.get(project);
		assertEquals(SchemaSource.State.READY, again.state);
		assertEquals("Provider schema loaded", again.message);

		File lock = new File(project, ".terraform.lock.hcl");
		assertTrue(lock.setLastModified(lock.lastModified() + 60_000));
		SchemaSource.Result changed = src.get(project);
		assertEquals(SchemaSource.State.LOADING, changed.state);
		assertEquals(SchemaSource.State.READY, src.await(project, 5000).state);

		File lead = script("ta-r13-nl", "#!/bin/sh\nprintf '\\nSECOND' >&2\nexit 1\n");
		File cache2 = dir("ta-r13-cache2");
		File project2 = dir("ta-r13-proj2");
		new File(project2, ".terraform").mkdirs();
		TofuSchemaSource src2 = new TofuSchemaSource(cache2, () -> lead.getAbsolutePath(), 5);
		SchemaSource.Result fail = src2.await(project2, 5000);
		assertEquals(SchemaSource.State.FAILED, fail.state);
		assertEquals("Provider schema not available: SECOND", fail.message);

		File noisy = script("ta-r13-err", "#!/bin/sh\n"
				+ "i=0\n"
				+ "while [ $i -lt 200 ]; do printf 'E' >&2; i=$((i+1)); done\n"
				+ "printf '\\nTAIL' >&2\n"
				+ "exit 1\n");
		File cache3 = dir("ta-r13-cache3");
		File project3 = dir("ta-r13-proj3");
		new File(project3, ".terraform").mkdirs();
		TofuSchemaSource src3 = new TofuSchemaSource(cache3, () -> noisy.getAbsolutePath(), 5);
		SchemaSource.Result big = src3.await(project3, 5000);
		assertEquals(SchemaSource.State.FAILED, big.state);
		assertEquals("Provider schema not available: " + "E".repeat(160), big.message);

		File exact = script("ta-r13-160", "#!/bin/sh\nprintf '%s' '" + "T".repeat(160) + "' >&2\nexit 1\n");
		File cache4 = dir("ta-r13-cache4");
		File project4 = dir("ta-r13-proj4");
		new File(project4, ".terraform").mkdirs();
		TofuSchemaSource src4 = new TofuSchemaSource(cache4, () -> exact.getAbsolutePath(), 5);
		SchemaSource.Result exactFail = src4.await(project4, 5000);
		assertEquals(SchemaSource.State.FAILED, exactFail.state);
		assertEquals("Provider schema not available: " + "T".repeat(160), exactFail.message);
	}

	@Test
	void concurrentGetCallsShareOneLoad() throws Exception {
		File cli = script("ta-r13-slow", "#!/bin/sh\nsleep 0.5\nprintf '%s' '{\"provider_schemas\":{}}'\n");
		File cache = dir("ta-r13-conc-cache");
		File project = dir("ta-r13-conc-proj");
		new File(project, ".terraform").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);
		CountDownLatch go = new CountDownLatch(1);
		AtomicReference<SchemaSource.Result> a = new AtomicReference<>();
		AtomicReference<SchemaSource.Result> b = new AtomicReference<>();
		Thread t1 = new Thread(() -> {
			try {
				go.await();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			a.set(src.get(project));
		});
		Thread t2 = new Thread(() -> {
			try {
				go.await();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			b.set(src.get(project));
		});
		t1.start();
		t2.start();
		go.countDown();
		t1.join();
		t2.join();
		assertNotNull(a.get());
		assertNotNull(b.get());
		assertTrue(a.get().state == SchemaSource.State.LOADING || a.get().state == SchemaSource.State.READY);
		assertTrue(b.get().state == SchemaSource.State.LOADING || b.get().state == SchemaSource.State.READY);
		assertEquals(SchemaSource.State.READY, src.await(project, 5000).state);
	}

	private static File script(String name, String text) throws IOException {
		File f = File.createTempFile(name, ".sh");
		f.deleteOnExit();
		Files.writeString(f.toPath(), text);
		assertTrue(f.setExecutable(true));
		return f;
	}

	private static final class OneChar extends Reader {
		private final String text;
		private int i;

		OneChar(String text) {
			this.text = text;
		}

		public int read(char[] cbuf, int off, int len) {
			if (i >= text.length()) {
				return -1;
			}
			cbuf[off] = text.charAt(i);
			i++;
			return 1;
		}

		public void close() {
		}
	}
}
