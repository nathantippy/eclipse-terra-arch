package net.terraarch.outline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import com.javanut.terraform.parse.BlockType;
import com.javanut.terraform.structure.StorageCache;
import com.javanut.terraform.structure.StructureDataModule;
import com.javanut.terraform.structure.StructureDataModuleManager;

import net.terraarch.outline.OutlineRows.Row;
import net.terraarch.outline.OutlineRows.Span;

/**
 * Spec rule outline.view: the outline shows the blocks of the module as a tree.
 * A selection in the tree selects a span in the editor.
 *
 * {@link OutlineRows} is what the outline computes before it draws the tree
 * and before it calls the editor. These tests check those rows and that span.
 * They do not draw the SWT tree. They do not move the caret in an editor.
 */
public class OutlineRowsTest {

	static final String A_TF =
			"variable \"x\" {\n"
			+ "}\n";

	static final String B_TF =
			"resource \"aws_s3_bucket\" \"b\" {\n"
			+ "  bucket = var.x\n"
			+ "}\n"
			+ "locals {\n"
			+ "  a = var.x\n"
			+ "  p = local.q\n"
			+ "  q = local.p\n"
			+ "}\n";

	static File dir;
	static File cacheFile;
	static StructureDataModule module;
	static byte[] aBytes;
	static byte[] bBytes;

