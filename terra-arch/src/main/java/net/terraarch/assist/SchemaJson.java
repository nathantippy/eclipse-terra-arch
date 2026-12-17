/*
 * Reads the provider schema JSON into the small schema that content assist stores.
 * It reads one resource at a time so a large schema does not fill memory.
 */
package net.terraarch.assist;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the JSON of "tofu providers schema -json" into a {@link Schema}. The reader works as a
 * stream: one resource schema at a time is turned into a small tree and then dropped, so a
 * provider schema of many megabytes does not need a lot of memory. Pure Java, no libraries.
 */
public final class SchemaJson {

	private final Reader in;
	private final char[] buf = new char[1 << 16];
	private int len;
	private int pos;

	private SchemaJson(Reader in) {
		this.in = in;
	}

	public static Schema parse(Reader reader) throws IOException {
		SchemaJson p = new SchemaJson(reader);
		Schema s = new Schema();
		p.root(s);
		return s;
	}

	// ---- low level ----

	private int peek() throws IOException {
		if (pos >= len) {
			len = in.read(buf, 0, buf.length);
			pos = 0;
			if (len <= 0) {
				len = 0;
				return -1;
			}
		}
		return buf[pos];
	}

	private int next() throws IOException {
		int c = peek();
		if (c >= 0) {
			pos++;
		}
		return c;
	}

	private void ws() throws IOException {
		int c;
		while ((c = peek()) == ' ' || c == '\n' || c == '\r' || c == '\t') {
			pos++;
		}
	}

	private void expect(char c) throws IOException {
		ws();
		int n = next();
		if (n != c) {
			throw new IOException("JSON: expected '" + c + "' but found '" + (char) n + "'");
		}
	}

	private String string() throws IOException {
		ws();
		if (next() != '"') {
			throw new IOException("JSON: string expected");
		}
		StringBuilder sb = new StringBuilder();
		while (true) {
			int c = next();
			if (c < 0) {
				throw new IOException("JSON: unterminated string");
			}
			if (c == '"') {
				return sb.toString();
			}
			if (c == '\\') {
				int e = next();
				switch (e) {
				case 'n': sb.append('\n'); break;
				case 't': sb.append('\t'); break;
				case 'r': sb.append('\r'); break;
				case 'b': sb.append('\b'); break;
				case 'f': sb.append('\f'); break;
				case 'u': {
					int v = 0;
					for (int i = 0; i < 4; i++) {
						v = v * 16 + Character.digit(next(), 16);
					}
					sb.append((char) v);
					break;
				}
				default: sb.append((char) e);
				}
			} else {
				sb.append((char) c);
			}
		}
	}

	/** Reads any value into Map, List, String, Boolean, Double or null. */
	private Object value() throws IOException {
		ws();
		int c = peek();
		if (c == '{') {
			pos++;
			Map<String, Object> m = new LinkedHashMap<>();
			ws();
			if (peek() == '}') {
				pos++;
				return m;
			}
			while (true) {
				String k = string();
				expect(':');
				m.put(k, value());
				ws();
				int d = next();
				if (d == '}') {
					return m;
				}
				if (d != ',') {
					throw new IOException("JSON: , or } expected");
				}
			}
		}
		if (c == '[') {
			pos++;
			List<Object> l = new ArrayList<>();
			ws();
			if (peek() == ']') {
				pos++;
				return l;
			}
			while (true) {
				l.add(value());
				ws();
				int d = next();
				if (d == ']') {
					return l;
				}
				if (d != ',') {
					throw new IOException("JSON: , or ] expected");
				}
			}
		}
		if (c == '"') {
			return string();
		}
		StringBuilder sb = new StringBuilder();
		while ((c = peek()) >= 0 && c != ',' && c != '}' && c != ']' && c != ' ' && c != '\n' && c != '\r' && c != '\t') {
			sb.append((char) c);
			pos++;
		}
		String t = sb.toString();
		if (t.equals("true")) {
			return Boolean.TRUE;
		}
		if (t.equals("false")) {
			return Boolean.FALSE;
		}
		if (t.equals("null")) {
			return null;
		}
		try {
			return Double.valueOf(t);
		} catch (NumberFormatException e) {
			throw new IOException("JSON: bad value " + t);
		}
	}

	// ---- schema layout ----

	private void root(Schema s) throws IOException {
		expect('{');
		ws();
		if (peek() == '}') {
			pos++;
			return;
		}
		while (true) {
			String k = string();
			expect(':');
			if (k.equals("provider_schemas")) {
				providerSchemas(s);
			} else {
				value();
			}
			ws();
			int d = next();
			if (d == '}') {
				return;
			}
			if (d != ',') {
				throw new IOException("JSON: , or } expected");
			}
		}
	}

	private void providerSchemas(Schema s) throws IOException {
		expect('{');
		ws();
		if (peek() == '}') {
			pos++;
			return;
		}
		while (true) {
			String addr = string(); // registry.opentofu.org/hashicorp/aws
			expect(':');
			provider(s, addr);
			ws();
			int d = next();
			if (d == '}') {
				return;
			}
			if (d != ',') {
				throw new IOException("JSON: , or } expected");
			}
		}
	}

