package net.terraarch.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import net.terraarch.quickfix.LockFileVersions;
import net.terraarch.quickfix.LockFileVersions.Locked;

/**
 * B7 lock file boundary. The parser reads .terraform.lock.hcl text only.
 * It returns provider versions. It does not create or change files.
 *
 * Spec rule quickfix.versions: LockFileVersions.parse is the owner of the
 * lock-file text parse that names the provider version.
 */
public class B7LockFileBoundaryTest {

	// r[verify quickfix.versions]
	@Test
	public void lockParseReturnsOnlyProviderVersionsAndLeavesTheFolderAlone() throws Exception {
		File dir = Files.createTempDirectory("b7-lock-").toFile();
		File lock = new File(dir, ".terraform.lock.hcl");
		String text = "# header comment\n"
				+ "provider \"registry.terraform.io/hashicorp/aws\" {\n"
				+ "  version     = \"5.31.0\"\n"
				+ "  constraints = \"~> 5.0\"\n"
				+ "  hashes = [\n"
				+ "    \"h1:abc\",\n"
				+ "  ]\n"
				+ "}\n"
				+ "this is not a lock line\n"
				+ "{{{ not a lock\n"
				+ "terraform {\n"
				+ "  required_version = \">= 1.0\"\n"
				+ "}\n"
				+ "provider \"registry.terraform.io/hashicorp/random\" {\n"
				+ "  version     = \"3.6.0\"\n"
				+ "  constraints = \"3.6.0\"\n"
				+ "}\n"
				+ "provider \"no-close\n";
		try {
			Files.write(lock.toPath(), text.getBytes(StandardCharsets.UTF_8));
			String[] before = dir.list();
			Arrays.sort(before);
			long lockTime = lock.lastModified();
			long dirTime = dir.lastModified();
			String onDisk = new String(Files.readAllBytes(lock.toPath()), StandardCharsets.UTF_8);
			List<Locked> rows = LockFileVersions.parse(onDisk);
			assertEquals(2, rows.size());
			assertEquals("5.31.0", LockFileVersions.version(onDisk, "aws"));
			assertEquals("3.6.0", LockFileVersions.version(onDisk, "random"));
			assertNull(LockFileVersions.version(onDisk, "google"));
			String[] after = dir.list();
			Arrays.sort(after);
			assertEquals(Arrays.asList(before), Arrays.asList(after));
			assertEquals(1, after.length);
			assertEquals(".terraform.lock.hcl", after[0]);
			assertEquals(text, new String(Files.readAllBytes(lock.toPath()), StandardCharsets.UTF_8));
			assertEquals(lockTime, lock.lastModified());
			assertEquals(dirTime, dir.lastModified());
			File src = new File(B4UpdateSiteBoundaryTest.repoRoot(),
					"terra-arch/src/main/java/net/terraarch/quickfix/LockFileVersions.java");
			String code = new String(Files.readAllBytes(src.toPath()), StandardCharsets.UTF_8);
			assertFalse(code.contains("ProcessBuilder"));
			assertFalse(code.contains("Runtime.getRuntime"));
			assertFalse(code.contains("Files.write"));
		} finally {
			lock.delete();
			dir.delete();
		}
	}
}
