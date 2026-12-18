package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Records the arguments of the schema command with a stand-in program.
 */
class SchemaProbeArgsTest {

	@Test
	// r[verify assist.schema-probe]
	void schemaCommandUsesProvidersSchemaJsonAndTheProbeFolder() throws Exception {
		File cache = Files.createTempDirectory("ta-probe-args-cache").toFile();
		File project = Files.createTempDirectory("ta-probe-args-proj").toFile();
		new File(project, ".terraform/providers").mkdirs();
		File record = new File(cache, "args.txt");
		File cli = File.createTempFile("ta-probe-cli", ".sh");
		cli.deleteOnExit();
		String script = "#!/bin/sh\n"
				+ "printf '%s\\n' \"$0\" \"$@\" > '" + record.getAbsolutePath() + "'\n"
				+ "pwd >> '" + record.getAbsolutePath() + "'\n"
				+ "printf '%s' '{\"provider_schemas\":{}}'\n";
		Files.writeString(cli.toPath(), script);
		assertTrue(cli.setExecutable(true));

		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);
		SchemaSource.Result r = src.await(project, 5000);
		assertEquals(SchemaSource.State.READY, r.state, r.message);

		List<String> lines = Files.readAllLines(record.toPath(), StandardCharsets.UTF_8);
		assertTrue(lines.size() >= 5, lines.toString());
		assertEquals(cli.getAbsolutePath(), lines.get(0));
		assertEquals("providers", lines.get(1));
		assertEquals("schema", lines.get(2));
		assertEquals("-json", lines.get(3));
		assertEquals(4, lines.size() - 1, "only the program path, three arguments, and the working folder: " + lines);
		String cwd = lines.get(4);
		assertTrue(new File(cwd, "probe.tf").isFile(), "run uses the private probe folder: " + cwd);
		assertFalse(cwd.equals(project.getAbsolutePath()), "run does not use the project folder");
		String joined = String.join(" ", lines);
		assertFalse(joined.contains("init"));
		assertFalse(joined.contains("plan"));
		assertFalse(joined.contains("apply"));
	}
}
