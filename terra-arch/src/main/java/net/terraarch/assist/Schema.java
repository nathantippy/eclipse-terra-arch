/*
 * Stores the resource and data attributes that content assist needs from a provider schema.
 * It is the small form of the JSON that the schema command prints.
 */
package net.terraarch.assist;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * The part of a provider schema that content assist needs: for each resource type and data
 * source type, its attributes (with type, description and flags) and its nested blocks.
 * It is the compact form of the output of "tofu providers schema -json".
 */
public final class Schema {

	public static final int MAX_DESC = 200;

	public static final class Attr {
		public final String name;
		public final String type;          // short text, for example string, list(string), object
		public final String description;
		public final boolean required;
		public final boolean optional;
		public final boolean computed;
		public final Block objectAttrs;    // not null when the type is an object (or a collection of objects)

		public Attr(String name, String type, String description, boolean required, boolean optional, boolean computed, Block objectAttrs) {
			this.name = name;
			this.type = type;
			this.description = description;
			this.required = required;
			this.optional = optional;
			this.computed = computed;
			this.objectAttrs = objectAttrs;
		}

		public String flags() {
			if (required) {
				return "required";
			}
			if (optional && computed) {
				return "optional, computed";
			}
			if (optional) {
				return "optional";
			}
			return computed ? "computed" : "";
		}
	}

	public static final class Block {
		public final Map<String, Attr> attrs = new TreeMap<>();
		public final Map<String, Nested> blocks = new TreeMap<>();
	}

	public static final class Nested {
		public final String name;
		public final String nesting;       // single, list, set, map, group
		public final Block block;

		public Nested(String name, String nesting, Block block) {
			this.name = name;
			this.nesting = nesting;
			this.block = block;
		}
	}

	public final Map<String, Block> resources = new TreeMap<>();
	public final Map<String, Block> dataSources = new TreeMap<>();
	/** provider short name (aws) -> version when known */
	public final Map<String, String> providers = new LinkedHashMap<>();

	public Block resource(String type) {
		return resources.get(type);
	}

	public Block dataSource(String type) {
		return dataSources.get(type);
	}

	// ---- binary cache format (not Java serialization) ----

	private static final int MAGIC = 0x54415343; // TASC
	private static final int FORMAT = 1;

	public void write(DataOutputStream out) throws IOException {
		out.writeInt(MAGIC);
		out.writeInt(FORMAT);
		out.writeInt(providers.size());
		for (Map.Entry<String, String> e : providers.entrySet()) {
			out.writeUTF(e.getKey());
			out.writeUTF(e.getValue());
		}
		writeMap(out, resources);
		writeMap(out, dataSources);
	}

	private static void writeMap(DataOutputStream out, Map<String, Block> m) throws IOException {
		out.writeInt(m.size());
		for (Map.Entry<String, Block> e : m.entrySet()) {
			out.writeUTF(e.getKey());
			writeBlock(out, e.getValue());
		}
	}

	private static void writeBlock(DataOutputStream out, Block b) throws IOException {
		out.writeInt(b.attrs.size());
		for (Attr a : b.attrs.values()) {
			out.writeUTF(a.name);
			out.writeUTF(a.type);
			out.writeUTF(a.description);
			out.writeByte((a.required ? 1 : 0) | (a.optional ? 2 : 0) | (a.computed ? 4 : 0) | (a.objectAttrs != null ? 8 : 0));
			if (a.objectAttrs != null) {
				writeBlock(out, a.objectAttrs);
			}
		}
		out.writeInt(b.blocks.size());
		for (Nested n : b.blocks.values()) {
			out.writeUTF(n.name);
			out.writeUTF(n.nesting);
			writeBlock(out, n.block);
		}
	}

	public static Schema read(DataInputStream in) throws IOException {
		if (in.readInt() != MAGIC || in.readInt() != FORMAT) {
			throw new IOException("not a schema cache of this format");
		}
		Schema s = new Schema();
		int np = in.readInt();
		for (int i = 0; i < np; i++) {
			s.providers.put(in.readUTF(), in.readUTF());
		}
		readMap(in, s.resources);
		readMap(in, s.dataSources);
		return s;
	}

	private static void readMap(DataInputStream in, Map<String, Block> m) throws IOException {
		int n = in.readInt();
		for (int i = 0; i < n; i++) {
			String k = in.readUTF();
			m.put(k, readBlock(in));
		}
	}

	private static Block readBlock(DataInputStream in) throws IOException {
		Block b = new Block();
		int na = in.readInt();
		for (int i = 0; i < na; i++) {
			String name = in.readUTF();
			String type = in.readUTF();
			String desc = in.readUTF();
			int fl = in.readUnsignedByte();
			Block obj = (fl & 8) != 0 ? readBlock(in) : null;
			b.attrs.put(name, new Attr(name, type, desc, (fl & 1) != 0, (fl & 2) != 0, (fl & 4) != 0, obj));
		}
		int nb = in.readInt();
		for (int i = 0; i < nb; i++) {
			String name = in.readUTF();
			String nesting = in.readUTF();
			b.blocks.put(name, new Nested(name, nesting, readBlock(in)));
		}
		return b;
	}
}
