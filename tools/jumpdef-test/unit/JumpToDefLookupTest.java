package net.terraarch.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import com.javanut.terraform.structure.StorageCache;
import com.javanut.terraform.structure.StructureDataModule;
import com.javanut.terraform.structure.StructureDataModuleManager;

import net.terraarch.menu.JumpToDefLookup.Hit;

/**
 * Spec rule menu.jump-to-def: the command opens the file that declares the name
 * at the cursor. It selects the declaration.
 *
 * {@link JumpToDefLookup#lookup} is what {@code JumpToDef.execute} computes
 * before {@code selectPositionInEditor}. These tests check that hit. They do
 * not open an editor and they do not select text.
 *
 * The hit's start and length are the whole declaration block
 * ({@code blockPositionStart} through {@code blockPositionEnd}), which is what
 * the command passes to the editor. For {@code variable "x"} that block is
 * bytes 0 through 16 of {@code a.tf}. The name {@code x} is the single byte at
 * offset 10 inside that block.
 */
public class JumpToDefLookupTest {

	static final String A_TF =
			"variable \"x\" {\n"
			+ "}\n";

	static final String B_TF =
			"output \"o\" {\n"
			+ "  value = var.x\n"
			+ "}\n"
			+ "output \"d\" {\n"
			+ "  value = data.x\n"
			+ "}\n"
			+ "output \"e\" {\n"
			+ "  value = mydata.x\n"
			+ "}\n"
			+ "output \"n\" {\n"
			+ "  value = var.missing\n"
			+ "}\n";

	/** Name {@code x} inside {@code variable "x"}. */
	static final int NAME_X_AT = 10;
	static final int DECL_START = 0;
	static final int DECL_LENGTH = 16;

	static File dir;
	static File cacheFile;
	static StructureDataModule module;
	static byte[] aBytes;
	static byte[] bBytes;

