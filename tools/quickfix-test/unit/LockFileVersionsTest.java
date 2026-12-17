package net.terraarch.quickfix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

import net.terraarch.quickfix.LockFileVersions.Locked;
import net.terraarch.quickfix.LockFileVersions.Selection;
import net.terraarch.quickfix.VersionQuickFixEdit.Edit;

/**
 * Spec rule quickfix.versions. The lock file names the provider version.
 * The marker uses that version. No Eclipse types.
 */
public class LockFileVersionsTest {

	static String apply(String body, Edit edit) {
		return body.substring(0, edit.offset) + edit.newText + body.substring(edit.offset + edit.length);
	}

	static String block(String address, String version, String constraints) {
		return "provider \"" + address + "\" {\n"
				+ "  version     = \"" + version + "\"\n"
				+ "  constraints = \"" + constraints + "\"\n"
				+ "  hashes = [\n"
				+ "    \"h1:abc\",\n"
				+ "  ]\n"
				+ "}\n";
	}

	// r[verify quickfix.versions]
	@Test
	public void parsesAwsAndKeepsConstraints() {
		String text = "# comment\n\n" + block("registry.terraform.io/hashicorp/aws", "5.31.0", "~> 5.0");
		List<Locked> rows = LockFileVersions.parse(text);
		assertEquals(1, rows.size());
		assertEquals("5.31.0", rows.get(0).version);
		assertEquals("~> 5.0", rows.get(0).constraints);
		assertEquals("5.31.0", LockFileVersions.version(text, "aws"));
		assertEquals("5.31.0", LockFileVersions.version(text, "hashicorp/aws"));
		assertEquals("5.31.0", LockFileVersions.version(text, "registry.terraform.io/hashicorp/aws"));
		assertNull(LockFileVersions.version(text, "random"));
	}

	// r[verify quickfix.versions]
	@Test
	public void commentsBlankFilesAndBadInputDoNotThrow() {
		assertTrue(LockFileVersions.parse(null).isEmpty());
		assertTrue(LockFileVersions.parse("").isEmpty());
		assertTrue(LockFileVersions.parse("\n\n  \n").isEmpty());
		assertTrue(LockFileVersions.parse("{{{ not a lock").isEmpty());
		assertTrue(LockFileVersions.parse("provider \"no-close\nversion = \"").isEmpty());
		String commented = "# provider \"registry.terraform.io/hashicorp/aws\" {\n"
				+ "#   version = \"9.9.9\"\n"
				+ "# }\n"
				+ "/* version = \"8.8.8\" */\n";
		assertNull(LockFileVersions.version(commented, "aws"));
	}

	// r[verify quickfix.versions]
	@Test
	public void severalProvidersStaySeparate() {
		String text = block("registry.terraform.io/hashicorp/aws", "5.31.0", "~> 5.0")
				+ "\n"
				+ block("registry.terraform.io/hashicorp/random", "3.6.0", "3.6.0");
		assertEquals("5.31.0", LockFileVersions.version(text, "aws"));
		assertEquals("3.6.0", LockFileVersions.version(text, "random"));
		assertEquals("3.6.0", LockFileVersions.version(text, "hashicorp/random"));
	}

	// r[verify quickfix.versions]
	@Test
	public void markerNamesModuleLockAndEditWritesIt() {
		String module = block("registry.terraform.io/hashicorp/aws", "5.31.0", "~> 5.0");
		String project = block("registry.terraform.io/hashicorp/aws", "6.0.0", "~> 6.0");
		Selection sel = LockFileVersions.select(module, project, "aws");
		assertEquals("5.31.0", sel.moduleVersion);
		String named = ProviderVersionChoice.namedLockVersion(sel.moduleVersion, sel.versions);
		assertEquals("5.31.0", named);
		List<String> order = ProviderVersionChoice.resolutionVersions(named, sel.versions);
		assertEquals("5.31.0", order.get(0));
		assertEquals("6.0.0", order.get(1));
		assertEquals(2, order.size());

		String marker = ProviderVersionChoice.markerText("aws", named);
		assertTrue(marker.contains("~> 5.31.0"));
		assertTrue(marker.contains("'aws'"));

		String body = "terraform {\n  required_providers {\n    aws = {\n      source = \"hashicorp/aws\"\n    }\n  }\n}\n";
		Edit edit = VersionQuickFixEdit.editFor(body, "aws", order.get(0), true);
		String result = apply(body, edit);
		assertTrue(result.contains("version = \"~> 5.31.0\""));
	}

	// r[verify quickfix.versions]
	@Test
	public void newestWinsWhenTheModuleLockHasNoProvider() {
		String module = block("registry.terraform.io/hashicorp/random", "3.6.0", "3.6.0");
		String project = block("registry.terraform.io/hashicorp/aws", "4.1.0", "~> 4.0")
				+ block("registry.terraform.io/other/aws", "5.31.0", "~> 5.0");
		Selection sel = LockFileVersions.select(module, project, "aws");
		assertNull(sel.moduleVersion);
		String named = ProviderVersionChoice.namedLockVersion(sel.moduleVersion, sel.versions);
		assertEquals("5.31.0", named);
		List<String> order = ProviderVersionChoice.resolutionVersions(named, sel.versions);
		assertEquals("5.31.0", order.get(0));
		assertEquals(2, order.size());
		assertTrue(order.contains("4.1.0"));

		String body = "resource \"x\" \"y\" {\n}\n";
		Edit edit = VersionQuickFixEdit.editFor(body, "aws", named, true);
		assertTrue(apply(body, edit).contains("version = \"~> 5.31.0\""));
	}
}
