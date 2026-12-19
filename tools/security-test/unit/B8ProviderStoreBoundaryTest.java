package net.terraarch.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.file.Files;

import org.junit.Test;

import net.terraarch.ProviderStoreFile;

/**
 * B8 provider store. buildJdbcUrl makes only a local embedded jdbc:h2: file URL.
 *
 * Spec rule quickfix.versions: StorageCache reads provider versions from
 * providers.mv.db. This test checks the URL that opens that file.
 */
public class B8ProviderStoreBoundaryTest {

	// r[verify quickfix.versions]
	@Test
	public void buildJdbcUrlIsALocalEmbeddedFileUrl() throws Exception {
		File dir = Files.createTempDirectory("b8-store-").toFile();
		File db = new File(dir, "providers.mv.db");
		try {
			String url = ProviderStoreFile.buildJdbcUrl(db);
			assertTrue(url.startsWith("jdbc:h2:"));
			assertTrue(url.endsWith(";MODE=PostgreSQL;DATABASE_TO_UPPER=false"));
			assertFalse(url.contains("tcp:"));
			assertFalse(url.contains("ssl:"));
			assertFalse(url.contains("INIT="));
			assertFalse(url.contains("jndi:"));
			assertFalse(url.contains("jdbc:h2:tcp:"));
			assertFalse(url.contains("jdbc:h2:ssl:"));
			String base = db.getAbsolutePath();
			base = base.substring(0, base.length() - ".mv.db".length());
			assertEquals("jdbc:h2:" + base + ";MODE=PostgreSQL;DATABASE_TO_UPPER=false", url);
		} finally {
			db.delete();
			dir.delete();
		}
	}

	// r[verify quickfix.versions]
	@Test
	public void buildJdbcUrlRejectsNullNonMvDbAndInjectedPaths() throws Exception {
		try {
			ProviderStoreFile.buildJdbcUrl(null);
			fail("null");
		} catch (IllegalArgumentException expected) {
		}
		File dir = Files.createTempDirectory("b8-bad-").toFile();
		try {
			try {
				ProviderStoreFile.buildJdbcUrl(new File(dir, "providers.db"));
				fail("suffix");
			} catch (IllegalArgumentException expected) {
			}
			try {
				ProviderStoreFile.buildJdbcUrl(new File(dir, "providers;MODE=x.mv.db"));
				fail("semicolon");
			} catch (IllegalArgumentException expected) {
			}
			try {
				ProviderStoreFile.buildJdbcUrl(new File(dir, "jdbc:h2:tcp:host.mv.db"));
				fail("tcp");
			} catch (IllegalArgumentException expected) {
			}
			try {
				ProviderStoreFile.buildJdbcUrl(new File(dir, "jdbc:h2:ssl:host.mv.db"));
				fail("ssl");
			} catch (IllegalArgumentException expected) {
			}
			try {
				ProviderStoreFile.buildJdbcUrl(new File(dir, "INIT=RUNSCRIPT.mv.db"));
				fail("init");
			} catch (IllegalArgumentException expected) {
			}
			try {
				ProviderStoreFile.buildJdbcUrl(new File(dir, "jndi:ldap.mv.db"));
				fail("jndi");
			} catch (IllegalArgumentException expected) {
			}
		} finally {
			File[] kids = dir.listFiles();
			if (kids != null) {
				for (File kid : kids) {
					kid.delete();
				}
			}
			dir.delete();
		}
	}
}