	@BeforeClass
	public static void setup() throws Exception {
		dir = Files.createTempDirectory("ta-outline-view").toFile();
		aBytes = A_TF.getBytes(StandardCharsets.UTF_8);
		bBytes = B_TF.getBytes(StandardCharsets.UTF_8);
		Files.write(new File(dir, "a.tf").toPath(), aBytes);
		Files.write(new File(dir, "b.tf").toPath(), bBytes);
		cacheFile = File.createTempFile("ta-outline-view-cache", ".dat");
		StorageCache cache = StorageCache.instance(cacheFile);
		module = StructureDataModuleManager.instance.indexModuleFolder(dir, cache, true);
		assertNotNull(module);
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

	static String text(byte[] data) {
		return new String(data, StandardCharsets.UTF_8);
	}

	static int indexOf(byte[] data, String needle) {
		return indexOf(data, needle, 0);
	}

	static int indexOf(byte[] data, String needle, int from) {
		byte[] want = needle.getBytes(StandardCharsets.UTF_8);
		for (int i = from; i <= data.length - want.length; i++) {
			boolean match = true;
			for (int j = 0; j < want.length; j++) {
				if (data[i + j] != want[j]) {
					match = false;
					break;
				}
			}
			if (match) {
				return i;
			}
		}
		return -1;
	}

	static void assertIdentity(Row row, BlockType type, String category, String name, boolean definition) {
		assertEquals(type, row.type);
		if (null == category) {
			assertTrue(row.category == null || row.category.length == 0);
		} else {
			assertTrue(Arrays.equals(category.getBytes(StandardCharsets.UTF_8), row.category));
		}
		assertTrue(Arrays.equals(name.getBytes(StandardCharsets.UTF_8), row.name));
		assertEquals(definition, row.definition);
		assertFalse(row.isLooped);
	}

	static void assertSpanBytes(byte[] file, Span span, String selected) {
		assertTrue(span.enabled);
		assertEquals(selected.length(), span.length);
		assertTrue(span.start >= 0);
		assertTrue(span.start + span.length <= file.length);
		assertEquals(selected, new String(file, span.start, span.length, StandardCharsets.UTF_8));
		assertEquals(indexOf(file, selected), span.start);
	}

	// r[verify outline.view]
	@Test
	public void topLevelRowsAreTheBlocksInOutlineOrder() {
		List<Row> rows = OutlineRows.topLevel(module);
		assertEquals(5, rows.size());

		assertIdentity(rows.get(0), BlockType.RESOURCE, "aws_s3_bucket", "b", true);
		assertEquals("b.tf", rows.get(0).node.sdr().getFile().getName());

		assertIdentity(rows.get(1), BlockType.LOCALS, null, "a", true);
		assertIdentity(rows.get(2), BlockType.LOCALS, null, "p", true);
		assertIdentity(rows.get(3), BlockType.LOCALS, null, "q", true);
		assertEquals("b.tf", rows.get(1).node.sdr().getFile().getName());

		assertIdentity(rows.get(4), BlockType.VARIABLE, null, "x", true);
		assertEquals("a.tf", rows.get(4).node.sdr().getFile().getName());

		Span name = OutlineRows.selectionSpan(rows.get(4));
		assertSpanBytes(aBytes, name, "x");
		assertEquals(10, name.start);
		assertFalse(OutlineRows.hasChildren(module, rows.get(4)));
		assertEquals(0, OutlineRows.children(module, rows.get(4)).size());
	}

	// r[verify outline.view]
	@Test
	public void resourceRowShowsTheVariableUseAndItsEditorSpan() {
		List<Row> rows = OutlineRows.topLevel(module);
		Row resource = rows.get(0);
		assertTrue(OutlineRows.hasChildren(module, resource));

		List<Row> children = OutlineRows.children(module, resource);
		assertEquals(1, children.size());
		Row use = children.get(0);
		assertIdentity(use, BlockType.VARIABLE, null, "x", false);
		assertEquals(resource, use.parent);
		assertEquals("b.tf", use.node.sdr().getFile().getName());
		assertFalse(OutlineRows.hasChildren(module, use));

		Span span = OutlineRows.selectionSpan(use);
		assertSpanBytes(bBytes, span, "var.x");
		assertEquals(indexOf(bBytes, "var.x"), span.start);
		assertEquals(5, span.length);
		assertEquals('v', bBytes[span.start]);
		assertEquals('x', bBytes[span.start + span.length - 1]);
	}

	// r[verify outline.view]
	@Test
	public void aLoopStopsTheTreeAndSelectsTheLoopedUse() {
		List<Row> rows = OutlineRows.topLevel(module);
		Row localP = rows.get(2);
		assertIdentity(localP, BlockType.LOCALS, null, "p", true);
		assertTrue(OutlineRows.hasChildren(module, localP));

		List<Row> children = OutlineRows.children(module, localP);
		assertEquals(1, children.size());
		Row useQ = children.get(0);
		assertEquals(BlockType.LOCALS, useQ.type);
		assertTrue(Arrays.equals("q".getBytes(StandardCharsets.UTF_8), useQ.name));
		assertFalse(useQ.definition);
		assertFalse(useQ.isLooped);
		assertTrue(OutlineRows.hasChildren(module, useQ));

		Span useQSpan = OutlineRows.selectionSpan(useQ);
		assertSpanBytes(bBytes, useQSpan, "local.q");

		List<Row> grand = OutlineRows.children(module, useQ);
		assertEquals(1, grand.size());
		Row loop = grand.get(0);
		assertEquals(BlockType.LOCALS, loop.type);
		assertTrue(Arrays.equals("p".getBytes(StandardCharsets.UTF_8), loop.name));
		assertFalse(loop.definition);
		assertTrue(loop.isLooped);
		assertFalse(OutlineRows.hasChildren(module, loop));
		assertEquals(0, OutlineRows.children(module, loop).size());

		Span loopSpan = OutlineRows.selectionSpan(loop);
		assertEquals("local.p", new String(bBytes, loopSpan.start, loopSpan.length, StandardCharsets.UTF_8));
		assertEquals(indexOf(bBytes, "local.p"), loopSpan.start);
		assertEquals("local.p".length(), loopSpan.length);
		assertTrue(loopSpan.enabled);
	}

	// r[verify outline.view]
	@Test
	public void aNegativeOffsetDisablesTheEditorSpan() {
		byte[] name = "x".getBytes(StandardCharsets.UTF_8);
		Span span = OutlineRows.selectionSpan(true, BlockType.VARIABLE, null, name, -1);
		assertEquals(1, span.length);
		assertEquals(-2, span.start);
		assertFalse(span.enabled);
	}

	// r[verify editor.json]
	@Test
	public void jsonFileDefinitionsAppearInOutlineRows() throws Exception {
		java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("ta-outline-json-");
		java.io.File jsonFile = dir.resolve("main.tf.json").toFile();
		byte[] jsonBytes = "{\"variable\":{\"ov\":{}},\"locals\":{\"ol\":1}}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
		java.nio.file.Files.write(jsonFile.toPath(), jsonBytes);
		com.javanut.terraform.structure.StructureDataModule m = new com.javanut.terraform.structure.StructureDataModule(0, dir.toFile());
		m.indexInMemoryData(jsonBytes, jsonFile, null);
		List<Row> roots = OutlineRows.topLevel(m);
		assertTrue(roots.stream().anyMatch(r -> r.type == BlockType.VARIABLE && "ov".equals(new String(r.name, StandardCharsets.UTF_8))));
		assertTrue(roots.stream().anyMatch(r -> r.type == BlockType.LOCALS && "ol".equals(new String(r.name, StandardCharsets.UTF_8))));
	}
}
