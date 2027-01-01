/*
 * Builds content assist choices from the text before the cursor and from names already in memory.
 * It does not wait for a full parse or for the provider schema.
 */
package net.terraarch.assist;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Computes content assist for references in Terraform and OpenTofu text:
 * var., local., module., module.x., data., data.type., data.type.name., resource type names,
 * resource names and resource attributes. It has no Eclipse dependency and does not need a
 * valid file, because it works on the text in front of the cursor.
 * It works only from data that is already in memory or small files on disk, and it never
 * waits for the provider schema (see {@link SchemaSource}).
 */
public final class CompletionEngine {

	public enum Kind { VARIABLE, LOCAL, MODULE, OUTPUT, TYPE, NAME, ATTRIBUTE, BLOCK, KEYWORD }

	public static final class Candidate {
		public final String text;      // the text to insert instead of the prefix
		public final String display;   // the text in the proposal list
		public final String detail;    // long text for the info box
		public final Kind kind;

		Candidate(String text, String detail, Kind kind) {
			this.text = text;
			this.detail = detail == null ? "" : detail;
			String shortDetail = this.detail.length() > 70 ? this.detail.substring(0, 67) + "..." : this.detail;
			String base = text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
			this.display = shortDetail.isEmpty() ? base : base + "  -  " + shortDetail;
			this.kind = kind;
		}

		@Override
		public String toString() {
			return text;
		}
	}

	public static final class Result {
		/** False when this engine does not own the position (comment, string, argument name). */
		public final boolean recognized;
		public final int replaceStart;
		public final int replaceLength;
		public final List<Candidate> items;
		public final String note;

		Result(boolean recognized, int replaceStart, int replaceLength, List<Candidate> items, String note) {
			this.recognized = recognized;
			this.replaceStart = replaceStart;
			this.replaceLength = replaceLength;
			this.items = items;
			this.note = note;
		}

		public List<String> texts() {
			List<String> r = new ArrayList<>();
			for (Candidate c : items) {
				r.add(c.text);
			}
			return r;
		}
	}

	private static final int MAX_ITEMS = 400;

	private final SchemaSource schemas;

	public CompletionEngine(SchemaSource schemas) {
		this.schemas = schemas == null ? SchemaSource.NONE : schemas;
	}

	private static boolean identPart(char c) {
		return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || (c >= '0' && c <= '9') || c == '-';
	}

	// r[impl editor.json]
	private Result computeJson(String text, int offset, File currentFile) {
		JsonCompletionHelper.Context jctx = JsonCompletionHelper.analyze(text, offset);
		if (jctx.mode == JsonCompletionHelper.Mode.NONE) {
			return none(false, offset, null);
		}
		if (jctx.mode == JsonCompletionHelper.Mode.ROOT_KEY) {
			String prefix = text.substring(jctx.prefixStart, offset);
			String lp = prefix.toLowerCase(java.util.Locale.ROOT);
			List<Candidate> items = new ArrayList<>();
			for (String kw : JsonCompletionHelper.ROOT_BLOCKS) {
				if (kw.startsWith(lp)) {
					items.add(new Candidate(kw, "top-level block", Kind.KEYWORD));
				}
			}
			return new Result(true, jctx.prefixStart, offset - jctx.prefixStart, items, null);
		}
		String synth = "locals { _ = " + jctx.exprText;
		int synthOffset = synth.length();
		Result inner = compute(synth, synthOffset, currentFile == null ? null : new File(currentFile.getParentFile(), "_json_virtual.tf"));
		int delta = offset - synthOffset;
		int mappedStart = Math.max(jctx.prefixStart, inner.replaceStart + delta);
		return new Result(inner.recognized, mappedStart, inner.replaceLength, inner.items, inner.note);
	}

	private static Result none(boolean recognized, int off, String note) {
		return new Result(recognized, off, 0, new ArrayList<>(), note);
	}