	private void provider(Schema s, String addr) throws IOException {
		int slash = addr.lastIndexOf('/');
		s.providers.put(slash >= 0 ? addr.substring(slash + 1) : addr, addr);
		expect('{');
		ws();
		if (peek() == '}') {
			pos++;
			return;
		}
		while (true) {
			String k = string();
			expect(':');
			if (k.equals("resource_schemas")) {
				typeMap(s.resources);
			} else if (k.equals("data_source_schemas")) {
				typeMap(s.dataSources);
			} else {
				value();
			}
			ws();
			int d = next();
			if (d == '}') {
				return;
			}
			if (d != ',') {
				throw new IOException("JSON: , or } expected");
			}
		}
	}

	@SuppressWarnings("unchecked")
	private void typeMap(Map<String, Schema.Block> into) throws IOException {
		expect('{');
		ws();
		if (peek() == '}') {
			pos++;
			return;
		}
		while (true) {
			String type = string();
			expect(':');
			Object v = value(); // one resource schema at a time
			if (v instanceof Map) {
				Object block = ((Map<String, Object>) v).get("block");
				if (block instanceof Map) {
					into.put(type, toBlock((Map<String, Object>) block));
				}
			}
			ws();
			int d = next();
			if (d == '}') {
				return;
			}
			if (d != ',') {
				throw new IOException("JSON: , or } expected");
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static Schema.Block toBlock(Map<String, Object> block) {
		Schema.Block b = new Schema.Block();
		Object attrs = block.get("attributes");
		if (attrs instanceof Map) {
			for (Map.Entry<String, Object> e : ((Map<String, Object>) attrs).entrySet()) {
				if (!(e.getValue() instanceof Map)) {
					continue;
				}
				Map<String, Object> a = (Map<String, Object>) e.getValue();
				Object type = a.get("type");
				Schema.Block obj = null;
				String typeText;
				if (type != null) {
					typeText = typeText(type, 0);
					obj = objectOf(type, 0);
				} else if (a.get("nested_type") instanceof Map) {
					// newer schema form: nested attributes
					Map<String, Object> nt = (Map<String, Object>) a.get("nested_type");
					obj = toBlock(nt);
					typeText = "object";
					Object nm = nt.get("nesting_mode");
					if (nm != null && !"single".equals(nm)) {
						typeText = nm + "(object)";
					}
				} else {
					typeText = "";
				}
				b.attrs.put(e.getKey(), new Schema.Attr(e.getKey(), typeText, cut(a.get("description")),
						Boolean.TRUE.equals(a.get("required")), Boolean.TRUE.equals(a.get("optional")),
						Boolean.TRUE.equals(a.get("computed")), obj));
			}
		}
		Object blocks = block.get("block_types");
		if (blocks instanceof Map) {
			for (Map.Entry<String, Object> e : ((Map<String, Object>) blocks).entrySet()) {
				if (!(e.getValue() instanceof Map)) {
					continue;
				}
				Map<String, Object> n = (Map<String, Object>) e.getValue();
				Object inner = n.get("block");
				if (inner instanceof Map) {
					b.blocks.put(e.getKey(), new Schema.Nested(e.getKey(), String.valueOf(n.get("nesting_mode")), toBlock((Map<String, Object>) inner)));
				}
			}
		}
		return b;
	}

	private static String cut(Object d) {
		if (!(d instanceof String)) {
			return "";
		}
		String s = ((String) d).replace('\n', ' ').trim();
		return s.length() > Schema.MAX_DESC ? s.substring(0, Schema.MAX_DESC - 3) + "..." : s;
	}

	@SuppressWarnings("unchecked")
	private static String typeText(Object type, int depth) {
		if (type instanceof String) {
			return (String) type;
		}
		if (type instanceof List) {
			List<Object> l = (List<Object>) type;
			if (l.size() == 2 && l.get(0) instanceof String) {
				String k = (String) l.get(0);
				if (k.equals("object")) {
					return "object";
				}
				return k + "(" + (depth < 2 ? typeText(l.get(1), depth + 1) : "...") + ")";
			}
		}
		return "any";
	}

	/** An object type, or a list/set/map of object type, gives the attribute names of the object. */
	@SuppressWarnings("unchecked")
	private static Schema.Block objectOf(Object type, int depth) {
		if (depth > 3 || !(type instanceof List)) {
			return null;
		}
		List<Object> l = (List<Object>) type;
		if (l.size() != 2 || !(l.get(0) instanceof String)) {
			return null;
		}
		String k = (String) l.get(0);
		if (k.equals("object") && l.get(1) instanceof Map) {
			Schema.Block b = new Schema.Block();
			for (Map.Entry<String, Object> e : ((Map<String, Object>) l.get(1)).entrySet()) {
				b.attrs.put(e.getKey(), new Schema.Attr(e.getKey(), typeText(e.getValue(), 1), "", false, false, true, objectOf(e.getValue(), depth + 1)));
			}
			return b;
		}
		if (k.equals("list") || k.equals("set") || k.equals("map")) {
			return objectOf(l.get(1), depth + 1);
		}
		return null;
	}
}
