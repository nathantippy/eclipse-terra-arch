/*
 * Merges the names of every Terraform file in one module folder.
 * The open file is taken from memory so unsaved edits are included.
 */
package net.terraarch.assist;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * All names of one project folder (one Terraform module is one folder). It merges every
 * .tf and .tofu file of the folder. The text of the open file is given in memory, so
 * edits that are not saved yet are used. Other files are read from disk and cached by
 * their time stamp and size.
 */
public final class ProjectSymbols {

	private static final class Cached {
		final long modified;
		final long length;
		final FileSymbols symbols;
		Cached(long modified, long length, FileSymbols symbols) {
			this.modified = modified;
			this.length = length;
			this.symbols = symbols;
		}
	}

	private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();

	public final File folder;
	public final List<FileSymbols> files = new ArrayList<>();

	public final Map<String, FileSymbols.Sym> variables = new LinkedHashMap<>();
	public final Map<String, FileSymbols.Sym> locals = new LinkedHashMap<>();
	public final Map<String, FileSymbols.Sym> outputs = new LinkedHashMap<>();
	public final Map<String, FileSymbols.Sym> modules = new LinkedHashMap<>();
	public final Map<String, Map<String, FileSymbols.Sym>> resources = new LinkedHashMap<>();
	public final Map<String, Map<String, FileSymbols.Sym>> data = new LinkedHashMap<>();
	public final Map<String, Set<String>> usedResourceAttrs = new LinkedHashMap<>();
	public final Map<String, Set<String>> usedDataAttrs = new LinkedHashMap<>();

	private ProjectSymbols(File folder) {
		this.folder = folder;
	}

	public static boolean isTerraformFile(String name) {
		if (name.equals("override.tf") || name.endsWith("_override.tf")
				|| name.equals("override.tofu") || name.endsWith("_override.tofu")
				|| name.equals("override.tf.json") || name.endsWith("_override.tf.json")
				|| name.equals("override.tofu.json") || name.endsWith("_override.tofu.json")) {
			return false;
		}
		return name.endsWith(".tf") || name.endsWith(".tofu") || name.endsWith(".tf.json") || name.endsWith(".tofu.json");
	}

	/**
	 * @param folder       the project folder
	 * @param currentFile  the open file (may be null)
	 * @param currentText  the live text of the open file (used instead of the disk copy)
	 */
	public static ProjectSymbols load(File folder, File currentFile, String currentText) {
		ProjectSymbols ps = new ProjectSymbols(folder);
		String currentPath = currentFile == null ? null : currentFile.getAbsolutePath();
		boolean currentSeen = false;
		File[] list = folder == null ? null : folder.listFiles();
		if (list != null) {
			Arrays.sort(list);
			for (File f : list) {
				if (!f.isFile() || !isTerraformFile(f.getName()) || isHiddenByTofuTwin(f)) {
					continue;
				}
				if (currentText != null && f.getAbsolutePath().equals(currentPath)) {
					currentSeen = true;
					ps.add(scanFile(f.getName(), currentText));
				} else {
					FileSymbols fs = cached(f);
					if (fs != null) {
						ps.add(fs);
					}
				}
			}
		}
		if (currentText != null && !currentSeen) {
			ps.add(scanFile(currentFile == null ? "" : currentFile.getName(), currentText)); // a new file that is not saved yet
		}
		return ps;
	}

	private static boolean isJsonFile(String name) {
		return name != null && (name.endsWith(".tf.json") || name.endsWith(".tofu.json"));
	}

	private static boolean isHiddenByTofuTwin(File f) {
		String name = f.getName();
		File parent = f.getParentFile();
		if (parent == null) {
			return false;
		}
		if (name.endsWith(".tf")) {
			return new File(parent, name.substring(0, name.length() - 3) + ".tofu").isFile();
		}
		if (name.endsWith(".tf.json")) {
			return new File(parent, name.substring(0, name.length() - 8) + ".tofu.json").isFile();
		}
		return false;
	}

	// r[impl editor.json]
	private static FileSymbols scanFile(String name, String text) {
		return isJsonFile(name) ? JsonFileSymbols.scan(text) : FileSymbols.scan(text);
	}

