package net.terraarch.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.eclipse.core.runtime.Platform;
import org.junit.Test;
import org.osgi.framework.Bundle;

/**
 * Spec rule quickfix.versions. The marker version list comes from
 * StorageCache.visitVersions. That call needs the H2 bundle. The parser
 * jar must stay free of H2 class files.
 */
public class H2BundleTest {

	// r[verify quickfix.versions]
	@Test
	public void h2BundleIsResolvedOrActive() {
		Bundle h2 = Platform.getBundle("com.h2database");
		assertNotNull("com.h2database", h2);
		int state = h2.getState();
		assertTrue("state " + state, state == Bundle.RESOLVED || state == Bundle.ACTIVE);
	}

	// r[verify quickfix.versions]
	@Test
	public void editorBundleLoadsH2Driver() throws Exception {
		Bundle editor = editorBundle();
		Class<?> driver = editor.loadClass("org.h2.Driver");
		assertNotNull(driver);
		assertEquals("org.h2.Driver", driver.getName());
	}

	// r[verify quickfix.versions]
	@Test
	public void storageCacheStoresAndReadsAVersion() throws Exception {
		Bundle editor = editorBundle();
		Class<?> type = editor.loadClass("com.javanut.terraform.structure.StorageCache");
		Method onPath = type.getDeclaredMethod("isH2OnClasspath");
		onPath.setAccessible(true);
		assertTrue(Boolean.TRUE.equals(onPath.invoke(null)));

		File dir = File.createTempFile("ta-h2-bundle", "");
		assertTrue(dir.delete());
		assertTrue(dir.mkdir());
		File db = new File(dir, "providers.mv.db");
		try {
			// H2 2.5.252 rejects the script inside the parser jar.
			// Prepare writes the tables. StorageCache then opens the file.
			Class<?> prepareType = editor.loadClass("net.terraarch.ProviderStoreFile");
			prepareType.getMethod("prepare", File.class).invoke(null, db);
			assertTrue(db.length() > 0L);
			Constructor<?> ctor = type.getDeclaredConstructor(File.class);
			ctor.setAccessible(true);
			Object cache = ctor.newInstance(db);
			Method store = type.getMethod("storeVersions", String.class, long.class, String[].class);
			Method visit = type.getMethod("visitVersions", String.class, java.util.function.Consumer.class);
			store.invoke(cache, "aws", Long.valueOf(1L), new String[] { "5.4.0" });
			List<String> found = new ArrayList<String>();
			visit.invoke(cache, "aws", (java.util.function.Consumer<String>) found::add);
			assertEquals(1, found.size());
			assertEquals("5.4.0", found.get(0));
		} finally {
			File[] children = dir.listFiles();
			if (children != null) {
				for (File child : children) {
					child.delete();
				}
			}
			dir.delete();
		}
	}

	// r[verify quickfix.versions]
	@Test
	public void parserJarHasNoH2Entries() throws Exception {
		Bundle editor = editorBundle();
		java.net.URL entry = editor.getEntry("lib/terraform-parser.jar");
		assertNotNull("lib/terraform-parser.jar", entry);
		int count = 0;
		try (InputStream in = entry.openStream(); ZipInputStream zip = new ZipInputStream(in)) {
			ZipEntry item;
			while ((item = zip.getNextEntry()) != null) {
				if (item.getName().indexOf("org/h2/") >= 0) {
					count++;
				}
			}
		}
		assertEquals(0, count);
	}

	private static Bundle editorBundle() {
		Bundle editor = Platform.getBundle("net.TerraArch.editor");
		assertNotNull("net.TerraArch.editor", editor);
		return editor;
	}
}
