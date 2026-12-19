package net.terraarch.tests;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;

import org.eclipse.core.runtime.Platform;
import org.junit.Test;
import org.osgi.framework.Bundle;

/**
 * B5 browser links inside Eclipse. BrowserUtils refuses file and javascript
 * URLs. launchURL returns without throwing and without opening a browser.
 *
 * The editor plug-in does not export its packages. This test loads
 * BrowserUtils from that bundle.
 */
public class SecurityBoundaryWorkbenchTest {

	@Test
	public void browserUtilsRefusesFileAndJavascriptWithoutThrowing() throws Exception {
		Bundle editor = Platform.getBundle("net.TerraArch.editor");
		assertNotNull("net.TerraArch.editor", editor);
		Class<?> type = editor.loadClass("net.terraarch.util.BrowserUtils");
		Method allowed = type.getMethod("isAllowedUrl", String.class);
		Method launch = type.getMethod("launchURL", String.class);
		assertTrue(Boolean.TRUE.equals(allowed.invoke(null, "https://terraarch.net/update")));
		assertFalse(Boolean.TRUE.equals(allowed.invoke(null, "file:///tmp/terraarch-should-not-open")));
		assertFalse(Boolean.TRUE.equals(allowed.invoke(null, "javascript:alert(1)")));
		launch.invoke(null, "file:///tmp/terraarch-should-not-open");
		launch.invoke(null, "javascript:alert(1)");
		launch.invoke(null, new Object[] { null });
	}
}
