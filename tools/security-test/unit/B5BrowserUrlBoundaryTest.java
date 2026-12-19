package net.terraarch.security;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Test;

import net.terraarch.util.BrowserUrlGuard;

/**
 * B5 browser links. Only the three fixed https URLs of the preference page
 * may open. file, javascript, http, null, blank, and control chars are refused.
 */
public class B5BrowserUrlBoundaryTest {

	static final String UPDATE = "https://terraarch.net/update";
	static final String ISSUES = "https://github.com/nathantippy/eclipse-terra-arch/issues";
	static final String SPONSORS = "https://github.com/sponsors/kmf-lab";

	@Test
	public void guardAcceptsTheThreeHttpsUrlsAndRefusesTheRest() {
		assertTrue(BrowserUrlGuard.isAllowedUrl(UPDATE));
		assertTrue(BrowserUrlGuard.isAllowedUrl(ISSUES));
		assertTrue(BrowserUrlGuard.isAllowedUrl(SPONSORS));
		assertTrue(BrowserUrlGuard.isAllowedUrl("HTTPS://terraarch.net/update"));
		assertFalse(BrowserUrlGuard.isAllowedUrl("file:///tmp/x"));
		assertFalse(BrowserUrlGuard.isAllowedUrl("javascript:alert(1)"));
		assertFalse(BrowserUrlGuard.isAllowedUrl("http://terraarch.net/update"));
		assertFalse(BrowserUrlGuard.isAllowedUrl("mailto:a@b.c"));
		assertFalse(BrowserUrlGuard.isAllowedUrl(null));
		assertFalse(BrowserUrlGuard.isAllowedUrl(""));
		assertFalse(BrowserUrlGuard.isAllowedUrl("   "));
		assertFalse(BrowserUrlGuard.isAllowedUrl("https://terraarch.net/update\n"));
		assertFalse(BrowserUrlGuard.isAllowedUrl("https://terraarch.net/update\r"));
		assertFalse(BrowserUrlGuard.isAllowedUrl("https://terraarch.net/\0update"));
		assertFalse(BrowserUrlGuard.isAllowedUrl("https://"));
		assertFalse(BrowserUrlGuard.isAllowedUrl("not a uri"));
	}

	@Test
	public void preferencePageLaunchUrlUsesOnlyTheFixedHttpsUrls() throws Exception {
		File src = new File(B4UpdateSiteBoundaryTest.repoRoot(),
				"terra-arch/src/main/java/net/terraarch/preferences/TerraArchPreferencesPages.java");
		String text = new String(Files.readAllBytes(src.toPath()), StandardCharsets.UTF_8);
		assertTrue(text.contains(UPDATE));
		assertTrue(text.contains(ISSUES));
		assertTrue(text.contains(SPONSORS));
		Matcher m = Pattern.compile("BrowserUtils\\.launchURL\\(([^)]*)\\)").matcher(text);
		int count = 0;
		while (m.find()) {
			count++;
			String arg = m.group(1).trim();
			assertTrue(arg.equals("\"" + ISSUES + "\"") || arg.equals("\"" + SPONSORS + "\"")
					|| arg.equals("\"" + UPDATE + "\""));
		}
		assertTrue("launchURL calls", count >= 2);
	}
}
