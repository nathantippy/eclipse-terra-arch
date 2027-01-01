package net.terraarch.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.content.IContentType;
import org.eclipse.core.runtime.content.IContentTypeManager;
import org.eclipse.ui.IEditorDescriptor;
import org.eclipse.ui.IEditorRegistry;
import org.eclipse.ui.PlatformUI;
import org.junit.Test;

public class EditorFileTypesTest {

	private static final String CONTENT_TYPE_ID = "terraarch.tf";
	private static final String EDITOR_ID = "net.terraarch.TerraArchEditor";

	private static final String[] RULE_FILE_NAMES = new String[] {
			"main.tf",
			"main.tofu",
			"main.tpl",
			"main.tfvars",
			"module.tftest.hcl",
			"module.tofutest.hcl",
			"main.tfquery.hcl",
			"main.policy.hcl",
			"main.tf.json",
			"main.tofu.json"
	};

	// r[verify editor.file-types]
	@Test
	public void contentTypeListsTheRuleFileSpecs() {
		IContentType type = terraArchType();
		assertEquals(CONTENT_TYPE_ID, type.getId());
		assertEquals(fileSet("tf", "tofu", "tpl", "tfvars"), specs(type, IContentType.FILE_EXTENSION_SPEC));
		assertEquals(fileSet("*.tftest.hcl", "*.tofutest.hcl", "*.tfquery.hcl", "*.policy.hcl", "*.tf.json", "*.tofu.json"), specs(type, IContentType.FILE_PATTERN_SPEC));
	}

	// r[verify editor.file-types]
	@Test
	public void namedFilesUseTheTerraArchEditor() {
		IContentType type = terraArchType();
		IContentTypeManager manager = Platform.getContentTypeManager();
		IEditorRegistry registry = PlatformUI.getWorkbench().getEditorRegistry();
		for (String name : RULE_FILE_NAMES) {
			IContentType found = manager.findContentTypeFor(name);
			assertNotNull(name, found);
			assertEquals(name, CONTENT_TYPE_ID, found.getId());
			IEditorDescriptor byType = registry.getDefaultEditor(name, type);
			assertNotNull(name, byType);
			assertEquals(name, EDITOR_ID, byType.getId());
			IEditorDescriptor byName = registry.getDefaultEditor(name);
			assertNotNull(name, byName);
			assertEquals(name, EDITOR_ID, byName.getId());
			assertTrue(name, editorIds(registry.getEditors(name, type)).contains(EDITOR_ID));
		}
	}

	// r[verify editor.file-types]
	@Test
	public void unrelatedNameIsNotTheTerraArchType() {
		IContentType found = Platform.getContentTypeManager().findContentTypeFor("notes.txt");
		if (found != null) {
			assertFalse(found.getId(), CONTENT_TYPE_ID.equals(found.getId()));
		}
		IEditorDescriptor editor = PlatformUI.getWorkbench().getEditorRegistry().getDefaultEditor("notes.txt");
		if (editor != null) {
			assertFalse(editor.getId(), EDITOR_ID.equals(editor.getId()));
		}
	}

	private static IContentType terraArchType() {
		IContentType type = Platform.getContentTypeManager().getContentType(CONTENT_TYPE_ID);
		assertNotNull(CONTENT_TYPE_ID, type);
		return type;
	}

	private static Set<String> specs(IContentType type, int kind) {
		return new HashSet<String>(Arrays.asList(type.getFileSpecs(kind)));
	}

	private static Set<String> fileSet(String... names) {
		return new HashSet<String>(Arrays.asList(names));
	}

	private static Set<String> editorIds(IEditorDescriptor[] editors) {
		Set<String> ids = new HashSet<String>();
		if (editors == null) {
			return ids;
		}
		for (IEditorDescriptor editor : editors) {
			ids.add(editor.getId());
		}
		return ids;
	}
}
