package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;

/**
 * Checks the schema loader without the real tofu program.
 * A small stand-in program prints fixed text. The probe folder is checked as files.
 */
class TofuSchemaSourceMutantsV4Test {

	private static final String READY = "Provider schema not available: ";

	@Test
	void findCliUsesAnExecutablePreferenceAndRejectsTheRest() throws IOException {
		File exe = script("ta-v4-cli", "#!/bin/sh\nexit 0\n");
		File got = TofuSchemaSource.findCli(exe.getAbsolutePath());
		assertEquals(exe.getAbsolutePath(), got.getAbsolutePath());
		assertTrue(got.isFile());
		assertTrue(got.canExecute());

		File plain = file("ta-v4-plain", "nope");
		plain.setExecutable(false);
		assertNull(TofuSchemaSource.findCli(plain.getAbsolutePath()));
		assertNull(TofuSchemaSource.findCli(dir("ta-v4-dir").getAbsolutePath()));

		File fromEmpty = TofuSchemaSource.findCli("");
		File fromSpaces = TofuSchemaSource.findCli("  \t");
		File fromNull = TofuSchemaSource.findCli(null);
		if (fromNull == null) {
			assertNull(fromEmpty);
			assertNull(fromSpaces);
		} else {
			assertEquals(fromNull.getAbsolutePath(), fromEmpty.getAbsolutePath());
			assertEquals(fromNull.getAbsolutePath(), fromSpaces.getAbsolutePath());
		}
	}

	@Test
	// r[verify assist.schema-probe]
	void probeFolderTextAndLinksAreExact() throws IOException {
		File cache = dir("ta-v4-cache");
		File project = dir("ta-v4-proj");
		File providers = new File(project, ".terraform/providers");
		providers.mkdirs();
		String lock = "provider \"registry.opentofu.org/hashicorp/aws\" {\n}\n"
				+ "provider \"terraform.io/builtin/terraform\" {\n}\n"
				+ "provider \"registry.opentofu.org/acme/my.mod\" {\n}\n"
				+ "provider \"registry.opentofu.org/hashicorp/aws\" {\n}\n"
				+ "provider \"registry.example/hashicorp/terraform\" {\n}\n";
		Files.write(new File(project, ".terraform.lock.hcl").toPath(), lock.getBytes(StandardCharsets.UTF_8));
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> null, 5);
		File work = src.probeFolder(project);
		assertNotNull(work);
		assertTrue(work.getName().startsWith("probe-"));
		assertEquals(16, work.getName().substring("probe-".length()).length());
		assertEquals(work.getParentFile().getAbsolutePath(), cache.getAbsolutePath());

		String cfg = Files.readString(new File(work, "probe.tf").toPath());
		assertEquals("terraform {\n  required_providers {\n"
				+ "    terraform = { source = \"terraform.io/builtin/terraform\" }\n"
				+ "    p0-aws = { source = \"registry.opentofu.org/hashicorp/aws\" }\n"
				+ "    p1-my-mod = { source = \"registry.opentofu.org/acme/my.mod\" }\n"
				+ "    p2-terraform = { source = \"registry.example/hashicorp/terraform\" }\n"
				+ "  }\n}\n", cfg);
		assertTrue(Files.isSymbolicLink(new File(work, ".terraform/providers").toPath()));
		assertEquals(providers.getCanonicalFile().toPath(),
				Files.readSymbolicLink(new File(work, ".terraform/providers").toPath()));

		File other = dir("ta-v4-other");
		java.nio.file.Path link = new File(work, ".terraform/providers").toPath();
		Files.delete(link);
		Files.createSymbolicLink(link, other.toPath());
		File again = src.probeFolder(project);
		assertEquals(work.getAbsolutePath(), again.getAbsolutePath());
		assertEquals(providers.getCanonicalFile().toPath(), Files.readSymbolicLink(link));

		providers.delete();
		File noProv = src.probeFolder(project);
		assertEquals(work.getAbsolutePath(), noProv.getAbsolutePath());
		assertFalse(Files.exists(link));

