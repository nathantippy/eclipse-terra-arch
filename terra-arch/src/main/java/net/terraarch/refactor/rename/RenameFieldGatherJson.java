/*
 * Collects exact rename edits for .tf.json and .tofu.json files using JsonConfigReader.
 * Converts UTF-8 byte spans to UTF-16 char offsets and JSON-escapes every replacement name.
 */
package net.terraarch.refactor.rename;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.javanut.terraform.parse.BlockType;
import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;

// r[impl editor.json] r[impl rename.references] r[impl rename.batch]
public final class RenameFieldGatherJson {

	public static final class ByteEdit {
		public final int byteStart;
		public final int byteEnd;
		public final String escapedReplacement;

		public ByteEdit(int byteStart, int byteEnd, String escapedReplacement) {
			this.byteStart = byteStart;
			this.byteEnd = byteEnd;
			this.escapedReplacement = escapedReplacement;
		}
	}

	private RenameFieldGatherJson() {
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

	public static List<ByteEdit> collectByteEdits(byte[] data, RenameRequests requests) {
		final List<ByteEdit> edits = new ArrayList<>();
		if (data == null || data.length == 0 || requests == null || !requests.hasRequest()) {
			return edits;
		}

		boolean ok = JsonConfigReader.read(data, new JsonConfigSink() {
			@Override
			public void onDefinitionStart(BlockType type,
					byte[] category, int catLen, int catStart, int catEnd,
					byte[] name, int nameLen, int nameStart, int nameEnd,
					int blockStart, int lineNumber) {
				if (name == null || nameLen <= 0 || nameStart < 0 || nameEnd < nameStart || nameEnd > data.length) {
					return;
				}
				matchAndRecord(type, category, catLen, name, nameLen, nameStart, nameEnd, requests, edits);
			}

			@Override
			public void onProviderAlias(byte[] provider, int providerLen, int providerEnd,
					byte[] alias, int aliasLen, int aliasStart, int aliasEnd, int lineNumber) {
				if (provider == null || providerLen <= 0 || alias == null || aliasLen <= 0
						|| aliasStart < 0 || aliasEnd < aliasStart || aliasEnd > data.length) {
					return;
				}
				requests.vistProviderNameReplacements(rep -> {
					if (bytesEqual(provider, providerLen, rep.namespace) && bytesEqual(alias, aliasLen, rep.oldName)) {
						edits.add(new ByteEdit(aliasStart, aliasEnd, escapeJsonString(rep.newName)));
					}
				});
			}

			@Override
			public void onReference(BlockType type,
					byte[] category, int catLen, int catStart, int catEnd,
					byte[] name, int nameLen, int nameStart, int nameEnd,
					byte[] attr, int attrLen, int attrStart, int attrEnd,
					int lineNumber) {
				if (name == null || nameLen <= 0 || nameStart < 0 || nameEnd < nameStart || nameEnd > data.length) {
					return;
				}
				matchAndRecord(type, category, catLen, name, nameLen, nameStart, nameEnd, requests, edits);
			}
		});

		if (!ok) {
			return new ArrayList<>();
		}

		edits.sort(Comparator.comparingInt(e -> e.byteStart));
		List<ByteEdit> clean = new ArrayList<>(edits.size());
		int lastEnd = 0;
		for (ByteEdit e : edits) {
			if (e.byteStart >= lastEnd && e.byteEnd <= data.length) {
				clean.add(e);
				lastEnd = e.byteEnd;
			}
		}
		return clean;
	}

	public static boolean collectCharEdits(byte[] data, RenameRequests requests, FileChangeVisitor visitor) {
		List<ByteEdit> edits = collectByteEdits(data, requests);
		if (edits.isEmpty()) {
			return false;
		}
		int bytePos = 0;
		int charPos = 0;
		for (ByteEdit e : edits) {
			if (e.byteStart > bytePos) {
				charPos += new String(data, bytePos, e.byteStart - bytePos, StandardCharsets.UTF_8).length();
				bytePos = e.byteStart;
			}
			int startChar = charPos;
			int spanChars = new String(data, e.byteStart, e.byteEnd - e.byteStart, StandardCharsets.UTF_8).length();
			charPos += spanChars;
			bytePos = e.byteEnd;
			visitor.newChange(startChar, spanChars, e.escapedReplacement);
		}
		return true;
	}

	public static String renameText(String jsonText, RenameRequests requests) {
		byte[] data = jsonText.getBytes(StandardCharsets.UTF_8);
		List<ByteEdit> edits = collectByteEdits(data, requests);
		if (edits.isEmpty()) {
			return jsonText;
		}
		StringBuilder out = new StringBuilder(jsonText.length() + 32);
		int pos = 0;
		for (ByteEdit e : edits) {
			if (e.byteStart > pos) {
				out.append(new String(data, pos, e.byteStart - pos, StandardCharsets.UTF_8));
			}
			out.append(e.escapedReplacement);
			pos = e.byteEnd;
		}
		if (pos < data.length) {
			out.append(new String(data, pos, data.length - pos, StandardCharsets.UTF_8));
		}
		return out.toString();
	}

	private static void matchAndRecord(BlockType type,
			byte[] category, int catLen,
			byte[] name, int nameLen, int nameStart, int nameEnd,
			RenameRequests requests, List<ByteEdit> edits) {
		if (type == null) {
			return;
		}
		switch (type) {
		case VARIABLE:
			requests.vistVarReplacements(rep -> {
				if (bytesEqual(name, nameLen, rep.oldName)) {
					edits.add(new ByteEdit(nameStart, nameEnd, escapeJsonString(rep.newName)));
				}
			});
			break;
		case LOCALS:
			requests.vistLocalReplacements(rep -> {
				if (bytesEqual(name, nameLen, rep.oldName)) {
					edits.add(new ByteEdit(nameStart, nameEnd, escapeJsonString(rep.newName)));
				}
			});
			break;
		case MODULE:
			requests.vistModuleNameReplacements(rep -> {
				if (bytesEqual(name, nameLen, rep.oldName)) {
					edits.add(new ByteEdit(nameStart, nameEnd, escapeJsonString(rep.newName)));
				}
			});
			break;
		case RESOURCE:
			requests.vistResourceNameReplacements(rep -> {
				if (bytesEqual(category, catLen, rep.namespace) && bytesEqual(name, nameLen, rep.oldName)) {
					edits.add(new ByteEdit(nameStart, nameEnd, escapeJsonString(rep.newName)));
				}
			});
			break;
		case DATA:
			requests.vistDataNameReplacements(rep -> {
				if (bytesEqual(category, catLen, rep.namespace) && bytesEqual(name, nameLen, rep.oldName)) {
					edits.add(new ByteEdit(nameStart, nameEnd, escapeJsonString(rep.newName)));
				}
			});
			break;
		case PROVIDER:
			requests.vistProviderNameReplacements(rep -> {
				if (bytesEqual(category, catLen, rep.namespace) && bytesEqual(name, nameLen, rep.oldName)) {
					edits.add(new ByteEdit(nameStart, nameEnd, escapeJsonString(rep.newName)));
				}
			});
			break;
		default:
			break;
		}
	}

	private static boolean bytesEqual(byte[] buf, int len, byte[] expected) {
		if (buf == null || expected == null || len != expected.length) {
			return false;
		}
		for (int i = 0; i < len; i++) {
			if (buf[i] != expected[i]) {
				return false;
			}
		}
		return true;
	}
}