	@BeforeClass
	public static void setup() throws Exception {
		dir = Files.createTempDirectory("ta-jumpdef").toFile();
		aBytes = A_TF.getBytes(StandardCharsets.UTF_8);
		bBytes = B_TF.getBytes(StandardCharsets.UTF_8);
		Files.write(new File(dir, "a.tf").toPath(), aBytes);
		Files.write(new File(dir, "b.tf").toPath(), bBytes);
		cacheFile = File.createTempFile("ta-jumpdef-cache", ".dat");
		StorageCache cache = StorageCache.instance(cacheFile);
		module = StructureDataModuleManager.instance.indexModuleFolder(dir, cache, true);
		assertNotNull(module);
		assertEquals('x', aBytes[NAME_X_AT]);
		assertEquals(DECL_LENGTH, DECL_START + "variable \"x\" {\n}".length());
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

	static int indexOf(byte[] data, String needle) {
		byte[] want = needle.getBytes(StandardCharsets.UTF_8);
		for (int i = 0; i <= data.length - want.length; i++) {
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

	static void assertVariableDeclaration(Hit hit) {
		assertNotNull(hit);
		assertEquals("a.tf", hit.filePath);
		assertEquals(DECL_START, hit.start);
		assertEquals(DECL_LENGTH, hit.length);
		assertEquals("variable \"x\" {\n}", new String(aBytes, hit.start, hit.length, StandardCharsets.UTF_8));
		assertTrue(hit.start <= NAME_X_AT && NAME_X_AT < hit.start + hit.length);
		assertEquals(new File(dir, "a.tf").getAbsolutePath(),
				new File(module.moduleFolder, hit.filePath).getAbsolutePath());
		assertNotNull(hit.sdr);
		assertEquals(new File(dir, "a.tf").getAbsolutePath(), hit.sdr.getFile().getAbsolutePath());
	}

	// r[verify menu.jump-to-def]
	@Test
	public void cursorOnTheReferenceSelectsTheDeclaration() {
		int name = indexOf(bBytes, "var.x") + "var.".length();
		assertEquals('x', bBytes[name]);
		assertVariableDeclaration(JumpToDefLookup.lookup(module, bBytes, name));
	}

	// r[verify menu.jump-to-def]
	@Test
	public void cursorOnVarOfVarXStillSelectsThatDeclaration() {
		int varAt = indexOf(bBytes, "var.x");
		assertEquals('v', bBytes[varAt]);
		assertTrue(JumpToDefLookup.isFirstPart(bBytes, varAt));
		assertEquals(varAt + "var.".length(), JumpToDefLookup.moveToSecondPart(bBytes, varAt));
		assertVariableDeclaration(JumpToDefLookup.lookup(module, bBytes, varAt));
	}

	// r[verify menu.jump-to-def]
	@Test
	public void cursorInsideDataX() {
		int dataAt = indexOf(bBytes, "data.x");
		int inside = dataAt + 2; // the 't' in "data"
		int name = dataAt + "data.".length();
		assertEquals('t', bBytes[inside]);
		assertEquals('x', bBytes[name]);
		assertTrue(JumpToDefLookup.isFirstPart(bBytes, inside));
		assertEquals(name, JumpToDefLookup.moveToSecondPart(bBytes, inside));
		assertTrue(JumpToDefLookup.isFirstPart(bBytes, name));
		assertEquals(name, JumpToDefLookup.moveToSecondPart(bBytes, name));
		assertNull(JumpToDefLookup.lookup(module, bBytes, inside));
		assertNull(JumpToDefLookup.lookup(module, bBytes, name));
	}

	// r[verify menu.jump-to-def]
	@Test
	public void identifierEndingInDataIsNotTheDataPrefix() {
		int mydata = indexOf(bBytes, "mydata.x");
		int dot = mydata + "mydata".length();
		int name = dot + 1;
		assertEquals('.', bBytes[dot]);
		assertEquals('x', bBytes[name]);
		assertFalse(JumpToDefLookup.isFirstPart(bBytes, name));
		assertFalse(JumpToDefLookup.isFirstPart(bBytes, dot));
		assertEquals(name, JumpToDefLookup.moveToSecondPart(bBytes, name));
		assertNull(JumpToDefLookup.lookup(module, bBytes, name));
		assertNull(JumpToDefLookup.lookup(module, bBytes, dot));
	}

	// r[verify menu.jump-to-def]
	@Test
	public void nameWithNoDeclarationGivesNull() {
		int name = indexOf(bBytes, "var.missing") + "var.".length();
		assertEquals('m', bBytes[name]);
		assertNull(JumpToDefLookup.lookup(module, bBytes, name));
	}

	// r[verify editor.json]
	@Test
	public void jumpFromTfToJsonVariableDefinition() throws Exception {
		java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("ta-jump-json-");
		java.io.File jsonFile = dir.resolve("vars.tf.json").toFile();
		java.io.File tfFile = dir.resolve("main.tf").toFile();
		byte[] jsonBytes = "{\"variable\":{\"jvar\":{\"default\":\"ok\"}}}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
		byte[] tfBytes = "locals { a = var.jvar }\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
		java.nio.file.Files.write(jsonFile.toPath(), jsonBytes);
		java.nio.file.Files.write(tfFile.toPath(), tfBytes);
		com.javanut.terraform.structure.StructureDataModule m = new com.javanut.terraform.structure.StructureDataModule(0, dir.toFile());
		m.indexInMemoryData(jsonBytes, jsonFile, null);
		m.indexInMemoryData(tfBytes, tfFile, null);
		int nameAt = new String(tfBytes, java.nio.charset.StandardCharsets.UTF_8).indexOf("var.jvar") + 4;
		JumpToDefLookup.Hit hit = JumpToDefLookup.lookup(m, tfBytes, nameAt);
		org.junit.Assert.assertNotNull(hit);
		assertEquals("vars.tf.json", hit.filePath);
	}

	// r[verify editor.json]
	@Test
	public void jumpFromInsideJsonToTfAndJsonDefinitions() throws Exception {
		java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("ta-jump-from-json-");
		java.io.File tfFile = dir.resolve("vars.tf").toFile();
		java.io.File jsonFile = dir.resolve("main.tf.json").toFile();
		byte[] tfBytes = "variable \"tf_v\" {}\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
		String jsonStr = "{\"locals\":{\"jl\":1},\"output\":{\"a\":{\"value\":\"${var.tf_v}\"},\"b\":{\"value\":\"${local.jl}\"}}}";
		byte[] jsonBytes = jsonStr.getBytes(java.nio.charset.StandardCharsets.UTF_8);
		java.nio.file.Files.write(tfFile.toPath(), tfBytes);
		java.nio.file.Files.write(jsonFile.toPath(), jsonBytes);
		com.javanut.terraform.structure.StructureDataModule m = new com.javanut.terraform.structure.StructureDataModule(0, dir.toFile());
		m.indexInMemoryData(tfBytes, tfFile, null);
		m.indexInMemoryData(jsonBytes, jsonFile, null);
		int tfVarPos = jsonStr.indexOf("var.tf_v") + 4;
		JumpToDefLookup.Hit h1 = JumpToDefLookup.lookupForFile(m, jsonFile, jsonBytes, tfVarPos);
		org.junit.Assert.assertNotNull(h1);
		assertEquals("vars.tf", h1.filePath);
		int jLocalPos = jsonStr.indexOf("local.jl") + 6;
		JumpToDefLookup.Hit h2 = JumpToDefLookup.lookupForFile(m, jsonFile, jsonBytes, jLocalPos);
		org.junit.Assert.assertNotNull(h2);
		assertEquals("main.tf.json", h2.filePath);
	}
}
