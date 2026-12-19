package net.terraarch.security;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;

/**
 * B4 install and update. The feature record, the image-updates profile,
 * and the update-repo upload target stay on the accepted HTTPS site.
 */
public class B4UpdateSiteBoundaryTest {

	@Test
	public void updateSiteStaysHttpsTerraarchNet() throws Exception {
		File root = repoRoot();
		String feature = read(new File(root, "terra-arch-feature/feature.xml"));
		String pom = read(new File(root, "pom.xml"));
		String updateRepo = read(new File(root, "update-repo/pom.xml"));
		assertTrue(feature.contains("https://terraarch.net/update"));
		int profile = pom.indexOf("<id>image-updates</id>");
		assertTrue("image-updates profile", profile >= 0);
		int next = pom.indexOf("<profile>", profile + 1);
		String block = next < 0 ? pom.substring(profile) : pom.substring(profile, next);
		assertTrue(block.contains("maven-jarsigner-plugin"));
		assertTrue(updateRepo.contains("terraarch.net"));
		assertTrue(updateRepo.contains("update"));
	}

	static File repoRoot() {
		String prop = System.getProperty("ta.repo");
		if (prop != null && prop.length() > 0) {
			return new File(prop);
		}
		File here = new File(System.getProperty("user.dir"));
		for (int i = 0; i < 6 && here != null; i++) {
			if (new File(here, "terra-arch-feature/feature.xml").isFile()) {
				return here;
			}
			here = here.getParentFile();
		}
		throw new IllegalStateException("repo root not found");
	}

	static String read(File file) throws Exception {
		return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
	}
}
