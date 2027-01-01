/*
 * Finds version strings in .tf.json and .tofu.json files with JsonConfigReader,
 * and computes the exact text change for a version quick fix.
 * Existing JSON strings are replaced in place. Missing entries are inserted
 * with correct commas. A malformed file gets no change.
 */
package net.terraarch.quickfix;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.javanut.pronghorn.util.TrieParser;
import com.javanut.terraform.parse.version.VersionConstraint;
import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;

// r[impl quickfix.versions] r[impl editor.json]
public final class JsonVersionQuickFixEdit {

	private static final int MAX_DEPTH = 34;

	private JsonVersionQuickFixEdit() {
	}

	/** Version facts of one JSON configuration file. */
	public static final class Facts {
		public final boolean clean;
			public final boolean hasRequiredVersion;
		public final String requiredVersionText;
		public final TrieParser definedProviders;

			Facts(boolean clean, boolean hasRequiredVersion, String requiredVersionText, TrieParser definedProviders) {
			this.clean = clean;
			this.hasRequiredVersion = hasRequiredVersion;
		this.requiredVersionText = requiredVersionText;
			this.definedProviders = definedProviders;
		}
	}

	/** One text change, with UTF-16 char offsets for IDocument.replace. */
	public static final class Edit {
		public final int offset;
		public final int length;
		public final String newText;

		public Edit(int offset, int length, String newText) {
			this.offset = offset;
			this.length = length;
			this.newText = newText;
		}
	}

	public static String escapeJsonString(String s) {
		if (s == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder(s.length() + 8);
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			switch (c) {
			case '"':  sb.append("\\\""); break;
			case '\\': sb.append("\\\\"); break;
			case '\b': sb.append("\\b"); break;
			case '\f': sb.append("\\f"); break;
			case '\n': sb.append("\\n"); break;
			case '\r': sb.append("\\r"); break;
			case '\t': sb.append("\\t"); break;
			default:
				if (c < 0x20) {
					sb.append(String.format("\\u%04x", (int) c));
				} else {
					sb.append(c);
				}
			}
		}
		return sb.toString();
	}

	/** Reads required_version and the providers that have a version in required_providers. */
	public static Facts facts(byte[] data) {
		Scan s = new Scan(data, null);
		boolean ok = JsonConfigReader.read(data, s);
		TrieParser trie = new TrieParser();
		for (String p : s.versionedProviders) {
			trie.setUTF8Value(p + "_", 1);
		}
		return new Facts(ok, ok && s.requiredVersionSeen, ok ? s.requiredVersionText : null, trie);
	}

	/**
	 * @param body     the JSON text
	 * @param provider null for the required_version fix, else the provider local name
	 * @param version  the version constraint text, for example "~> 1.0.0" or "5.0.0"
	 * @param useNew   true for the object form of a provider entry
	 */
	public static Edit editFor(String body, String provider, String version, boolean useNew) {
		if (body == null || version == null) {
			return new Edit(0, 0, "");
		}
		byte[] data = body.getBytes(StandardCharsets.UTF_8);
		Scan s = new Scan(data, provider);
		boolean ok = JsonConfigReader.read(data, s);
		if (!ok || !s.rootSeen) {
			return new Edit(0, 0, "");
		}
		String v = escapeJsonString(version);
		if (provider == null) {
			return toChars(body, data, terraformFix(s, v));
		}
		return toChars(body, data, providerFix(s, provider, v, useNew));
	}

	/** Provider versions from the lock file have no operator, so add "~> " unless one is present. */
	static String providerConstraint(String v) {
		if (v.isEmpty()) {
			return v;
		}
		char c = v.charAt(0);
		if (c == 126 || c == 62 || c == 60 || c == 61 || c == 33) {
			return v;
		}
		return "~> " + v;
	}

	private static ByteEdit terraformFix(Scan s, String v) {
		if (s.reqVerInnerStart >= 0) {
			return new ByteEdit(s.reqVerInnerStart, s.reqVerInnerEnd, v);
		}
		if (s.tfArraySeen) {
			return new ByteEdit(0, 0, "");
		}
		if (s.tfOpen >= 0) {
			return insertMember(s, s.tfOpen, s.tfClose, s.tfHasMembers, "\"required_version\": \"" + v + "\"");
		}
		return insertMember(s, s.rootOpen, s.rootClose, s.rootHasMembers,
				"\"terraform\": { \"required_version\": \"" + v + "\" }");
	}

