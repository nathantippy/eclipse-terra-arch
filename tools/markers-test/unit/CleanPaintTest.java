package net.terraarch.index;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import com.javanut.terraform.parse.ParseBuffer;
import com.javanut.terraform.parse.doc.DocumentTokenMap;
import com.javanut.terraform.parse.doc.ProviderConstraintImpl;
import com.javanut.terraform.parse.doc.TokenSelector;
import com.javanut.terraform.parse.doc.TypeColors;
import com.javanut.terraform.structure.StorageCache;
import com.javanut.terraform.structure.StructureDataModule;
import com.javanut.terraform.structure.StructureDataModuleManager;

import net.terraarch.index.MarkerSpecs.MarkerSpec;

/**
 * Spec rule parse.clean-paint. Runs the real parser, MarkerSpecs.specsFor,
 * and the token ids that ReconcilerScanner paints. No Eclipse.
 */
public class CleanPaintTest {

	static final String VALID = "variable \"x\" {\n  type = string\n}\n";

	static File dir;
	static File cacheFile;
	static StorageCache cache;
	static StructureDataModule module;

	@BeforeClass
	public static void setup() throws Exception {
		dir = Files.createTempDirectory("ta-clean-paint").toFile();
		File tf = new File(dir, "main.tf");
		Files.write(tf.toPath(), VALID.getBytes(StandardCharsets.UTF_8));
		cacheFile = File.createTempFile("ta-clean-paint-cache", ".dat");
		cache = StorageCache.instance(cacheFile);
		module = StructureDataModuleManager.instance.indexModuleFolder(dir, cache, true);
	}

	@AfterClass
	public static void cleanup() {
		if (null != cacheFile) {
			cacheFile.delete();
		}
		if (null != dir) {
			File[] children = dir.listFiles();
			if (null != children) {
				for (File child : children) {
					child.delete();
				}
			}
			dir.delete();
		}
	}

	// r[verify parse.clean-paint]
	@Test
	public void validFileHasNoMarkerAndNoRedToken() {
		byte[] data = VALID.getBytes(StandardCharsets.UTF_8);
		DocumentTokenMap tokenMap = new DocumentTokenMap(module, false, new ProviderConstraintImpl(cache));
		boolean parsedToEnd = new ParseBuffer().tokenizeDocument(data, tokenMap);
		assertTrue(parsedToEnd);
		List<MarkerSpec> specs = MarkerSpecs.specsFor(data, tokenMap, parsedToEnd);
		assertEquals(0, specs.size());
		int red = 0;
		for (TokenSelector tb : tokenMap.tc.tokenBlocks()) {
			int id = tb.getTokenId();
			if ((id >>> 24) == 0 && (id & 0xFFFF) == TypeColors.UNDEFINED.ordinal()) {
				red++;
			}
		}
		assertEquals(0, red);
	}
}
