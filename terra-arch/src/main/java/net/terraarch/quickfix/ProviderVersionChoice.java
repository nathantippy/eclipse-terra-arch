/*
 * Picks one provider version and builds the marker sentence for that value.
 * The version list is the same list StorageCache.visitVersions walks.
 * This class has no Eclipse types.
 */
package net.terraarch.quickfix;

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