	private static ByteEdit providerFix(Scan s, String provider, String v, boolean useNew) {
		String p = escapeJsonString(provider);
		if (s.provFound) {
			if (s.provIsString) {
				return new ByteEdit(s.provStrInnerStart, s.provStrInnerEnd, providerConstraint(v));
			}
			if (s.provIsObject) {
				if (s.provVerInnerStart >= 0) {
					return new ByteEdit(s.provVerInnerStart, s.provVerInnerEnd, providerConstraint(v));
				}
				String member = useNew
						? "\"version\": \"" + providerConstraint(v) + "\""
						: "\"version\": \"" + providerConstraint(v) + "\"";
				return insertMember(s, s.provObjOpen, s.provObjClose, s.provObjHasMembers, member);
			}
			return new ByteEdit(0, 0, "");
		}
		String src = "hashicorp/" + p;
		String entry = useNew
				? "\"" + p + "\": { \"source\": \"" + src + "\", \"version\": \"" + providerConstraint(v) + "\" }"
				: "\"" + p + "\": \"" + providerConstraint(v) + "\"";
		if (s.rpOpen >= 0) {
			return insertMember(s, s.rpOpen, s.rpClose, s.rpHasMembers, entry);
		}
		String rp = "\"required_providers\": { " + entry + " }";
		if (s.tfOpen >= 0) {
			return insertMember(s, s.tfOpen, s.tfClose, s.tfHasMembers, rp);
		}
		if (s.tfArraySeen) {
			return new ByteEdit(0, 0, "");
		}
		return insertMember(s, s.rootOpen, s.rootClose, s.rootHasMembers, "\"terraform\": { " + rp + " }");
	}

	/** Inserts one member right after the '{' of an object. */
	private static ByteEdit insertMember(Scan s, int open, int close, boolean hasMembers, String member) {
		if (open < 0) {
			return new ByteEdit(0, 0, "");
		}
		int at = open + 1;
		String text = hasMembers ? " " + member + "," : " " + member + " ";
		return new ByteEdit(at, at, text);
	}

	private static Edit toChars(String body, byte[] data, ByteEdit e) {
		if (e.start == e.end && e.text.isEmpty()) {
			return new Edit(0, 0, "");
		}
		int startChar = new String(data, 0, e.start, StandardCharsets.UTF_8).length();
		int lenChars = new String(data, e.start, e.end - e.start, StandardCharsets.UTF_8).length();
		return new Edit(startChar, lenChars, e.text);
	}

	private static final class ByteEdit {
		final int start;
		final int end;
		final String text;

		ByteEdit(int start, int end, String text) {
			this.start = start;
			this.end = end;
			this.text = text;
		}
	}

	/**
	 * For a .tf.json or .tofu.json file, records required_version and the providers that have a version.
	 * The HCL marker pass returns no version facts for JSON files, so this fills them.
	 * Other files are not changed.
	 */
	// r[impl quickfix.versions] r[impl editor.json]
	public static void applyJsonVersionFacts(com.javanut.terraform.structure.StructureDataFile sdr, String fileName, byte[] data) {
		if (sdr == null || data == null || !com.javanut.terraform.structure.ConfigFiles.isJsonConfigName(fileName)) {
			return;
		}
		Facts f = facts(data);
		if (!f.clean) {
			return;
		}
		if (f.hasRequiredVersion) {
			java.util.List<com.javanut.terraform.parse.version.VersionConstraint> list = new java.util.ArrayList<>();
			String text = f.requiredVersionText == null ? "" : f.requiredVersionText;
			com.javanut.pronghorn.util.AppendableBuilder builder = new com.javanut.pronghorn.util.AppendableBuilder();
			builder.append(text);
			com.javanut.terraform.parse.version.VersionConstraints.parse(builder.reader(), (java.util.function.Consumer<com.javanut.terraform.parse.version.VersionConstraint>) list::add);
			if (list.isEmpty()) {
				// The key is present, so the file has a constraint even when its text does not parse.
				list.add(new com.javanut.terraform.parse.version.VersionConstraint(
						com.javanut.terraform.parse.version.VersionOperator.EQUAL.ordinal(), new int[] { 0, 0, 0 }));
			}
			sdr.setTerraformConstraints(list);
		}
		sdr.setDefinedProviders(f.definedProviders);
	}

	/**
	 * Follows the token stream. Container depth, the key stack, and the key buffers are fixed.
	 */
	static final class Scan implements JsonConfigSink {
		final byte[] data;
		final String provider;

		final byte[] kind = new byte[MAX_DEPTH]; // 1 object, 2 array
		final boolean[] hasMembers = new boolean[MAX_DEPTH];
		final int[] openPos = new int[MAX_DEPTH];
		final byte[][] keys = new byte[MAX_DEPTH][];
		final int depthAt = 0;
		int depth = 0;

		final byte[] keyBuf = new byte[256];
		int keyLen = 0;
		boolean keyTooLong = false;
		boolean expectKey = false;

		boolean rootSeen = false;
		int rootOpen = -1;
		int rootClose = -1;
		boolean rootHasMembers = false;

