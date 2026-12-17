package net.terraarch.tests;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.Platform;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IEditorReference;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.junit.Test;
import org.osgi.framework.Bundle;

/**
 * Spec rule quickfix.versions. A lock file in the module folder names the
 * provider version. The quick fix writes that version into required_providers.
 *
 * The editor plug-in does not export its packages. This test loads the fixer
 * from that bundle and calls the same methods DeepReview uses.
 */
public class QuickFixLockFileTest {

	private static final String MAIN = "terraform {\n"
			+ "  required_providers {\n"
			+ "    aws = {\n"
			+ "      source = \"hashicorp/aws\"\n"
			+ "    }\n"
			+ "  }\n"
			+ "}\n";

	private static final String LOCK = "provider \"registry.terraform.io/hashicorp/aws\" {\n"
			+ "  version     = \"5.31.0\"\n"
			+ "  constraints = \"~> 5.0\"\n"
			+ "  hashes = [\n"
			+ "    \"h1:abc\",\n"
			+ "  ]\n"
			+ "}\n";

	// r[verify quickfix.versions]
	@Test
	public void lockFileSetsTheProviderVersion() throws Exception {
		IWorkspace workspace = ResourcesPlugin.getWorkspace();
		IProject project = workspace.getRoot().getProject("qf-lock-aws");
		if (project.exists()) {
			project.delete(true, true, null);
		}
		project.create(null);
		project.open(null);
		try {
			IFile main = project.getFile("main.tf");
			write(main, MAIN);
			write(project.getFile(".terraform.lock.hcl"), LOCK);

			Bundle bundle = Platform.getBundle("net.TerraArch.editor");
			assertNotNull("editor bundle", bundle);
			Class<?> moduleClass = bundle.loadClass("com.javanut.terraform.structure.StructureDataModule");
			Constructor<?> moduleCtor = moduleClass.getConstructor(int.class, File.class);
			File folder = project.getLocation().toFile();
			Object module = moduleCtor.newInstance(Integer.valueOf(0), folder);

			Class<?> fixerClass = bundle.loadClass("net.terraarch.quickfix.QuickFixerProviderVersion");
			Constructor<?> fixerCtor = fixerClass.getConstructor(moduleClass, String.class);
			Object fixer = fixerCtor.newInstance(module, "aws");

			String message = (String) fixerClass.getMethod("markerMessage").invoke(fixer);
			assertTrue(message, message.contains("~> 5.31.0"));
			assertTrue(message, message.contains("'aws'"));

			IMarker marker = main.createMarker("net.terraarch.problemmarker");
			assertTrue(marker.exists());
			marker.setAttribute(IMarker.MESSAGE, message);
			marker.setAttribute(IMarker.SEVERITY, IMarker.SEVERITY_WARNING);
			marker.setAttribute("QuickFixGenerator", fixer);

			Object resolutions = fixerClass.getMethod("getResolutions", IMarker.class).invoke(fixer, marker);
			assertNotNull(resolutions);
			Object chosen = firstLabeled(resolutions, "5.31.0");
			assertNotNull("resolution for 5.31.0", chosen);

			Class<?> routerClass = bundle.loadClass("net.terraarch.quickfix.QuickFixer");
			Object router = routerClass.getDeclaredConstructor().newInstance();
			Object routed = routerClass.getMethod("getResolutions", IMarker.class).invoke(router, marker);
			assertNotNull(routed);
			assertNotNull("router resolution for 5.31.0", firstLabeled(routed, "5.31.0"));

			chosen.getClass().getMethod("run", IMarker.class).invoke(chosen, marker);

			IWorkbenchWindow window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
			assertNotNull("workbench window", window);
			String text = editorText(window.getActivePage(), main);
			assertNotNull("editor document for main.tf", text);
			assertTrue(text, text.contains("version = \"~> 5.31.0\""));
		} finally {
			if (project.exists()) {
				project.delete(true, true, null);
			}
		}
	}

	private static Object firstLabeled(Object resolutions, String token) throws Exception {
		int n = java.lang.reflect.Array.getLength(resolutions);
		for (int i = 0; i < n; i++) {
			Object resolution = java.lang.reflect.Array.get(resolutions, i);
			String label = (String) resolution.getClass().getMethod("getLabel").invoke(resolution);
			if (label.contains(token)) {
				return resolution;
			}
		}
		return null;
	}

	private static void write(IFile file, String text) throws CoreException {
		ByteArrayInputStream in = new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
		if (file.exists()) {
			file.setContents(in, true, false, null);
		} else {
			file.create(in, true, null);
		}
	}

	private static String editorText(IWorkbenchPage page, IFile file) throws Exception {
		if (page == null) {
			return null;
		}
		IEditorReference[] refs = page.getEditorReferences();
		for (IEditorReference ref : refs) {
			IEditorPart part = ref.getEditor(true);
			if (part == null || part.getEditorInput() == null) {
				continue;
			}
			Object input = part.getEditorInput();
			Object inputFile;
			try {
				inputFile = input.getClass().getMethod("getFile").invoke(input);
			} catch (NoSuchMethodException e) {
				continue;
			}
			if (!file.equals(inputFile)) {
				continue;
			}
			Object provider = part.getClass().getMethod("getDocumentProvider").invoke(part);
			Object doc = provider.getClass().getMethod("getDocument", Object.class).invoke(provider, input);
			return (String) doc.getClass().getMethod("get").invoke(doc);
		}
		return null;
	}
}
