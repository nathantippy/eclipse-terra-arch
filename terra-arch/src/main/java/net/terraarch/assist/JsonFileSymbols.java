/*
 * Scans a .tf.json or .tofu.json text into FileSymbols using pure Java and fixed depth.
 * Works on half-typed JSON files so content assist sees symbols while editing.
 */
package net.terraarch.assist;

import java.util.LinkedHashMap;
import java.util.Map;

/** Pure-Java streaming scanner for .tf.json and .tofu.json definitions (no parser jar dependency). */
public final class JsonFileSymbols {

	private static final int MAX_DEPTH = 32;
	private static final int KIND_OBJ = 1;
	private static final int KIND_ARR = 2;

	private static final int ROLE_NONE = 0;
	private static final int ROLE_ROOT = 1;
	private static final int ROLE_LOCALS = 2;
	private static final int ROLE_VAR_MAP = 3;
	private static final int ROLE_OUT_MAP = 4;
	private static final int ROLE_MOD_MAP = 5;
	private static final int ROLE_RES_TYPE_MAP = 6;
	private static final int ROLE_RES_NAME_MAP = 7;
	private static final int ROLE_DATA_TYPE_MAP = 8;
	private static final int ROLE_DATA_NAME_MAP = 9;
	private static final int ROLE_VAR_BODY = 10;
	private static final int ROLE_MOD_BODY = 11;
	private static final int ROLE_RES_BODY = 12;
	private static final int ROLE_DATA_BODY = 13;

	private JsonFileSymbols() {
	}