		providers.mkdirs();
		Files.write(link, "x".getBytes(StandardCharsets.UTF_8));
		assertNull(src.probeFolder(project));
	}

	@Test
	void aProbeWithoutALockFileHasOnlyTheBuiltinProvider() throws IOException {
		File cache = dir("ta-v4-cache2");
		File project = dir("ta-v4-proj2");
		new File(project, ".terraform").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> null, 5);
		File work = src.probeFolder(project);
		assertEquals("terraform {\n  required_providers {\n"
				+ "    terraform = { source = \"terraform.io/builtin/terraform\" }\n"
				+ "  }\n}\n", Files.readString(new File(work, "probe.tf").toPath()));
		assertFalse(new File(work, ".terraform.lock.hcl").exists());
	}

	@Test
	void aStandInProgramLoadsTheSchemaAndTheCache() throws Exception {
		File cli = script("ta-v4-ok", "#!/bin/sh\n"
				+ "sleep 0.3\n"
				+ "if [ -f probe.tf ]; then\n"
				+ "  printf '%s' '{\"provider_schemas\":{}}'\n"
				+ "else\n"
				+ "  echo ran-in-project >&2\n"
				+ "  exit 1\n"
				+ "fi\n");
		File cache = dir("ta-v4-cache3");
		File project = dir("ta-v4-proj3");
		new File(project, ".terraform/providers").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);
		SchemaSource.Result first = src.get(project);
		assertEquals(SchemaSource.State.LOADING, first.state);
		assertNull(first.schema);
		assertEquals("Loading the provider schema...", first.message);

		SchemaSource.Result ready = src.await(project, 5000);
		assertEquals(SchemaSource.State.READY, ready.state);
		assertEquals("Provider schema loaded", ready.message);
		assertEquals(0, ready.schema.resources.size());
		assertEquals(0, ready.schema.providers.size());

		Thread worker = null;
		for (Thread t : Thread.getAllStackTraces().keySet()) {
			if ("TerraArch-schema".equals(t.getName())) {
				worker = t;
				break;
			}
		}
		assertNotNull(worker);
		assertTrue(worker.isDaemon());
		assertEquals(Thread.MIN_PRIORITY, worker.getPriority());

		File bin = cacheFile(cache);
		assertTrue(bin.getName().matches("schema-[0-9a-f]{24}\\.bin"));

		SchemaSource.Result memory = src.get(project);
		assertEquals(SchemaSource.State.READY, memory.state);
		assertEquals("Provider schema loaded", memory.message);
		assertEquals(0, memory.schema.resources.size());

		TofuSchemaSource second = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);
		SchemaSource.Result cached = second.await(project, 5000);
		assertEquals(SchemaSource.State.READY, cached.state);
		assertEquals("Provider schema loaded from the cache", cached.message);
		assertEquals(0, cached.schema.resources.size());

		Files.write(bin.toPath(), "nope".getBytes(StandardCharsets.UTF_8));
		TofuSchemaSource third = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);
		SchemaSource.Result fresh = third.await(project, 5000);
		assertEquals(SchemaSource.State.READY, fresh.state);
		assertEquals("Provider schema loaded", fresh.message);
		assertNotNull(fresh.schema);
	}

	@Test
	void standInFailuresUseTheFirstLineOnly() throws Exception {
		File one = script("ta-v4-err", "#!/bin/sh\nprintf '%s\\n' 'FIRST' 'SECOND' >&2\nexit 1\n");
		assertEquals(READY + "FIRST", failure(one));

		String longLine = "L".repeat(161);
		File big = script("ta-v4-long", "#!/bin/sh\nprintf '%s' '" + longLine + "' >&2\nexit 1\n");
		assertEquals(READY + "L".repeat(160), failure(big));

		File code = script("ta-v4-code", "#!/bin/sh\nprintf '%s' '{\"provider_schemas\":{}}'\nexit 3\n");
		assertEquals(READY + "exit code 3", failure(code));

		File sleep = script("ta-v4-sleep", "#!/bin/sh\nexec sleep 15\n");
		File cache = dir("ta-v4-cache-sleep");
		File project = dir("ta-v4-proj-sleep");
		new File(project, ".terraform").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> sleep.getAbsolutePath(), 1);
		SchemaSource.Result r = src.await(project, 4000);
		assertEquals(SchemaSource.State.FAILED, r.state);
		assertTrue(r.message.startsWith(READY), r.message);
		assertNull(r.schema);
	}

	@Test
	void missingProgramAndMissingFolderStayExact() throws IOException {
		File project = dir("ta-v4-none");
		TofuSchemaSource src = new TofuSchemaSource(null, () -> "/nonexistent/tofu-v4", 5);
		SchemaSource.Result none = src.get(project);
		assertEquals(SchemaSource.State.NOT_INITIALIZED, none.state);
		assertEquals("Provider schema not available: the project is not initialized (no .terraform folder). Run tofu init to get attribute names.",
				none.message);
		assertNull(none.schema);

		new File(project, ".terraform").mkdirs();
		SchemaSource.Result cli = src.get(project);
		assertEquals(SchemaSource.State.NO_CLI, cli.state);
		assertEquals("Provider schema not available: tofu or terraform was not found.", cli.message);
		assertNull(cli.schema);

		SchemaSource.Result folder = src.get(null);
		assertEquals(SchemaSource.State.NOT_INITIALIZED, folder.state);
		assertEquals("No project folder", folder.message);
	}

	private static String failure(File cli) throws Exception {
		File cache = dir("ta-v4-fail");
		File project = dir("ta-v4-fail-proj");
		new File(project, ".terraform/providers").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);
		SchemaSource.Result r = src.await(project, 5000);
		assertEquals(SchemaSource.State.FAILED, r.state);
		assertNull(r.schema);
		return r.message;
	}

	private static File cacheFile(File cache) {
		File[] files = cache.listFiles((d, n) -> n.startsWith("schema-") && n.endsWith(".bin"));
		assertNotNull(files);
		assertEquals(1, files.length);
		return files[0];
	}

	private static File dir(String name) throws IOException {
		File d = Files.createTempDirectory(name).toFile();
		d.deleteOnExit();
		return d;
	}

	private static File file(String name, String text) throws IOException {
		File f = File.createTempFile(name, ".txt");
		f.deleteOnExit();
		Files.writeString(f.toPath(), text);
		return f;
	}

	private static File script(String name, String text) throws IOException {
		File f = File.createTempFile(name, ".sh");
		f.deleteOnExit();
		Files.writeString(f.toPath(), text);
		assertTrue(f.setExecutable(true));
		return f;
	}

}