	/**
	 * @param text         the whole text of the open file
	 * @param offset       the cursor offset
	 * @param currentFile  the open file on disk (gives the project folder); may be null
	 */
	// r[impl assist.var-names] r[impl assist.code-only]
	public Result compute(String text, int offset, File currentFile) {
		if (text == null) {
			return none(false, 0, null);
		}
		offset = Math.max(0, Math.min(offset, text.length()));
		if (JsonCompletionHelper.isJsonConfigFile(currentFile)) {
			return computeJson(text, offset, currentFile);
		}
		HclLexer lx = HclLexer.scan(text, offset, null);
		if (!lx.inCode()) {
			return none(false, offset, null);
		}
		// the word in front of the cursor
		int ps = offset;
		while (ps > 0 && identPart(text.charAt(ps - 1))) {
			ps--;
		}
		String prefix = text.substring(ps, offset);
		List<String> segs = new ArrayList<>();
		int pos = ps;
		while (pos > 0 && text.charAt(pos - 1) == '.') {
			pos--; // at the dot
			int guard = 0;
			while (pos > 0 && (text.charAt(pos - 1) == ']') && guard++ < 6) {
				int open = text.lastIndexOf('[', pos - 1);
				if (open < 0 || pos - open > 200 || text.substring(open, pos).indexOf('\n') >= 0) {
					return none(true, ps, null);
				}
				pos = open;
			}
			int e = pos;
			while (pos > 0 && identPart(text.charAt(pos - 1))) {
				pos--;
			}
			if (pos == e) {
				return none(true, ps, null); // the chain starts at something that is not a name, like ) or "
			}
			segs.add(0, text.substring(pos, e));
		}
		if (!segs.isEmpty()) {
			char f = segs.get(0).charAt(0);
			if (f >= '0' && f <= '9') {
				return none(true, ps, null); // a number like 1.5
			}
			if (pos > 0 && (text.charAt(pos - 1) == ')' || text.charAt(pos - 1) == '"')) {
				return none(true, ps, null);
			}
		}

		File folder = currentFile == null ? null : ModuleFolders.configFolderFor(currentFile);
		ProjectSymbols project = ProjectSymbols.load(folder, currentFile, text);
		Ctx cx = new Ctx(project, lx, folder, prefix, ps, offset);

		if (segs.isEmpty()) {
			if (!lx.exprPosition()) {
				return none(false, ps, null); // an argument or block name is typed here
			}
			bare(cx);
			return cx.result();
		}
		String root = segs.get(0);
		int n = segs.size();
		switch (root) {
		case "var":
			if (n == 1) {
				for (FileSymbols.Sym s : project.variables.values()) {
					cx.add(s.name, variableDetail(s), Kind.VARIABLE);
				}
			}
			break;
		case "local":
			if (n == 1) {
				for (FileSymbols.Sym s : project.locals.values()) {
					cx.add(s.name, "local value", Kind.LOCAL);
				}
			}
			break;
		case "module":
			if (n == 1) {
				for (FileSymbols.Sym s : project.modules.values()) {
					cx.add(s.name, s.source.isEmpty() ? "module" : "module, source " + s.source, Kind.MODULE);
				}
			} else if (n == 2) {
				File dir = project.moduleDir(segs.get(1));
				if (dir == null) {
					cx.note = project.modules.containsKey(segs.get(1))
							? "Module outputs not available: the module source is not local. Run tofu init to get them."
							: "No module named " + segs.get(1) + " in this project.";
				} else {
					for (FileSymbols.Sym s : ProjectSymbols.outputsOf(dir).values()) {
						cx.add(s.name, s.description.isEmpty() ? "output" : "output - " + s.description, Kind.OUTPUT);
					}
				}
			}
			break;
		case "data":
			data(cx, segs);
			break;
		case "each":
			if (n == 1) {
				cx.add("key", "the map key or set member of this each.", Kind.ATTRIBUTE);
				cx.add("value", "the map value or set member of this each.", Kind.ATTRIBUTE);
			}
			break;
		case "count":
			if (n == 1) {
				cx.add("index", "the index of this instance", Kind.ATTRIBUTE);
			}
			break;
		case "path":
			if (n == 1) {
				cx.add("module", "folder of this module", Kind.ATTRIBUTE);
				cx.add("root", "folder of the root module", Kind.ATTRIBUTE);
				cx.add("cwd", "the current working folder", Kind.ATTRIBUTE);
			}
			break;
		case "terraform":
			if (n == 1) {
				cx.add("workspace", "the name of the selected workspace", Kind.ATTRIBUTE);
			}
			break;
		case "self": {
			HclLexer.Block encl = enclosingResource(lx);
			if (encl != null) {
				boolean isData = "data".equals(encl.type);
				attributes(cx, isData, encl.labels.get(0), segs.subList(1, n), 0);
			}
			break;
		}
		default:
			resource(cx, segs);
			break;
		}
		return cx.result();
	}

