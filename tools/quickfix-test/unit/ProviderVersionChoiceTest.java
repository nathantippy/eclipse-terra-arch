package net.terraarch.quickfix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

import net.terraarch.quickfix.VersionQuickFixEdit.Edit;

/**
 * Spec rule quickfix.versions. The provider marker names one version.
 * The quick fix writes that same value. The version list is the data
 * StorageCache.visitVersions already walks. No Eclipse types.
 */
public class ProviderVersionChoiceTest {

	static String apply(String body, Edit edit) {
		return body.substring(0, edit.offset) + edit.newText + body.substring(edit.offset + edit.length);
	}

	// r[verify quickfix.versions]
	@Test
	public void markerNamesTheLastKnownVersionAndTheEditWritesIt() {
		String provider = "aws";
		String version = ProviderVersionChoice.pick(Arrays.asList("1.0.0", "2.1.0", "5.4.0"));
		assertEquals("5.4.0", version);

		String named = ProviderVersionChoice.constraint(version);
		assertEquals("~> 5.4.0", named);

		String marker = ProviderVersionChoice.markerText(provider, version);
		assertTrue(marker.contains("'" + provider + "'"));
		assertTrue(marker.contains(named));
		assertFalse(marker.contains("1.0.0"));
		assertFalse(marker.contains("2.1.0"));

		String body = "resource \"x\" \"y\" {\n}\n";
		Edit edit = VersionQuickFixEdit.editFor(body, provider, version, true);
		String result = apply(body, edit);
		assertTrue(result.contains("version = \"" + named + "\""));
	}

	// r[verify quickfix.versions]
	@Test
	public void oneKnownVersionIsTheNamedValue() {
		assertEquals("3.2.1", ProviderVersionChoice.pick(Collections.singletonList("3.2.1")));
	}

	// r[verify quickfix.versions]
	@Test
	public void blankKnownVersionsDoNotInventAValue() {
		assertNull(ProviderVersionChoice.pick(null));
		assertNull(ProviderVersionChoice.pick(Collections.<String>emptyList()));
		assertEquals("4.0.0", ProviderVersionChoice.pick(Arrays.asList("4.0.0", "  ", null)));
	}

	// r[verify quickfix.versions]
	@Test
	public void terraformMarkerNamesTheFirstOfferedValue() {
		String[] offered = ProviderVersionChoice.terraformVersions();
		assertEquals(5, offered.length);
		assertEquals("~> 1.0.0", offered[0]);
		assertEquals("~> 0.15.0", offered[1]);
		assertEquals("~> 0.14.0", offered[2]);
		assertEquals("~> 0.13.0", offered[3]);
		assertEquals("~> 0.12.0", offered[4]);

		String marker = ProviderVersionChoice.terraformMarker(offered[0]);
		assertTrue(marker.contains(offered[0]));

		String body = "resource \"x\" \"y\" {\n}\n";
		Edit edit = VersionQuickFixEdit.editFor(body, null, offered[0], false);
		String result = apply(body, edit);
		assertTrue(result.contains("required_version = \"" + offered[0] + "\""));
	}
}
