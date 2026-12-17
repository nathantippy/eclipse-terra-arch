/*
 * Collects the names one Terraform file defines, even when the file is only half typed.
 * Content assist uses those names for variables, locals, modules, resources, and data sources.
 */
package net.terraarch.assist;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The names that one .tf or .tofu text defines. Built by scanning the text, so it also works on half-typed files. */
public final class FileSymbols {

	/** One named thing, with a short detail text for the proposal list. */
	public static final class Sym {
		public final String name;
		public String type = "";
		public String description = "";
		public String source = "";
		public String hasDefault = "";
		/** Argument and nested block names set in the block of a resource or data source. */
		public final Set<String> argNames = new LinkedHashSet<>();

		Sym(String name) {
			this.name = name;
		}
	}

	public final Map<String, Sym> variables = new LinkedHashMap<>();
	public final Map<String, Sym> locals = new LinkedHashMap<>();
	public final Map<String, Sym> outputs = new LinkedHashMap<>();
	public final Map<String, Sym> modules = new LinkedHashMap<>();
	/** type -> name -> symbol */
	public final Map<String, Map<String, Sym>> resources = new LinkedHashMap<>();
	public final Map<String, Map<String, Sym>> data = new LinkedHashMap<>();
	/** "type" -> attribute names that this file reads, e.g. aws_s3_bucket.b.arn gives aws_s3_bucket -> arn */
	public final Map<String, Set<String>> usedResourceAttrs = new LinkedHashMap<>();
	public final Map<String, Set<String>> usedDataAttrs = new LinkedHashMap<>();

	private static final Pattern REF = Pattern.compile(
			"(?<![A-Za-z0-9_.\\-])(data\\.)?([A-Za-z][A-Za-z0-9]*_[A-Za-z0-9_]+)\\.([A-Za-z0-9_\\-]+)(?:\\[[^\\]]*\\])?\\.([A-Za-z_][A-Za-z0-9_]*)");

	public static FileSymbols scan(final String text) {
		final FileSymbols fs = new FileSymbols();
		HclLexer.scan(text, text.length(), new HclLexer.Handler() {
			@Override
			public void blockOpen(HclLexer.Block b, int pos) {
				if (b.depth == 0 && !b.labels.isEmpty()) {
					String l0 = b.labels.get(0);
					switch (b.type) {
					case "variable":
						fs.variables.put(l0, new Sym(l0));
						break;
					case "output":
						fs.outputs.put(l0, new Sym(l0));
						break;
					case "module":
						fs.modules.put(l0, new Sym(l0));
						break;
					case "resource":
						if (b.labels.size() > 1) {
							fs.resources.computeIfAbsent(l0, k -> new LinkedHashMap<>()).put(b.labels.get(1), new Sym(b.labels.get(1)));
						}
						break;
					case "data":
						if (b.labels.size() > 1) {
							fs.data.computeIfAbsent(l0, k -> new LinkedHashMap<>()).put(b.labels.get(1), new Sym(b.labels.get(1)));
						}
						break;
					default:
						break;
					}
				} else if (b.depth >= 1 && b.parent != null && b.parent.depth == 0) {
					// a nested block of a resource or data source: its name is a readable attribute
					Sym s = symFor(fs, b.parent);
					if (s != null) {
						s.argNames.add(b.type);
					}
				}
			}

			@Override
			public void attribute(HclLexer.Block enclosing, String name, int valueStart) {
				if (enclosing.depth != 0) {
					return;
				}
				if ("locals".equals(enclosing.type) && enclosing.labels.isEmpty()) {
					Sym s = fs.locals.computeIfAbsent(name, Sym::new);
					s.description = "";
					return;
				}
				Sym s = symFor(fs, enclosing);
				if (s == null) {
					return;
				}
				String rest = restOfLine(text, valueStart);
				switch (enclosing.type) {
				case "variable":
					if ("type".equals(name)) {
						s.type = rest;
					} else if ("description".equals(name)) {
						s.description = unquote(rest);
					} else if ("default".equals(name)) {
						s.hasDefault = "default";
					}
					break;
				case "output":
					if ("description".equals(name)) {
						s.description = unquote(rest);
					}
					break;
				case "module":
					if ("source".equals(name)) {
						s.source = unquote(rest);
					}
					break;
				case "resource":
				case "data":
					s.argNames.add(name);
					break;
				default:
					break;
				}
			}
		});
		Matcher m = REF.matcher(text);
		while (m.find()) {
			Map<String, Set<String>> tgt = m.group(1) != null ? fs.usedDataAttrs : fs.usedResourceAttrs;
			tgt.computeIfAbsent(m.group(2), k -> new LinkedHashSet<>()).add(m.group(4));
		}
		return fs;
	}

	private static Sym symFor(FileSymbols fs, HclLexer.Block b) {
		if (b.labels.isEmpty()) {
			return null;
		}
		String l0 = b.labels.get(0);
		switch (b.type) {
		case "variable":
			return fs.variables.get(l0);
		case "output":
			return fs.outputs.get(l0);
		case "module":
			return fs.modules.get(l0);
		case "resource":
		case "data": {
			if (b.labels.size() < 2) {
				return null;
			}
			Map<String, Map<String, Sym>> m = "resource".equals(b.type) ? fs.resources : fs.data;
			Map<String, Sym> byName = m.get(l0);
			return byName == null ? null : byName.get(b.labels.get(1));
		}
		default:
			return null;
		}
	}

	static String restOfLine(String text, int from) {
		int e = from;
		while (e < text.length() && text.charAt(e) != '\n' && text.charAt(e) != '\r') {
			e++;
		}
		String s = text.substring(from, e).trim();
		int hash = s.indexOf(" #");
		if (hash >= 0 && s.indexOf('"') < 0) {
			s = s.substring(0, hash).trim();
		}
		return s.length() > 80 ? s.substring(0, 80) : s;
	}

	static String unquote(String s) {
		s = s.trim();
		if (s.length() >= 2 && s.charAt(0) == '"') {
			int e = s.lastIndexOf('"');
			if (e > 0) {
				return s.substring(1, e);
			}
		}
		if (s.startsWith("\"")) {
			return s.substring(1);
		}
		return s;
	}
}