	private static FileSymbols cached(File f) {
		String key = f.getAbsolutePath();
		long m = f.lastModified();
		long l = f.length();
		Cached c = CACHE.get(key);
		if (c != null && c.modified == m && c.length == l) {
			return c.symbols;
		}
		try {
			FileSymbols fs = scanFile(f.getName(), new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
			CACHE.put(key, new Cached(m, l, fs));
			return fs;
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private void add(FileSymbols fs) {
		files.add(fs);
		fs.variables.forEach(variables::putIfAbsent);
		fs.locals.forEach(locals::putIfAbsent);
		fs.outputs.forEach(outputs::putIfAbsent);
		fs.modules.forEach(modules::putIfAbsent);
		mergeNested(fs.resources, resources);
		mergeNested(fs.data, data);
		mergeSets(fs.usedResourceAttrs, usedResourceAttrs);
		mergeSets(fs.usedDataAttrs, usedDataAttrs);
	}

	private static void mergeNested(Map<String, Map<String, FileSymbols.Sym>> from, Map<String, Map<String, FileSymbols.Sym>> to) {
		for (Map.Entry<String, Map<String, FileSymbols.Sym>> e : from.entrySet()) {
			Map<String, FileSymbols.Sym> dst = to.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>());
			e.getValue().forEach(dst::putIfAbsent);
		}
	}

	private static void mergeSets(Map<String, Set<String>> from, Map<String, Set<String>> to) {
		for (Map.Entry<String, Set<String>> e : from.entrySet()) {
			to.computeIfAbsent(e.getKey(), k -> new LinkedHashSet<>()).addAll(e.getValue());
		}
	}

	/** Argument and block names that the project sets in blocks of this resource or data type. */
	public Set<String> argNamesOf(boolean isData, String type) {
		Set<String> r = new LinkedHashSet<>();
		Map<String, FileSymbols.Sym> byName = (isData ? data : resources).get(type);
		if (byName != null) {
			for (FileSymbols.Sym s : byName.values()) {
				r.addAll(s.argNames);
			}
		}
		return r;
	}

	/**
	 * The folder of a module call: the folder from .terraform/modules/modules.json when the
	 * project was initialized, else a local path in the source argument. Null when unknown.
	 */
	public File moduleDir(String moduleName) {
		File mj = new File(folder, ".terraform/modules/modules.json");
		if (mj.isFile()) {
			try {
				String json = new String(Files.readAllBytes(mj.toPath()), StandardCharsets.UTF_8);
				Matcher om = Pattern.compile("\\{[^{}]*\\}").matcher(json);
				while (om.find()) {
					String obj = om.group();
					Matcher k = Pattern.compile("\"Key\"\\s*:\\s*\"([^\"]*)\"").matcher(obj);
					Matcher d = Pattern.compile("\"Dir\"\\s*:\\s*\"([^\"]*)\"").matcher(obj);
					if (k.find() && d.find() && k.group(1).equals(moduleName)) {
						File dir = new File(folder, d.group(1));
						if (dir.isDirectory()) {
							return dir;
						}
					}
				}
			} catch (IOException | RuntimeException e) {
				// fall through to the local source
			}
		}
		FileSymbols.Sym m = modules.get(moduleName);
		if (m != null && (m.source.startsWith("./") || m.source.startsWith("../"))) {
			File dir = new File(folder, m.source);
			if (dir.isDirectory()) {
				return dir;
			}
		}
		return null;
	}

	/** The outputs declared in the files of a module folder. */
	public static Map<String, FileSymbols.Sym> outputsOf(File dir) {
		Map<String, FileSymbols.Sym> r = new LinkedHashMap<>();
		if (dir == null) {
			return r;
		}
		File[] list = dir.listFiles();
		if (list == null) {
			return r;
		}
		Arrays.sort(list);
		for (File f : list) {
			if (f.isFile() && isTerraformFile(f.getName())) {
				FileSymbols fs = cached(f);
				if (fs != null) {
					fs.outputs.forEach(r::putIfAbsent);
				}
			}
		}
		return r;
	}
}
