/*
 * Loads the provider schema in the background with tofu or terraform.
 * It does not run init, and it does not open state or the backend.
 */
package net.terraarch.assist;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Reads the provider schema with "tofu providers schema -json" (or terraform when tofu is
 * not installed). Rules:
 * <ul>
 * <li>It never runs "init". It runs in a private probe folder (a link to the installed providers, a copy of
 *     the lock file, and a file that requires the locked providers), so it never opens the backend or the
 *     state and needs no credentials or network. If the project has no .terraform folder, it does not run
 *     anything and reports NOT_INITIALIZED.</li>
 * <li>It runs in a background thread. The caller always gets an answer at once.</li>
 * <li>The result is cached in memory and on disk, keyed by the lock file and the
 *     installed providers folder, so a new run happens only after "init" changed them.</li>
 * </ul>
 */
public final class TofuSchemaSource implements SchemaSource {

	private static final class Entry {
		final String fingerprint;
		volatile State state;
		volatile Schema schema;
		volatile String message;
		Entry(String fingerprint, State state, String message) {
			this.fingerprint = fingerprint;
			this.state = state;
			this.message = message;
		}
	}

	private final Map<String, Entry> entries = new ConcurrentHashMap<>();
	private final File cacheDir;
	private final Supplier<String> cliPreference;
	private final ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "TerraArch-schema");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});
	private final long timeoutSeconds;

	/**
	 * @param cacheDir       folder for the on-disk cache, or null for memory only
	 * @param cliPreference  gives the path of the tofu or terraform program from the preferences, or null/empty
	 */
	public TofuSchemaSource(File cacheDir, Supplier<String> cliPreference, long timeoutSeconds) {
		this.cacheDir = cacheDir;
		this.cliPreference = cliPreference;
		this.timeoutSeconds = timeoutSeconds;
	}

	/** Finds the program to run. Order: the preference, then tofu, then terraform, in PATH and common folders. */
	public static File findCli(String preferred) {
		if (preferred != null && !preferred.trim().isEmpty()) {
			File f = new File(preferred.trim());
			return f.isFile() && f.canExecute() ? f : null;
		}
		List<File> dirs = new ArrayList<>();
		String path = System.getenv("PATH");
		if (path != null) {
			for (String p : path.split(File.pathSeparator)) {
				if (!p.isEmpty()) {
					dirs.add(new File(p));
				}
			}
		}
		String home = System.getProperty("user.home");
		if (home != null) {
			dirs.add(new File(home, ".local/bin"));
			dirs.add(new File(home, "bin"));
		}
		dirs.add(new File("/usr/local/bin"));
		dirs.add(new File("/usr/bin"));
		dirs.add(new File("/opt/homebrew/bin"));
		dirs.add(new File("/snap/bin"));
		for (String name : new String[] { "tofu", "terraform" }) {
			for (File d : dirs) {
				File f = new File(d, name);
				if (f.isFile() && f.canExecute()) {
					return f;
				}
			}
		}
		return null;
	}

	private static String fingerprintOf(File folder, File cli) {
		StringBuilder sb = new StringBuilder();
		File lock = new File(folder, ".terraform.lock.hcl");
		sb.append("lock:").append(lock.lastModified()).append(':').append(lock.length());
		File prov = new File(folder, ".terraform/providers");
		sb.append(";prov:").append(prov.lastModified());
		sb.append(";mods:").append(new File(folder, ".terraform/modules/modules.json").lastModified());
		sb.append(";cli:").append(cli.getAbsolutePath()).append(':').append(cli.lastModified());
		return sb.toString();
	}

	@Override
	public Result get(File folder) {
		if (folder == null) {
			return new Result(State.NOT_INITIALIZED, null, "No project folder");
		}
		File tfDir = new File(folder, ".terraform");
		if (!tfDir.isDirectory()) {
			return new Result(State.NOT_INITIALIZED, null,
					"Provider schema not available: the project is not initialized (no .terraform folder). Run tofu init to get attribute names.");
		}
		File cli = findCli(cliPreference == null ? null : cliPreference.get());
		if (cli == null) {
			return new Result(State.NO_CLI, null, "Provider schema not available: tofu or terraform was not found.");
		}
		String key;
		try {
			key = folder.getCanonicalPath();
		} catch (IOException e) {
			key = folder.getAbsolutePath();
		}
		final String fp = fingerprintOf(folder, cli);
		Entry e = entries.get(key);
		if (e != null && e.fingerprint.equals(fp)) {
			return new Result(e.state, e.state == State.READY ? e.schema : null, e.message);
		}
		final Entry fresh = new Entry(fp, State.LOADING, "Loading the provider schema...");
		final String fkey = key;
		synchronized (entries) {
			Entry again = entries.get(fkey);
			if (again != null && again.fingerprint.equals(fp)) {
				return new Result(again.state, again.state == State.READY ? again.schema : null, again.message);
			}
			entries.put(fkey, fresh);
		}
		final File fcli = cli;
		pool.execute(() -> load(fkey, folder, fcli, fresh));
		return new Result(State.LOADING, null, fresh.message);
	}

	/** Starts the load now, so the schema is ready when the user presses Ctrl+Space. */
	public void prefetch(File folder) {
		get(folder);
	}

	/** Waits until the load of this folder ends. For tests. */
	public Result await(File folder, long maxMillis) throws InterruptedException {
		long end = System.currentTimeMillis() + maxMillis;
		Result r = get(folder);
		while (r.state == State.LOADING && System.currentTimeMillis() < end) {
			Thread.sleep(50);
			r = get(folder);
		}
		return r;
	}

	private void load(String key, File folder, File cli, Entry e) {
		try {
			File cacheFile = cacheFile(key, e.fingerprint);
			if (cacheFile != null && cacheFile.isFile()) {
				try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(cacheFile.toPath()), 1 << 16))) {
					e.schema = Schema.read(in);
					e.message = "Provider schema loaded from the cache";
					e.state = State.READY;
					return;
				} catch (IOException ignore) {
					// a bad cache file: read the schema again
				}
			}
			Schema s = runCli(folder, cli);
			if (cacheFile != null) {
				writeCache(cacheFile, s);
			}
			e.schema = s;
			e.message = "Provider schema loaded";
			e.state = State.READY;
		} catch (Throwable t) {
			e.message = "Provider schema not available: " + t.getMessage();
			e.state = State.FAILED;
		}
	}

	private File cacheFile(String key, String fp) {
		if (cacheDir == null) {
			return null;
		}
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] h = md.digest((key + "|" + fp).getBytes(StandardCharsets.UTF_8));
			StringBuilder sb = new StringBuilder("schema-");
			for (int i = 0; i < 12; i++) {
				sb.append(String.format("%02x", h[i]));
			}
			return new File(cacheDir, sb.append(".bin").toString());
		} catch (Exception ex) {
			return null;
		}
	}

	private static void writeCache(File f, Schema s) {
		try {
			f.getParentFile().mkdirs();
			File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
			try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp.toPath()), 1 << 16))) {
				s.write(out);
			}
			Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException ex) {
			// the cache is only an optimization
		}
	}

	/**
	 * Builds (or refreshes) a folder with only what the schema needs: a link to the installed providers, a
	 * copy of the lock file and a file that requires the locked providers. No backend, no modules, no state.
	 * Returns null when the folder cannot be built (for example no link permission); the caller then runs in
	 * the project folder as before.
	 */
	// r[impl assist.schema-probe]
	File probeFolder(File project) {
		try {
			File base = cacheDir != null ? cacheDir : new File(System.getProperty("java.io.tmpdir"), "terraarch-schema-probe");
			File providers = new File(project, ".terraform/providers");
			File lock = new File(project, ".terraform.lock.hcl");
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] h = md.digest(project.getCanonicalPath().getBytes(StandardCharsets.UTF_8));
			StringBuilder sb = new StringBuilder("probe-");
			for (int i = 0; i < 8; i++) {
				sb.append(String.format("%02x", h[i]));
			}
			File work = new File(base, sb.toString());
			File tfDir = new File(work, ".terraform");
			tfDir.mkdirs();
			java.nio.file.Path link = new File(tfDir, "providers").toPath();
			if (!providers.isDirectory()) {
				// nothing installed (only built-in providers): no link, remove an old one
				if (Files.isSymbolicLink(link)) {
					Files.delete(link);
				}
			} else if (Files.isSymbolicLink(link)) {
				java.nio.file.Path target = providers.getCanonicalFile().toPath();
				if (!Files.readSymbolicLink(link).equals(target)) {
					Files.delete(link);
					Files.createSymbolicLink(link, target);
				}
			} else if (!Files.exists(link)) {
				Files.createSymbolicLink(link, providers.getCanonicalFile().toPath());
			} else {
				return null;
			}
			StringBuilder cfg = new StringBuilder("terraform {\n  required_providers {\n");
			cfg.append("    terraform = { source = \"terraform.io/builtin/terraform\" }\n");
			if (lock.isFile()) {
				Files.copy(lock.toPath(), new File(work, ".terraform.lock.hcl").toPath(), StandardCopyOption.REPLACE_EXISTING);
				java.util.Set<String> seen = new java.util.LinkedHashSet<>();
				java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^provider\\s+\"([^\"]+)\"").matcher(new String(Files.readAllBytes(lock.toPath()), StandardCharsets.UTF_8));
				int n = 0;
				while (m.find()) {
					String src = m.group(1);
					if (src.endsWith("/terraform") && src.contains("builtin") || !seen.add(src)) {
						continue;
					}
					String local = src.substring(src.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9]", "-");
					cfg.append("    p").append(n++).append("-").append(local).append(" = { source = \"").append(src).append("\" }\n");
				}
			} else {
				Files.deleteIfExists(new File(work, ".terraform.lock.hcl").toPath());
			}
			cfg.append("  }\n}\n");
			Files.write(new File(work, "probe.tf").toPath(), cfg.toString().getBytes(StandardCharsets.UTF_8));
			return work;
		} catch (Throwable t) {
			return null;
		}
	}

	private Schema runCli(File folder, File cli) throws Exception {
		// Run in a private probe folder, not in the project: in the project the command would also open the
		// backend (for example S3) and read the state, which needs credentials and the network.
		File work = probeFolder(folder);
		ProcessBuilder pb = new ProcessBuilder(cli.getAbsolutePath(), "providers", "schema", "-json");
		pb.directory(work != null ? work : folder);
		pb.environment().put("TF_IN_AUTOMATION", "1");
		pb.environment().put("TF_INPUT", "0");
		pb.environment().put("CHECKPOINT_DISABLE", "1");
		pb.environment().remove("TF_LOG");
		Process p = pb.start();
		p.getOutputStream().close();
		final ByteArrayOutputStream err = new ByteArrayOutputStream();
		Thread drain = new Thread(() -> {
			try (InputStream es = p.getErrorStream()) {
				byte[] b = new byte[4096];
				int n;
				while ((n = es.read(b)) > 0) {
					if (err.size() < 4096) {
						err.write(b, 0, n);
					}
				}
			} catch (IOException ignore) {
				// process ended
			}
		}, "TerraArch-schema-stderr");
		drain.setDaemon(true);
		drain.start();
		Thread killer = new Thread(() -> {
			try {
				if (!p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
					p.destroyForcibly();
				}
			} catch (InterruptedException ignore) {
				p.destroyForcibly();
			}
		}, "TerraArch-schema-timeout");
		killer.setDaemon(true);
		killer.start();
		Schema s;
		try (InputStreamReader r = new InputStreamReader(new BufferedInputStream(p.getInputStream(), 1 << 16), StandardCharsets.UTF_8)) {
			s = SchemaJson.parse(r);
		} catch (IOException ex) {
			p.destroyForcibly();
			p.waitFor(5, TimeUnit.SECONDS);
			drain.join(1000);
			String msg = err.toString(StandardCharsets.UTF_8).trim();
			throw new IOException(msg.isEmpty() ? ex.getMessage() : firstLine(msg));
		}
		int code = p.waitFor();
		drain.join(1000);
		killer.interrupt();
		if (code != 0) {
			String msg = err.toString(StandardCharsets.UTF_8).trim();
			throw new IOException(msg.isEmpty() ? "exit code " + code : firstLine(msg));
		}
		return s;
	}

	private static String firstLine(String s) {
		int n = s.indexOf('\n');
		String l = n > 0 ? s.substring(0, n) : s;
		return l.length() > 160 ? l.substring(0, 160) : l;
	}
}
