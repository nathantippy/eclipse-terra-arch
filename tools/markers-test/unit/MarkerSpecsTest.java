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
import com.javanut.terraform.structure.StorageCache;
import com.javanut.terraform.structure.StructureDataModule;
import com.javanut.terraform.structure.StructureDataModuleManager;

import net.terraarch.index.MarkerSpecs.MarkerSpec;

/**
 * Spec rule editor.markers. Runs the real parser, then {@link MarkerSpecs#specsFor},
 * which is the decision {@code DynamicMarkerSet.recordNewMarks} uses before it creates
 * an Eclipse marker. No Eclipse.
 */
public class MarkerSpecsTest {

	static final String VALID = "variable \"x\" {\n  type = string\n}\n";
	static final String UNCLOSED = "variable \"x\" {\n  type = string\n";
	static final String EXTRA_CLOSE = "variable \"x\" {\n  type = string\n}\n}\n";
	static final String ERROR_ON_LINE_THREE = "# c\n# c\nvariable \"b\" {\n  type = string\n";

	static File dir;
	static File cacheFile;
	static StorageCache cache;
	static StructureDataModule module;

	@BeforeClass
	public static void setup() throws Exception {
		dir = Files.createTempDirectory("ta-markers").toFile();
		File tf = new File(dir, "main.tf");
		Files.write(tf.toPath(), VALID.getBytes(StandardCharsets.UTF_8));
		cacheFile = File.createTempFile("ta-markers-cache", ".dat");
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

	static List<MarkerSpec> markersOf(String source) {
		byte[] data = source.getBytes(StandardCharsets.UTF_8);
		DocumentTokenMap tokenMap = new DocumentTokenMap(module, false, new ProviderConstraintImpl(cache));
		boolean parsedToEnd = new ParseBuffer().tokenizeDocument(data, tokenMap);
		return MarkerSpecs.specsFor(data, tokenMap, parsedToEnd);
	}

	static void assertSpec(MarkerSpec spec, String message, int charStart, int charStop, int lineNumber) {
		assertEquals(message, spec.message);
		assertEquals(charStart, spec.charStart);
		assertEquals(charStop, spec.charStop);
		assertEquals(lineNumber, spec.lineNumber);
	}

	// r[verify editor.markers]
	@Test
	public void validFileGivesNoMarkers() {
		List<MarkerSpec> specs = markersOf(VALID);
		assertTrue(specs.isEmpty());
		assertEquals(0, specs.size());
	}

	// r[verify editor.markers]
	@Test
	public void unclosedBraceMarksTheOpeningLine() {
		List<MarkerSpec> specs = markersOf(UNCLOSED);
		assertEquals(1, specs.size());
		assertSpec(specs.get(0), "Missing closing brace", 13, 14, 1);
	}

	// r[verify editor.markers]
	@Test
	public void extraClosingBraceGetsSyntheticMarker() {
		List<MarkerSpec> specs = markersOf(EXTRA_CLOSE);
		assertEquals(1, specs.size());
		assertSpec(specs.get(0),
				"Syntax error after this point: check for an extra or missing brace, bracket or quote",
				32, 33, 3);
	}

	// r[verify editor.markers]
	@Test
	public void markerOnLineThreeReportsLineThree() {
		List<MarkerSpec> specs = markersOf(ERROR_ON_LINE_THREE);
		assertEquals(1, specs.size());
		assertSpec(specs.get(0), "Missing closing brace", 21, 22, 3);
	}

	// r[verify editor.json]
	@Test
	public void jsonCleanFileHasNoMarkers() {
		List<MarkerSpec> specs = MarkerSpecs.specsForJson("{\"variable\":{\"x\":{\"default\":1}}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		assertTrue(specs.isEmpty());
	}

	// r[verify editor.json]
	@Test
	public void jsonMalformedFileProducesMarker() {
		List<MarkerSpec> specs = MarkerSpecs.specsForJson("{\"variable\":{\"x\":}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		assertTrue(!specs.isEmpty());
		assertTrue(specs.get(0).lineNumber >= 1);
	}
}