	// ---- helpers ----

	private static String variableDetail(FileSymbols.Sym s) {
		StringBuilder sb = new StringBuilder();
		if (!s.type.isEmpty()) {
			sb.append(s.type);
		}
		if (!s.hasDefault.isEmpty()) {
			sb.append(sb.length() > 0 ? ", " : "").append("has default");
		}
		if (!s.description.isEmpty()) {
			sb.append(sb.length() > 0 ? " - " : "").append(s.description);
		}
		return sb.length() == 0 ? "variable" : sb.toString();
	}

	private static HclLexer.Block enclosingResource(HclLexer lx) {
		HclLexer.Block b = lx.currentBlock();
		while (b != null) {
			if (b.depth == 0 && ("resource".equals(b.type) || "data".equals(b.type)) && b.labels.size() >= 2) {
				return b;
			}
			b = b.parent;
		}
		return null;
	}

	private void bare(Ctx cx) {
		String[] kw = { "var", "local", "module", "data", "each", "count", "path", "terraform" };
		for (String k : kw) {
			cx.add(k + ".", "reference to " + k, Kind.KEYWORD);
		}
		if (enclosingResource(cx.lx) != null) {
			cx.add("self.", "attributes of this resource", Kind.KEYWORD);
		}
		for (Map.Entry<String, Map<String, FileSymbols.Sym>> e : cx.project.resources.entrySet()) {
			cx.add(e.getKey() + ".", "resource type, " + e.getValue().size() + " in this project", Kind.TYPE);
		}
		if (cx.prefix.length() >= 2) {
			SchemaSource.Result sr = schemaFor(cx);
			if (sr.schema != null) {
				for (String t : sr.schema.resources.keySet()) {
					if (!cx.project.resources.containsKey(t)) {
						cx.add(t + ".", "resource type", Kind.TYPE);
					}
				}
			}
		}
	}

	private SchemaSource.Result schemaFor(Ctx cx) {
		if (cx.schemaResult == null) {
			cx.schemaResult = schemas.get(cx.folder);
		}
		return cx.schemaResult;
	}

	private void data(Ctx cx, List<String> segs) {
		int n = segs.size();
		if (n == 1) {
			Map<String, String> types = new LinkedHashMap<>();
			for (Map.Entry<String, Map<String, FileSymbols.Sym>> e : cx.project.data.entrySet()) {
				types.put(e.getKey(), "data source type, " + e.getValue().size() + " in this project");
			}
			SchemaSource.Result sr = schemaFor(cx);
			if (sr.schema != null) {
				for (String t : sr.schema.dataSources.keySet()) {
					types.putIfAbsent(t, "data source type");
				}
			} else {
				cx.note = sr.message;
			}
			for (Map.Entry<String, String> e : types.entrySet()) {
				cx.add(e.getKey() + ".", e.getValue(), Kind.TYPE);
			}
		} else if (n == 2) {
			Map<String, FileSymbols.Sym> names = cx.project.data.get(segs.get(1));
			if (names != null) {
				for (FileSymbols.Sym s : names.values()) {
					cx.add(s.name, "data." + segs.get(1), Kind.NAME);
				}
			}
		} else {
			attributes(cx, true, segs.get(1), segs.subList(3 > n ? n : 3, n), 0);
		}
	}

