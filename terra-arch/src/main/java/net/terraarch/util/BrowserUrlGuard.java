/*
 * Checks a browser URL before the plugin opens it.
 * Only an https URL with a host is allowed.
 */
package net.terraarch.util;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Pure Java guard for a URL that may open in the system browser.
 * This class has no Eclipse types.
 */
public final class BrowserUrlGuard {

	private BrowserUrlGuard() {
	}

	/**
	 * True only when url is a non-blank https URI with a host and no control chars.
	 */
	public static boolean isAllowedUrl(String url) {
		if (url == null) {
			return false;
		}
		if (url.trim().length() == 0) {
			return false;
		}
		for (int i = 0; i < url.length(); i++) {
			char c = url.charAt(i);
			if (c == '\r' || c == '\n' || c == '\0' || c < 32) {
				return false;
			}
		}
		URI uri;
		try {
			uri = new URI(url);
		} catch (URISyntaxException e) {
			return false;
		}
		String scheme = uri.getScheme();
		if (scheme == null || !scheme.equalsIgnoreCase("https")) {
			return false;
		}
		String host = uri.getHost();
		if (host == null || host.length() == 0) {
			return false;
		}
		return true;
	}
}