		int tfOpen = -1;
		int tfClose = -1;
		boolean tfHasMembers = false;

		int rpOpen = -1;
		int rpClose = -1;
		boolean rpHasMembers = false;

		boolean requiredVersionSeen = false;
		String requiredVersionText = null;
		boolean tfArraySeen = false;
		int reqVerInnerStart = -1;
		int reqVerInnerEnd = -1;

		boolean provFound = false;
		boolean provIsString = false;
		boolean provIsObject = false;
		int provStrInnerStart = -1;
		int provStrInnerEnd = -1;
		int provObjOpen = -1;
		int provObjClose = -1;
		boolean provObjHasMembers = false;
		int provVerInnerStart = -1;
		int provVerInnerEnd = -1;
		int provObjDepth = -1;

		final List<String> versionedProviders = new ArrayList<String>();
		String pendingProvider = null;
		boolean pendingProviderVersioned = false;
		int pendingProviderDepth = -1;
		int pendingProviderOpen = -1;

		Scan(byte[] data, String provider) {
			this.data = data;
			this.provider = provider;
		}

		@Override
		public void onToken(int kindTok, int start, int stop, int lineNumber) {
			if (start < 0 || stop <= start || stop > data.length) {
				return;
			}
			if (kindTok == TOKEN_BRACKET) {
				bracket(data[start], start, stop);
				return;
			}
			if (kindTok == TOKEN_KEY || kindTok == TOKEN_BLOCK || kindTok == TOKEN_LABEL || kindTok == TOKEN_COMMENT) {
				if (depth > 0 && kind[depth - 1] == 1) {
					setKey(start, stop);
					hasMembers[depth - 1] = true;
					markMembers();
				}
				return;
			}
			// a scalar value
			if (depth > 0) {
				if (kind[depth - 1] == 2) {
					hasMembers[depth - 1] = true;
				}
				scalarValue(kindTok, start, stop);
			}
		}
		private void markMembers() {
			if (depth == 1) {
				rootHasMembers = true;
			}
			if (depth - 1 < MAX_DEPTH) {
				int open = openPos[depth - 1];
				if (tfOpen >= 0 && depth == tfDepth && open == tfOpen) {
					tfHasMembers = true;
				}
				if (rpOpen >= 0 && depth == rpDepth && open == rpOpen) {
					rpHasMembers = true;
				}
				if (provObjDepth >= 0 && depth == provObjDepth && open == provObjOpen) {
					provObjHasMembers = true;
				}
			}
		}

		/** True when the object that holds the current key is the recorded container. */
		private boolean parentIs(int open) {
			return depth > 0 && depth - 1 < MAX_DEPTH && openPos[depth - 1] == open;
		}

		int tfDepth = -1;
		int rpDepth = -1;

		private void bracket(byte b, int start, int stop) {
			if (b == '{') {
				if (depth == 0) {
					rootSeen = true;
					rootOpen = start;
				} else {
					if (kind[depth - 1] == 2) {
						hasMembers[depth - 1] = true;
					}
					containerValueStart(start, true);
				}
				if (depth < MAX_DEPTH) {
					kind[depth] = 1;
					hasMembers[depth] = false;
					openPos[depth] = start;
					keys[depth] = null;
					depth++;
					if (depth == 1) {
						// root
					}
				} else {
					depth++;
				}
				return;
			}
			if (b == '[') {
				if (depth > 0 && kind[depth - 1] == 2) {
					hasMembers[depth - 1] = true;
				}
				if (depth > 0) {
					containerValueStart(start, false);
				}
				if (depth == 1 && "terraform".equals(keyOf(0))) {
					tfArraySeen = true;
				}
				if (depth < MAX_DEPTH) {
					kind[depth] = 2;
					hasMembers[depth] = false;
					openPos[depth] = start;
					keys[depth] = null;
				}
				depth++;
				return;
			}
			if (b == '}' || b == ']') {
				depth--;
				if (depth < 0) {
					depth = 0;
					return;
				}
				if (depth == 0) {
					rootClose = stop;
					rootHasMembers = depth < MAX_DEPTH && hasMembers[0];
					return;
				}
				if (depth < MAX_DEPTH) {
					if (tfDepth == depth + 1 && tfOpen == openPos[depth]) {
						tfClose = stop;
						tfHasMembers = hasMembers[depth];
					}
					if (rpDepth == depth + 1 && rpOpen == openPos[depth]) {
						rpClose = stop;
						rpHasMembers = hasMembers[depth];
					}
					if (provObjDepth == depth + 1 && provObjOpen == openPos[depth]) {
						provObjClose = stop;
						provObjHasMembers = hasMembers[depth];
					}
					if (pendingProviderDepth == depth + 1 && pendingProviderOpen == openPos[depth]) {
						finishPendingProvider();
					}
				}
			}
		}

