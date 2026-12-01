package net.terraarch.outline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.BeforeClass;
import org.junit.Test;

import com.javanut.terraform.parse.BlockType;
import com.javanut.terraform.structure.IndexNodeUsage;
import com.javanut.terraform.structure.StorageCache;
import com.javanut.terraform.structure.StructureDataModule;
import com.javanut.terraform.structure.StructureDataModuleManager;

import net.terraarch.outline.OutlinePathMarks.Mark;

/** Plain JUnit 4 test. Run it with tools/outline-test/run-unit-tests.sh. It needs no Eclipse. */
public class OutlinePathMarksTest {

	/*
	 * Chain: var.x is used by local.a, local.a is used by resource r1, r1 is used by output o.
	 * r2 uses var.x directly. r3 uses var.y only. local.p and local.q use each other (a loop).
	 */
	static final String SOURCE =
		  "variable \"x\" {\n  type = string\n}\n"
		+ "variable \"y\" {\n  type = string\n}\n"
		+ "locals {\n  a = var.x\n}\n"
		+ "locals {\n  p = local.q\n  q = local.p\n}\n"
		+ "resource \"aws_s3_bucket\" \"r1\" {\n  bucket = local.a\n}\n"
		+ "resource \"aws_s3_bucket\" \"r2\" {\n  bucket = var.x\n}\n"
		+ "resource \"aws_s3_bucket\" \"r3\" {\n  bucket = var.y\n}\n"
		+ "output \"o\" {\n  value = aws_s3_bucket.r1.id\n}\n";

	static StructureDataModule module;

	@BeforeClass
	public static void setup() throws Exception {
		File dir = Files.createTempDirectory("ta-outline-marks").toFile();
		dir.deleteOnExit();
		File tf = new File(dir, "main.tf");
		Files.write(tf.toPath(), SOURCE.getBytes(StandardCharsets.UTF_8));
		tf.deleteOnExit();
		File cacheFile = File.createTempFile("ta-outline-cache", ".dat");
		cacheFile.deleteOnExit();
		StorageCache cache = StorageCache.instance(cacheFile);
		module = StructureDataModuleManager.instance.indexModuleFolder(dir, cache, true);
		assertNotNull(module);
		module.indexInMemoryData(SOURCE.getBytes(StandardCharsets.UTF_8), tf, cache);
	}

	static OutlinePathMarks.Key key(BlockType t, String cat, String name) {
		return OutlinePathMarks.Key.of(t, null == cat ? null : cat.getBytes(StandardCharsets.UTF_8),
				name.getBytes(StandardCharsets.UTF_8));
	}

	static Mark mark(OutlinePathMarks m, BlockType t, String cat, String name, boolean top) {
		return m.markFor(t, null == cat ? null : cat.getBytes(StandardCharsets.UTF_8),
				name.getBytes(StandardCharsets.UTF_8), top, false);
	}

	@Test
	public void sourceIsIndexed() {
		AtomicReference<IndexNodeUsage> found = new AtomicReference<>();
		StructureDataModule.visitDefUsages(module, BlockType.VARIABLE, null, "x".getBytes(), u -> {
			found.set(u);
			return true;
		});
		assertNotNull("var.x usage must be indexed", found.get());
	}

	@Test
	public void directAndChainContainersAreOnThePath() {
		OutlinePathMarks m = OutlinePathMarks.compute(module, key(BlockType.VARIABLE, null, "x"), Long.MAX_VALUE);
		assertFalse(m.isEmpty());
		assertFalse(m.isTruncated());
		// direct containers of var.x
		assertEquals(Mark.PATH, mark(m, BlockType.LOCALS, null, "a", true));
		assertEquals(Mark.PATH, mark(m, BlockType.RESOURCE, "aws_s3_bucket", "r2", true));
		// through a chain: r1 uses local.a which uses var.x, and o uses r1
		assertEquals(Mark.PATH, mark(m, BlockType.RESOURCE, "aws_s3_bucket", "r1", true));
		assertEquals(Mark.PATH, mark(m, BlockType.OUTPUT, null, "o", true));
		// not related
		assertEquals(Mark.NONE, mark(m, BlockType.RESOURCE, "aws_s3_bucket", "r3", true));
		assertEquals(Mark.NONE, mark(m, BlockType.VARIABLE, null, "y", true));
		assertEquals(Mark.NONE, mark(m, BlockType.LOCALS, null, "p", true));
	}

