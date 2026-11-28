package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;

/** A test file in tests/ is colored with the names of the configuration folder above it. */
class ModuleFoldersTest {

	@Test
	void testFileNames() {
		assertTrue(ModuleFolders.isTestFile(new File("a/x.tftest.hcl")));
		assertTrue(ModuleFolders.isTestFile(new File("a/x.tofutest.hcl")));
		assertTrue(ModuleFolders.isTestFile(new File("a/x.tfmock.hcl")));
		assertFalse(ModuleFolders.isTestFile(new File("a/main.tf")));
		assertFalse(ModuleFolders.isTestFile(new File("a/terragrunt.hcl")));
	}

	@Test
	void testsFolderUsesTheFolderAbove() throws Exception {
		File root = Files.createTempDirectory("ta-mf").toFile();
		Files.writeString(new File(root, "main.tf").toPath(), "variable \"a\" {}\n");
		File tests = new File(root, "tests");
		tests.mkdir();
		File t = new File(tests, "app.tftest.hcl");
		Files.writeString(t.toPath(), "run \"x\" {}\n");
		assertEquals(root.getAbsoluteFile(), ModuleFolders.configFolderFor(t));
		// a normal file keeps its own folder
		File other = new File(tests, "other.tf");
		assertEquals(tests.getAbsoluteFile(), ModuleFolders.configFolderFor(other));
	}

	@Test
	void aTestFileBesideConfigurationKeepsItsFolder() throws Exception {
		File root = Files.createTempDirectory("ta-mf2").toFile();
		Files.writeString(new File(root, "main.tofu").toPath(), "variable \"a\" {}\n");
		File t = new File(root, "app.tftest.hcl");
		Files.writeString(t.toPath(), "run \"x\" {}\n");
		assertEquals(root.getAbsoluteFile(), ModuleFolders.configFolderFor(t));
	}

	@Test
	void noConfigurationAboveKeepsTheFolder() throws Exception {
		File root = Files.createTempDirectory("ta-mf3").toFile();
		File tests = new File(root, "tests");
		tests.mkdir();
		File t = new File(tests, "app.tftest.hcl");
		Files.writeString(t.toPath(), "run \"x\" {}\n");
		assertEquals(tests.getAbsoluteFile(), ModuleFolders.configFolderFor(t));
	}
}