		/** Called before the new container is pushed, so depth is the parent depth. */
		private void containerValueStart(int start, boolean isObject) {
			if (depth >= MAX_DEPTH || kind[depth - 1] != 1) {
				return;
			}
			String parentKey = keyOf(depth - 1);
			if (depth == 1 && "terraform".equals(parentKey) && isObject) {
				tfOpen = start;
				tfDepth = depth + 1;
				return;
			}
			if (tfDepth == depth && parentIs(tfOpen) && "required_providers".equals(parentKey) && isObject) {
				rpOpen = start;
				rpDepth = depth + 1;
				return;
			}
			if (rpDepth == depth && parentIs(rpOpen) && parentKey != null && !"//".equals(parentKey)) {
				if (provider != null && provider.equals(parentKey) && isObject) {
					provFound = true;
					provIsObject = true;
					provObjOpen = start;
					provObjDepth = depth + 1;
				}
				pendingProvider = parentKey;
				pendingProviderVersioned = false;
				pendingProviderDepth = depth + 1;
				pendingProviderOpen = start;
			}
		}

		private void finishPendingProvider() {
			if (pendingProvider != null && pendingProviderVersioned) {
				versionedProviders.add(pendingProvider);
			}
			pendingProvider = null;
			pendingProviderDepth = -1;
		}

		private void scalarValue(int kindTok, int start, int stop) {
			if (depth - 1 >= MAX_DEPTH) {
				return;
			}
			boolean inObject = kind[depth - 1] == 1;
			String key = inObject ? keyOf(depth - 1) : null;
			boolean isString = kindTok == TOKEN_STRING && data[start] == '"';
			int innerStart = start + 1;
			int innerEnd = Math.max(innerStart, stop - 1);

			if (tfDepth == depth && parentIs(tfOpen) && "required_version".equals(key)) {
				requiredVersionSeen = true;
				if (isString) {
					requiredVersionText = new String(decode(data, innerStart, innerEnd), StandardCharsets.UTF_8);
					reqVerInnerStart = innerStart;
					reqVerInnerEnd = innerEnd;
				}
			}
			if (rpDepth == depth && parentIs(rpOpen) && key != null && !"//".equals(key)) {
				// legacy form: "aws": "~> 4.0"
				if (provider != null && provider.equals(key)) {
					provFound = true;
					provIsString = isString;
					if (isString) {
						provStrInnerStart = innerStart;
						provStrInnerEnd = innerEnd;
					}
				}
				if (isString) {
					versionedProviders.add(key);
				}
			}
			if (provObjDepth == depth && parentIs(provObjOpen) && "version".equals(key) && isString) {
				provVerInnerStart = innerStart;
				provVerInnerEnd = innerEnd;
			}
			if (pendingProviderDepth == depth && parentIs(pendingProviderOpen) && "version".equals(key)) {
				pendingProviderVersioned = true;
			}
		}

		private String keyOf(int frame) {
			byte[] k = keys[frame];
			return k == null ? null : new String(k, StandardCharsets.UTF_8);
		}

		private void setKey(int start, int stop) {
			if (depth - 1 >= MAX_DEPTH) {
				return;
			}
			keys[depth - 1] = decode(data, start + 1, Math.max(start + 1, stop - 1));
		}

		/** Decodes a JSON string body, including unicode escapes. */
		static byte[] decode(byte[] d, int from, int to) {
			StringBuilder sb = new StringBuilder(Math.max(0, to - from));
			int i = from;
			while (i < to) {
				char c = (char) (d[i] & 0xFF);
				if (c == '\\' && i + 1 < to) {
					char e = (char) (d[i + 1] & 0xFF);
					if (e == 'u' && i + 6 <= to) {
						try {
							sb.append((char) Integer.parseInt(new String(d, i + 2, 4, StandardCharsets.US_ASCII), 16));
							i += 6;
							continue;
						} catch (NumberFormatException ignored) {
							// keep as is
						}
					}
					switch (e) {
					case 'n': sb.append('\n'); break;
					case 't': sb.append('\t'); break;
					case 'r': sb.append('\r'); break;
					case 'b': sb.append('\b'); break;
					case 'f': sb.append('\f'); break;
					default:
						// copy raw bytes of the escaped char
						sb.append(e);
					}
					i += 2;
					continue;
				}
				// copy UTF-8 sequence as chars
				int b = d[i] & 0xFF;
				if (b < 0x80) {
					sb.append((char) b);
					i++;
				} else {
					int len = (b >= 0xF0) ? 4 : (b >= 0xE0) ? 3 : 2;
					int end = Math.min(to, i + len);
					sb.append(new String(d, i, end - i, StandardCharsets.UTF_8));
					i = end;
				}
			}
			return sb.toString().getBytes(StandardCharsets.UTF_8);
		}
	}
}