	@Test
	public void usageRowsOfTheActiveItemAreMatches() {
		OutlinePathMarks m = OutlinePathMarks.compute(module, key(BlockType.VARIABLE, null, "x"), Long.MAX_VALUE);
		// a child row that refers to var.x is the match (underline)
		assertEquals(Mark.MATCH, mark(m, BlockType.VARIABLE, null, "x", false));
		// a child row that refers to local.a is only on the path (bold)
		assertEquals(Mark.PATH, mark(m, BlockType.LOCALS, null, "a", false));
		// the top-level definition row of the active item itself gets no mark
		assertEquals(Mark.NONE, mark(m, BlockType.VARIABLE, null, "x", true));
		// child row for an unrelated item
		assertEquals(Mark.NONE, mark(m, BlockType.VARIABLE, null, "y", false));
	}

	@Test
	public void loopedRowsAreNeverMarked() {
		OutlinePathMarks m = OutlinePathMarks.compute(module, key(BlockType.VARIABLE, null, "x"), Long.MAX_VALUE);
		assertEquals(Mark.NONE, m.markFor(BlockType.LOCALS, null, "a".getBytes(), false, true));
	}

	@Test
	public void severalMatchesGiveSeveralPaths() {
		// var.x is used in two places, so both containers are marked.
		OutlinePathMarks m = OutlinePathMarks.compute(module, key(BlockType.VARIABLE, null, "x"), Long.MAX_VALUE);
		assertTrue(m.pathDefinitionCount() >= 4);
		assertEquals(Mark.PATH, mark(m, BlockType.LOCALS, null, "a", true));
		assertEquals(Mark.PATH, mark(m, BlockType.RESOURCE, "aws_s3_bucket", "r2", true));
	}

	@Test
	// r[verify outline.path-marks]
	public void loopInTheDataDoesNotHangTheSearch() {
		OutlinePathMarks m = OutlinePathMarks.compute(module, key(BlockType.LOCALS, null, "p"), 2_000_000_000L);
		assertFalse(m.isTruncated());
		// local.q uses local.p and local.p uses local.q
		assertEquals(Mark.PATH, mark(m, BlockType.LOCALS, null, "q", true));
	}

	@Test
	public void activeResourceMatchesWhereItIsUsed() {
		OutlinePathMarks m = OutlinePathMarks.compute(module, key(BlockType.RESOURCE, "aws_s3_bucket", "r1"), Long.MAX_VALUE);
		assertEquals(Mark.PATH, mark(m, BlockType.OUTPUT, null, "o", true));
		assertEquals(Mark.MATCH, mark(m, BlockType.RESOURCE, "aws_s3_bucket", "r1", false));
		// r2 has the same type but another name
		assertEquals(Mark.NONE, mark(m, BlockType.RESOURCE, "aws_s3_bucket", "r2", false));
	}

	@Test
	public void everyPathRowIsAContainer() {
		OutlinePathMarks m = OutlinePathMarks.compute(module, key(BlockType.VARIABLE, null, "x"), Long.MAX_VALUE);
		byte[] a = "a".getBytes();
		// local.a is on the path, as a top-level row and as a nested row: purple in both places
		assertTrue(m.containsActive(BlockType.LOCALS, null, a, false));
		// chain-only container
		assertTrue(m.containsActive(BlockType.RESOURCE, "aws_s3_bucket".getBytes(), "r1".getBytes(), false));
		// the match row (var.x) and unrelated rows are not containers
		assertFalse(m.containsActive(BlockType.VARIABLE, null, "x".getBytes(), false));
		assertFalse(m.containsActive(BlockType.RESOURCE, "aws_s3_bucket".getBytes(), "r3".getBytes(), false));
		// looped rows have no children
		assertFalse(m.containsActive(BlockType.LOCALS, null, a, true));
	}

	@Test
	public void emptyMarksNeverMark() {
		assertEquals(Mark.NONE, mark(OutlinePathMarks.EMPTY, BlockType.VARIABLE, null, "x", false));
		assertTrue(OutlinePathMarks.EMPTY.isEmpty());
	}

	@Test
	public void timeBudgetStopsTheSearchWithAPartialAnswer() {
		OutlinePathMarks m = OutlinePathMarks.compute(module, key(BlockType.VARIABLE, null, "x"), 0L);
		// with a zero budget the first step still runs, then the search stops
		assertFalse(m.isEmpty());
		assertTrue(m.isTruncated() || m.pathDefinitionCount() > 0);
	}
}
