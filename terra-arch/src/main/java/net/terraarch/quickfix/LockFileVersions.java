/*
 * Reads provider versions from the text of a .terraform.lock.hcl file.
 * This class has no Eclipse types. Bad input returns an empty result.
 */
package net.terraarch.quickfix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class LockFileVersions {

	/** One provider block from a lock file. */
	public static final class Locked {
		public final String address;
		public final String version;
		public final String constraints;

		public Locked(String address, String version, String constraints) {
			this.address = address;
			this.version = version;
			this.constraints = constraints == null ? "" : constraints;
		}
	}

	/**
	 * Versions found in the module lock text and the project lock text.
	 * moduleVersion is null when the module text has no row for the provider.
	 * A null text means that lock file was not read.
	 */
	public static final class Selection {
		public final String moduleVersion;
		public final List<String> versions;

		public Selection(String moduleVersion, List<String> versions) {
			this.moduleVersion = moduleVersion;
			this.versions = versions;
		}
	}

	private LockFileVersions() {
	}

	// r[impl quickfix.versions]
	public static List<Locked> parse(String text) {
		List<Locked> out = new ArrayList<Locked>();
		try {
			if (text == null || text.length() == 0) {
				return out;
			}
			String clean = stripComments(text);
			int i = 0;
			while (i < clean.length()) {
				int at = indexOfWord(clean, i, "provider");
				if (at < 0) {
					break;
				}
				int quote = clean.indexOf('"', at + "provider".length());
				if (quote < 0) {
					break;
				}
				String address = readQuoted(clean, quote);
				if (address == null) {
					break;
				}
				int after = quote + 1 + address.length() + 1;
				int brace = clean.indexOf('{', after);
				if (brace < 0) {
					break;
				}
				int end = matchingBrace(clean, brace);
				String body = end < 0 ? clean.substring(brace + 1) : clean.substring(brace + 1, end);
				String version = assignment(body, "version");
				String constraints = assignment(body, "constraints");
				if (version != null && version.trim().length() > 0) {
					out.add(new Locked(address.trim(), version.trim(), constraints == null ? "" : constraints.trim()));
				}
				if (end < 0) {
					break;
				}
				i = end + 1;
			}
		} catch (RuntimeException e) {
			return out;
		}
		return out;
	}

	/** The first locked version for this provider, or null. */
	public static String version(String text, String providerKey) {
		try {
			for (Locked row : parse(text)) {
				if (matches(row.address, providerKey)) {
					return row.version;
				}
			}
		} catch (RuntimeException e) {
			return null;
		}
		return null;
	}

	/**
	 * True when the lock address is the short name, the namespace/name, or the full address.
	 */
	public static boolean matches(String address, String providerKey) {
		if (address == null || providerKey == null) {
			return false;
		}
		String full = address.trim();
		String key = providerKey.trim();
		if (full.length() == 0 || key.length() == 0) {
			return false;
		}
		if (full.equals(key)) {
			return true;
		}
		String[] parts = full.split("/");
		if (parts.length == 0) {
			return false;
		}
		String shortName = parts[parts.length - 1];
		if (shortName.equals(key)) {
			return true;
		}
		if (parts.length >= 2) {
			String namespaceName = parts[parts.length - 2] + "/" + shortName;
			if (namespaceName.equals(key)) {
				return true;
			}
		}
		return false;
	}

	// r[impl quickfix.versions]
	public static Selection select(String moduleText, String projectText, String providerKey) {
		List<String> versions = new ArrayList<String>();
		String moduleVersion = null;
		try {
			if (moduleText != null) {
				moduleVersion = collect(moduleText, providerKey, versions, true);
			}
			if (projectText != null) {
				collect(projectText, providerKey, versions, false);
			}
		} catch (RuntimeException e) {
			return new Selection(null, Collections.<String>emptyList());
		}
		return new Selection(moduleVersion, versions);
	}

	private static String collect(String text, String providerKey, List<String> versions, boolean recordFirst) {
		String first = null;
		for (Locked row : parse(text)) {
			if (!matches(row.address, providerKey)) {
				continue;
			}
			if (row.version == null || row.version.trim().length() == 0) {
				continue;
			}
			String value = row.version.trim();
			if (recordFirst && first == null) {
				first = value;
			}
			if (!versions.contains(value)) {
				versions.add(value);
			}
		}
		return first;
	}

	private static String stripComments(String text) {
		StringBuilder out = new StringBuilder();
		int i = 0;
		boolean inString = false;
		while (i < text.length()) {
			char c = text.charAt(i);
			if (inString) {
				out.append(c);
				if (c == '\\' && i + 1 < text.length()) {
					out.append(text.charAt(i + 1));
					i += 2;
					continue;
				}
				if (c == '"') {
					inString = false;
				}
				i++;
				continue;
			}
			if (c == '"') {
				inString = true;
				out.append(c);
				i++;
				continue;
			}
			if (c == '#') {
				i = skipLine(text, i);
				continue;
			}
			if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '/') {
				i = skipLine(text, i);
				continue;
			}
			if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '*') {
				i += 2;
				while (i + 1 < text.length() && !(text.charAt(i) == '*' && text.charAt(i + 1) == '/')) {
					i++;
				}
				if (i + 1 < text.length()) {
					i += 2;
				} else {
					i = text.length();
				}
				continue;
			}
			out.append(c);
			i++;
		}
		return out.toString();
	}

	private static int skipLine(String text, int i) {
		while (i < text.length() && text.charAt(i) != '\n') {
			i++;
		}
		return i;
	}

	private static int indexOfWord(String text, int from, String word) {
		boolean inString = false;
		for (int i = from; i < text.length(); i++) {
			char c = text.charAt(i);
			if (inString) {
				if (c == '\\' && i + 1 < text.length()) {
					i++;
					continue;
				}
				if (c == '"') {
					inString = false;
				}
				continue;
			}
			if (c == '"') {
				inString = true;
				continue;
			}
			if (startsWithWord(text, i, word)) {
				return i;
			}
		}
		return -1;
	}

	private static boolean startsWithWord(String text, int i, String word) {
		if (!text.startsWith(word, i)) {
			return false;
		}
		if (i > 0 && isId(text.charAt(i - 1))) {
			return false;
		}
		int end = i + word.length();
		if (end < text.length() && isId(text.charAt(end))) {
			return false;
		}
		return true;
	}

	private static boolean isId(char c) {
		return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
	}

	private static String readQuoted(String text, int quote) {
		return assignmentValue(text, quote);
	}

	private static String assignment(String body, String key) {
		boolean inString = false;
		for (int i = 0; i < body.length(); i++) {
			char c = body.charAt(i);
			if (inString) {
				if (c == '\\' && i + 1 < body.length()) {
					i++;
					continue;
				}
				if (c == '"') {
					inString = false;
				}
				continue;
			}
			if (c == '"') {
				inString = true;
				continue;
			}
			if (!startsWithWord(body, i, key)) {
				continue;
			}
			int j = i + key.length();
			while (j < body.length() && isSpace(body.charAt(j))) {
				j++;
			}
			if (j >= body.length() || body.charAt(j) != '=') {
				continue;
			}
			j++;
			while (j < body.length() && isSpace(body.charAt(j))) {
				j++;
			}
			if (j >= body.length() || body.charAt(j) != '"') {
				continue;
			}
			return assignmentValue(body, j);
		}
		return null;
	}

	private static String assignmentValue(String text, int quote) {
		int j = quote + 1;
		StringBuilder val = new StringBuilder();
		while (j < text.length()) {
			char d = text.charAt(j);
			if (d == '\\' && j + 1 < text.length()) {
				val.append(text.charAt(j + 1));
				j += 2;
				continue;
			}
			if (d == '"') {
				return val.toString();
			}
			val.append(d);
			j++;
		}
		return null;
	}

	private static boolean isSpace(char c) {
		return c == ' ' || c == '\t' || c == '\n' || c == '\r';
	}

	private static int matchingBrace(String text, int open) {
		int depth = 0;
		boolean inString = false;
		for (int i = open; i < text.length(); i++) {
			char c = text.charAt(i);
			if (inString) {
				if (c == '\\' && i + 1 < text.length()) {
					i++;
					continue;
				}
				if (c == '"') {
					inString = false;
				}
				continue;
			}
			if (c == '"') {
				inString = true;
				continue;
			}
			if (c == '{') {
				depth++;
			} else if (c == '}') {
				depth--;
				if (depth == 0) {
					return i;
				}
			}
		}
		return -1;
	}
}
