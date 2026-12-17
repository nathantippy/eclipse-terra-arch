/*
 * Picks one provider version and builds the marker sentence for that value.
 * The version list is the same list StorageCache.visitVersions walks.
 * This class has no Eclipse types.
 */
package net.terraarch.quickfix;

import java.util.ArrayList;
import java.util.List;

public final class ProviderVersionChoice {

	private ProviderVersionChoice() {
	}

	/**
	 * The quick fix used to reverse the visit list so the last value is first.
	 * The marker names that same value. Blank values are skipped.
	 */
	// r[impl quickfix.versions]
	public static String pick(List<String> visitOrder) {
		if (visitOrder == null) {
			return null;
		}
		int i = visitOrder.size();
		while (--i >= 0) {
			String value = visitOrder.get(i);
			if (value == null) {
				continue;
			}
			String trimmed = value.trim();
			if (trimmed.length() > 0) {
				return trimmed;
			}
		}
		return null;
	}

	/** The constraint text the provider edit writes. */
	public static String constraint(String version) {
		return "~> " + version;
	}

	/**
	 * The version the marker names.
	 * The module lock wins. If that file has no version, the newest found version wins.
	 */
	// r[impl quickfix.versions]
	public static String namedLockVersion(String moduleVersion, List<String> found) {
		if (moduleVersion != null) {
			String trimmed = moduleVersion.trim();
			if (trimmed.length() > 0) {
				return trimmed;
			}
		}
		return newest(found);
	}

	/** The newest version in the list. Blank values are skipped. */
	public static String newest(List<String> versions) {
		if (versions == null) {
			return null;
		}
		String best = null;
		for (String value : versions) {
			if (value == null) {
				continue;
			}
			String trimmed = value.trim();
			if (trimmed.length() == 0) {
				continue;
			}
			if (best == null || compareVersions(trimmed, best) > 0) {
				best = trimmed;
			}
		}
		return best;
	}

	/**
	 * Each found version, once.
	 * The named version is first.
	 */
	// r[impl quickfix.versions]
	public static List<String> resolutionVersions(String named, List<String> found) {
		List<String> out = new ArrayList<String>();
		if (named != null) {
			String trimmed = named.trim();
			if (trimmed.length() > 0) {
				out.add(trimmed);
			}
		}
		if (found != null) {
			for (String value : found) {
				if (value == null) {
					continue;
				}
				String trimmed = value.trim();
				if (trimmed.length() == 0 || out.contains(trimmed)) {
					continue;
				}
				out.add(trimmed);
			}
		}
		return out;
	}

	static int compareVersions(String left, String right) {
		String[] a = left.split("\\.", -1);
		String[] b = right.split("\\.", -1);
		int n = a.length > b.length ? a.length : b.length;
		for (int i = 0; i < n; i++) {
			String ap = i < a.length ? a[i] : "0";
			String bp = i < b.length ? b[i] : "0";
			int an = leadingInt(ap);
			int bn = leadingInt(bp);
			if (an != bn) {
				return an - bn;
			}
			int text = ap.compareTo(bp);
			if (text != 0) {
				return text;
			}
		}
		return 0;
	}

	private static int leadingInt(String part) {
		int n = 0;
		int i = 0;
		while (i < part.length()) {
			char c = part.charAt(i);
			if (c < '0' || c > '9') {
				break;
			}
			n = n * 10 + (c - '0');
			i++;
			if (n > 100000000) {
				break;
			}
		}
		return n;
	}

	// r[impl quickfix.versions]
	public static String markerText(String provider, String version) {
		return "Provider version constraint missing for '" + provider
				+ "': add version \"" + constraint(version) + "\" to required_providers";
	}

	/**
	 * The five Terraform constraints the quick fix offers.
	 * The first value is the one the marker names.
	 */
	// r[impl quickfix.versions]
	public static String[] terraformVersions() {
		return new String[] {
				"~> 1.0.0",
				"~> 0.15.0",
				"~> 0.14.0",
				"~> 0.13.0",
				"~> 0.12.0"
		};
	}

	// r[impl quickfix.versions]
	public static String terraformMarker(String namedVersion) {
		return "Version constraint missing: add required_version \"" + namedVersion
				+ "\" to the terraform block (OpenTofu or Terraform)";
	}
}
