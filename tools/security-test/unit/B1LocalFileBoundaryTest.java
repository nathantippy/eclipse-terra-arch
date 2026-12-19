package net.terraarch.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;

import net.terraarch.quickfix.VersionQuickFixEdit;
import net.terraarch.quickfix.VersionQuickFixEdit.Edit;

/**
 * B1 local file boundary. A version quick fix edits one target .tf text.
 * A sibling .tf file in the same folder stays as it was.
 *
 * Spec rule quickfix.versions: VersionQuickFixEdit.editFor is the text
 * change that IDocument.replace applies. This test writes that change
 * only to the target file.
 */
public class B1LocalFileBoundaryTest {

	// r[verify quickfix.versions]
	@Test
	public void quickFixChangesOnlyTheTargetTfFile() throws Exception {
		File dir = Files.createTempDirectory("b1-local-").toFile();
		File target = new File(dir, "main.tf");
		File sibling = new File(dir, "sibling.tf");
		String targetText = "resource \"x\" \"y\" {\n}\n";
		String siblingText = "locals {\n  keep = true\n}\n";
		try {
			Files.write(target.toPath(), targetText.getBytes(StandardCharsets.UTF_8));
			Files.write(sibling.toPath(), siblingText.getBytes(StandardCharsets.UTF_8));
			long siblingTime = sibling.lastModified();
			String body = new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8);
			Edit edit = VersionQuickFixEdit.editFor(body, null, "~> 1.0.0", false);
			assertNotNull(edit);
			String next = body.substring(0, edit.offset) + edit.newText
					+ body.substring(edit.offset + edit.length);
			Files.write(target.toPath(), next.getBytes(StandardCharsets.UTF_8));
			String afterTarget = new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8);
			String afterSibling = new String(Files.readAllBytes(sibling.toPath()), StandardCharsets.UTF_8);
			assertTrue(afterTarget.contains("required_version"));
			assertEquals(siblingText, afterSibling);
			assertEquals(siblingTime, sibling.lastModified());
			assertEquals(2, dir.list().length);
		} finally {
			target.delete();
			sibling.delete();
			dir.delete();
		}
	}
}
