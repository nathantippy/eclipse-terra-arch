/*
 * Opens a web address in the desktop browser.
 * The preference page uses it for the issue link and the sponsor link.
 */
package net.terraarch.util;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.Platform;

public class BrowserUtils {

	private static final ILog logger = Platform.getLog(BrowserUtils.class);

	public static boolean isAllowedUrl(String url) {
		return BrowserUrlGuard.isAllowedUrl(url);
	}

	public static void launchURL(String url) {
		if (!isAllowedUrl(url)) {
			if (logger != null) {
				logger.error("refused a browser URL that is not https");
			}
			return;
		}
	    if(Desktop.isDesktopSupported()){
	        try {
	            Desktop.getDesktop().browse(new URI(url));
	        } catch (IOException | URISyntaxException e) {
	           logger.error("unable to use desktop browser to open "+url+" "+e);
	        }
	    }else{
	        try {
	            // argument array: the URL is one argument and is never split or read by a shell
	            new ProcessBuilder("xdg-open", url).start();
	        } catch (IOException e) {
	        	logger.error("unable to use xdg-open "+url+" "+e);
	        }
	    }
	}
    
    
}