	public static FileSymbols scan(String text) {
		FileSymbols fs = new FileSymbols();
		if (text == null || text.isEmpty()) {
			return fs;
		}
		int[] kind = new int[MAX_DEPTH];
		int[] role = new int[MAX_DEPTH];
		boolean[] expectKey = new boolean[MAX_DEPTH];
		String[] activeType = new String[MAX_DEPTH];
		FileSymbols.Sym[] activeSym = new FileSymbols.Sym[MAX_DEPTH];
		int depth = 0;

		String pendingKey = null;
		int pendingRole = ROLE_NONE;
		String pendingType = null;
		FileSymbols.Sym pendingSym = null;

		int n = text.length();
		int i = 0;
		while (i < n) {
			char c = text.charAt(i);
			if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
				i++;
				continue;
			}
			if (c == '{') {
				if (depth >= MAX_DEPTH) {
					break;
				}
				int r;
				String t = null;
				FileSymbols.Sym s = null;
				if (depth == 0) {
					r = ROLE_ROOT;
				} else if (kind[depth - 1] == KIND_ARR) {
					// Array element inherits the array's role/type/sym
					r = role[depth - 1];
					t = activeType[depth - 1];
					s = activeSym[depth - 1];
				} else {
					r = pendingRole;
					t = pendingType;
					s = pendingSym;
				}
				kind[depth] = KIND_OBJ;
				role[depth] = r;
				expectKey[depth] = true;
				activeType[depth] = t;
				activeSym[depth] = s;
				depth++;
				pendingKey = null;
				pendingRole = ROLE_NONE;
				pendingType = null;
				pendingSym = null;
				i++;
				continue;
			}
			if (c == '[') {
				if (depth >= MAX_DEPTH) {
					break;
				}
				int r = (depth > 0 && kind[depth - 1] == KIND_OBJ) ? pendingRole : ROLE_NONE;
				String t = (depth > 0 && kind[depth - 1] == KIND_OBJ) ? pendingType : null;
				FileSymbols.Sym s = (depth > 0 && kind[depth - 1] == KIND_OBJ) ? pendingSym : null;
				kind[depth] = KIND_ARR;
				role[depth] = r;
				expectKey[depth] = false;
				activeType[depth] = t;
				activeSym[depth] = s;
				depth++;
				pendingKey = null;
				pendingRole = ROLE_NONE;
				pendingType = null;
				pendingSym = null;
				i++;
				continue;
			}
			if (c == '}' || c == ']') {
				if (depth > 0) {
					depth--;
				}
				pendingKey = null;
				pendingRole = ROLE_NONE;
				pendingType = null;
				pendingSym = null;
				i++;
				continue;
			}
			if (c == ',') {
				if (depth > 0 && kind[depth - 1] == KIND_OBJ) {
					expectKey[depth - 1] = true;
				}
				pendingKey = null;
				pendingRole = ROLE_NONE;
				pendingType = null;
				pendingSym = null;
				i++;
				continue;
			}
			if (c == ':') {
				if (depth > 0 && kind[depth - 1] == KIND_OBJ) {
					expectKey[depth - 1] = false;
				}
				i++;
				continue;
			}
			if (c == '"') {
				StringBuilder sb = new StringBuilder();
				i++;
				while (i < n) {
					char ch = text.charAt(i++);
					if (ch == '"') {
						break;
					}
					if (ch == '\\' && i < n) {
						char esc = text.charAt(i++);
						if (esc == 'u' && i + 4 <= n) {
							try {
								sb.append((char) Integer.parseInt(text.substring(i, i + 4), 16));
								i += 4;
							} catch (NumberFormatException ignored) {
								sb.append(esc);
							}
						} else if (esc == 'n') {
							sb.append('\n');
						} else if (esc == 'r') {
							sb.append('\r');
						} else if (esc == 't') {
							sb.append('\t');
						} else {
							sb.append(esc);
						}
					} else if (sb.length() < 256) {
						sb.append(ch);
					}
				}
				String val = sb.toString();
				if (depth > 0 && kind[depth - 1] == KIND_OBJ && expectKey[depth - 1]) {
					pendingKey = val;
					pendingRole = ROLE_NONE;
					pendingType = null;
					pendingSym = null;
					int r = role[depth - 1];
					if (r == ROLE_ROOT) {
						switch (val) {
						case "locals": pendingRole = ROLE_LOCALS; break;
						case "variable": pendingRole = ROLE_VAR_MAP; break;
						case "output": pendingRole = ROLE_OUT_MAP; break;
						case "module": pendingRole = ROLE_MOD_MAP; break;
						case "resource": pendingRole = ROLE_RES_TYPE_MAP; break;
						case "data": pendingRole = ROLE_DATA_TYPE_MAP; break;
						default: pendingRole = ROLE_NONE; break;
						}
					} else if (r == ROLE_LOCALS && !"//".equals(val)) {
						fs.locals.put(val, new FileSymbols.Sym(val));
					} else if (r == ROLE_VAR_MAP && !"//".equals(val)) {
						FileSymbols.Sym sym = new FileSymbols.Sym(val);
						fs.variables.put(val, sym);
						pendingRole = ROLE_VAR_BODY;
						pendingSym = sym;
					} else if (r == ROLE_OUT_MAP && !"//".equals(val)) {
						fs.outputs.put(val, new FileSymbols.Sym(val));
					} else if (r == ROLE_MOD_MAP && !"//".equals(val)) {
						FileSymbols.Sym sym = new FileSymbols.Sym(val);
						fs.modules.put(val, sym);
						pendingRole = ROLE_MOD_BODY;
						pendingSym = sym;
					} else if (r == ROLE_RES_TYPE_MAP && !"//".equals(val)) {
						pendingRole = ROLE_RES_NAME_MAP;
						pendingType = val;
					} else if (r == ROLE_DATA_TYPE_MAP && !"//".equals(val)) {
						pendingRole = ROLE_DATA_NAME_MAP;
						pendingType = val;
					} else if (r == ROLE_RES_NAME_MAP && !"//".equals(val) && activeType[depth - 1] != null) {
						FileSymbols.Sym sym = new FileSymbols.Sym(val);
						fs.resources.computeIfAbsent(activeType[depth - 1], k -> new LinkedHashMap<>()).put(val, sym);
						pendingRole = ROLE_RES_BODY;
						pendingSym = sym;
					} else if (r == ROLE_DATA_NAME_MAP && !"//".equals(val) && activeType[depth - 1] != null) {
						FileSymbols.Sym sym = new FileSymbols.Sym(val);
						fs.data.computeIfAbsent(activeType[depth - 1], k -> new LinkedHashMap<>()).put(val, sym);
						pendingRole = ROLE_DATA_BODY;
						pendingSym = sym;
					} else if ((r == ROLE_RES_BODY || r == ROLE_DATA_BODY) && !"//".equals(val) && activeSym[depth - 1] != null) {
						activeSym[depth - 1].argNames.add(val);
					}
				} else if (depth > 0 && kind[depth - 1] == KIND_OBJ && pendingKey != null) {
					int r = role[depth - 1];
					FileSymbols.Sym sym = activeSym[depth - 1];
					if (sym != null) {
						if (r == ROLE_VAR_BODY) {
							if ("description".equals(pendingKey)) {
								sym.description = val;
							} else if ("type".equals(pendingKey)) {
								sym.type = val;
							} else if ("default".equals(pendingKey)) {
								sym.hasDefault = "default";
							}
						} else if (r == ROLE_MOD_BODY && "source".equals(pendingKey)) {
							sym.source = val;
						}
					}
				}
				continue;
			}
			// Number / true / false / null
			if (depth > 0 && kind[depth - 1] == KIND_OBJ && role[depth - 1] == ROLE_VAR_BODY
					&& "default".equals(pendingKey) && activeSym[depth - 1] != null) {
				activeSym[depth - 1].hasDefault = "default";
			}
			i++;
		}
		return fs;
	}
}