	private void resource(Ctx cx, List<String> segs) {
		String type = segs.get(0);
		int n = segs.size();
		boolean known = cx.project.resources.containsKey(type);
		if (!known) {
			SchemaSource.Result sr = schemaFor(cx);
			known = sr.schema != null && sr.schema.resource(type) != null;
			if (!known) {
				return; // not a resource type: maybe a loop variable
			}
		}
		if (n == 1) {
			Map<String, FileSymbols.Sym> names = cx.project.resources.get(type);
			if (names != null) {
				for (FileSymbols.Sym s : names.values()) {
					cx.add(s.name, type, Kind.NAME);
				}
			}
		} else {
			attributes(cx, false, type, segs.subList(2, n), 0);
		}
	}

	/** Attributes of resource or data source of the given type, after the nested path in rest. */
	private void attributes(Ctx cx, boolean isData, String type, List<String> rest, int unused) {
		SchemaSource.Result sr = schemaFor(cx);
		Schema.Block block = null;
		if (sr.schema != null) {
			block = isData ? sr.schema.dataSource(type) : sr.schema.resource(type);
		}
		if (block != null) {
			Schema.Block cur = block;
			for (String seg : rest) {
				Schema.Attr a = cur.attrs.get(seg);
				if (a != null && a.objectAttrs != null) {
					cur = a.objectAttrs;
					continue;
				}
				Schema.Nested nb = cur.blocks.get(seg);
				if (nb != null) {
					cur = nb.block;
					continue;
				}
				return; // a path that the schema does not know
			}
			for (Schema.Attr a : cur.attrs.values()) {
				String fl = a.flags();
				StringBuilder d = new StringBuilder(a.type);
				if (!fl.isEmpty()) {
					d.append(d.length() > 0 ? ", " : "").append(fl);
				}
				if (!a.description.isEmpty()) {
					d.append(d.length() > 0 ? " - " : "").append(a.description);
				}
				cx.add(a.name, d.toString(), Kind.ATTRIBUTE);
			}
			for (Schema.Nested nb : cur.blocks.values()) {
				cx.add(nb.name, "nested block (" + nb.nesting + ")", Kind.BLOCK);
			}
			if (rest.isEmpty() && !cur.attrs.containsKey("id")) {
				cx.add("id", "the id of the resource", Kind.ATTRIBUTE);
			}
			return;
		}
		// no schema: use what the project already says
		cx.note = sr.message;
		if (!rest.isEmpty()) {
			return;
		}
		Collection<String> used = (isData ? cx.project.usedDataAttrs : cx.project.usedResourceAttrs).get(type);
		for (String a : cx.project.argNamesOf(isData, type)) {
			cx.add(a, "set in this project", Kind.ATTRIBUTE);
		}
		if (used != null) {
			for (String a : used) {
				cx.add(a, "used in this project", Kind.ATTRIBUTE);
			}
		}
		cx.add("id", "the id of the resource", Kind.ATTRIBUTE);
	}

	// ---- per call state ----

	private static final class Ctx {
		final ProjectSymbols project;
		final HclLexer lx;
		final File folder;
		final String prefix;
		final int start;
		final int offset;
		String note;
		SchemaSource.Result schemaResult;
		final Map<String, Candidate> out = new LinkedHashMap<>();
		private final String lower;

		Ctx(ProjectSymbols project, HclLexer lx, File folder, String prefix, int start, int offset) {
			this.project = project;
			this.lx = lx;
			this.folder = folder;
			this.prefix = prefix;
			this.start = start;
			this.offset = offset;
			this.lower = prefix.toLowerCase(Locale.ROOT);
		}

		void add(String text, String detail, Kind kind) {
			if (out.size() >= MAX_ITEMS) {
				return;
			}
			if (!text.toLowerCase(Locale.ROOT).startsWith(lower)) {
				return;
			}
			out.putIfAbsent(text, new Candidate(text, detail, kind));
		}

		Result result() {
			List<Candidate> items = new ArrayList<>(out.values());
			items.sort((a, b) -> a.text.compareToIgnoreCase(b.text));
			return new Result(true, start, prefix.length(), items, note);
		}
	}
}
