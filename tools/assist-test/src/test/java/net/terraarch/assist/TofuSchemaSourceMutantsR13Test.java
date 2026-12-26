package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Second-pass checks for TofuSchemaSource mutants that the first tests left alive.
 * Search tests plant programs named tofu or terraform. Load tests use a stand-in
 * program and assert the exact state, message, and thread outcome.
 */
class TofuSchemaSourceMutantsR13Test {

	private static final String LOADING = "Loading the provider schema...";
	private static final String READY = "Provider schema loaded";
	private static final String FAILED = "Provider schema not available: ";

	@Test
	@Timeout(10)
	void findCliUsesPathSkipsADirectoryAndANonExecutableFileAndPrefersTofu() throws Exception {
		withFindCliLock(() -> {
			List<File> dirs = writablePathDirsOutsideHomeFallbacks();
			assertTrue(dirs.size() >= 3, "need three writable PATH folders that home fallbacks do not repeat");
			File dirTofu = dirs.get(0);
			File nonExecDir = dirs.get(1);
			File exeDir = dirs.get(2);
			File terraformDir = dirs.get(0);

			File asDir = new File(dirTofu, "tofu");
			File nonExec = new File(nonExecDir, "tofu");
			File tofu = new File(exeDir, "tofu");
			File terraform = new File(terraformDir, "terraform");
			assertFalse(asDir.exists());
			assertFalse(nonExec.exists());
			assertFalse(tofu.exists());
			assertFalse(terraform.exists());

			List<File> planted = new ArrayList<>();
			try {
				assertTrue(asDir.mkdir());
				planted.add(asDir);
				Files.writeString(nonExec.toPath(), "#!/bin/sh\nexit 0\n");
				assertTrue(nonExec.setExecutable(false));
				assertFalse(nonExec.canExecute());
				planted.add(nonExec);
				writeExecutable(tofu, "#!/bin/sh\nexit 0\n");
				planted.add(tofu);
				writeExecutable(terraform, "#!/bin/sh\nexit 0\n");
				planted.add(terraform);

				File found = TofuSchemaSource.findCli(null);
				assertNotNull(found);
				assertEquals(tofu.getAbsolutePath(), found.getAbsolutePath());
				assertTrue(found.isFile());
				assertTrue(found.canExecute());
				assertEquals("tofu", found.getName());

				File fromEmpty = TofuSchemaSource.findCli("");
				assertEquals(tofu.getAbsolutePath(), fromEmpty.getAbsolutePath());
				File fromSpaces = TofuSchemaSource.findCli("  \t");
				assertEquals(tofu.getAbsolutePath(), fromSpaces.getAbsolutePath());
			} finally {
				deletePlanted(planted);
			}
			return null;
		});
	}

	@Test
	@Timeout(10)
	void findCliUsesHomeLocalBinWhenPathHasNoProgram() throws Exception {
		withFindCliLock(() -> {
			assertNull(firstPathProgram("tofu"));
			assertNull(firstPathProgram("terraform"));

			String oldHome = System.getProperty("user.home");
			File home = dir("ta-r13b-home");
			File localBin = new File(home, ".local/bin");
			File userBin = new File(home, "bin");
			assertTrue(localBin.mkdirs());
			assertTrue(userBin.mkdirs());
			File tofu = new File(localBin, "tofu");
			File terraform = new File(userBin, "terraform");
			writeExecutable(tofu, "#!/bin/sh\nexit 0\n");
			writeExecutable(terraform, "#!/bin/sh\nexit 0\n");
			try {
				System.setProperty("user.home", home.getAbsolutePath());
				File found = TofuSchemaSource.findCli(null);
				assertNotNull(found);
				assertEquals(tofu.getAbsolutePath(), found.getAbsolutePath());
				assertEquals("tofu", found.getName());
				assertTrue(found.isFile());
				assertTrue(found.canExecute());
			} finally {
				System.setProperty("user.home", oldHome);
			}
			return null;
		});
	}

	@Test
	@Timeout(10)
	void findCliUsesHomeBinTerraformWhenTofuIsAbsent() throws Exception {
		withFindCliLock(() -> {
			assertNull(firstPathProgram("tofu"));
			assertNull(firstPathProgram("terraform"));

			String oldHome = System.getProperty("user.home");
			File home = dir("ta-r13b-home-tf");
			File userBin = new File(home, "bin");
			assertTrue(userBin.mkdirs());
			File terraform = new File(userBin, "terraform");
			writeExecutable(terraform, "#!/bin/sh\nexit 0\n");
			try {
				System.setProperty("user.home", home.getAbsolutePath());
				File found = TofuSchemaSource.findCli(null);
				assertNotNull(found);
				assertEquals(terraform.getAbsolutePath(), found.getAbsolutePath());
				assertEquals("terraform", found.getName());
			} finally {
				System.setProperty("user.home", oldHome);
			}
			return null;
		});
	}

	@Test
	@Timeout(10)
	void schemaWorkerStartedFromANonDaemonThreadIsDaemonAndMinPriority() throws Exception {
		File cli = script("ta-r13b-ok", "#!/bin/sh\nprintf '%s' '{\"provider_schemas\":{}}'\n");
		File cache = dir("ta-r13b-cache-daemon");
		File project = dir("ta-r13b-proj-daemon");
		new File(project, ".terraform").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);

		java.util.Set<Thread> before = Thread.getAllStackTraces().keySet();
		AtomicReference<SchemaSource.Result> got = new AtomicReference<>();
		Thread caller = new Thread(() -> got.set(src.get(project)), "ta-r13b-caller");
		assertFalse(caller.isDaemon());
		caller.start();
		caller.join();
		assertNotNull(got.get());
		assertEquals(SchemaSource.State.LOADING, got.get().state);
		assertEquals(LOADING, got.get().message);
		assertNull(got.get().schema);

		Thread worker = waitForNewThread("TerraArch-schema", before, 2000);
		assertNotNull(worker);
		assertTrue(worker.isDaemon());
		assertEquals(Thread.MIN_PRIORITY, worker.getPriority());

		SchemaSource.Result ready = src.await(project, 5000);
		assertEquals(SchemaSource.State.READY, ready.state);
		assertEquals(READY, ready.message);
		assertEquals(0, ready.schema.resources.size());
	}

	@Test
	@Timeout(10)
	void concurrentGetCallsReturnTheSameLoadingEntry() throws Exception {
		File cli = script("ta-r13b-slow", "#!/bin/sh\nsleep 0.8\nprintf '%s' '{\"provider_schemas\":{}}'\n");
		File cache = dir("ta-r13b-conc-cache");
		File project = dir("ta-r13b-conc-proj");
		new File(project, ".terraform").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);

		int n = 24;
		CyclicBarrier start = new CyclicBarrier(n);
		@SuppressWarnings("unchecked")
		AtomicReference<SchemaSource.Result>[] results = new AtomicReference[n];
		Thread[] threads = new Thread[n];
		for (int i = 0; i < n; i++) {
			results[i] = new AtomicReference<>();
			final int idx = i;
			threads[i] = new Thread(() -> {
				try {
					start.await();
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
				results[idx].set(src.get(project));
			}, "ta-r13b-get-" + i);
			threads[i].start();
		}
		for (Thread t : threads) {
			t.join();
		}
		for (int i = 0; i < n; i++) {
			SchemaSource.Result r = results[i].get();
			assertNotNull(r);
			assertEquals(SchemaSource.State.LOADING, r.state);
			assertNull(r.schema);
			assertEquals(LOADING, r.message);
		}

		SchemaSource.Result ready = src.await(project, 5000);
		assertEquals(SchemaSource.State.READY, ready.state);
		assertEquals(READY, ready.message);
		assertEquals(0, ready.schema.providers.size());

		SchemaSource.Result again = src.get(project);
		assertEquals(SchemaSource.State.READY, again.state);
		assertEquals(READY, again.message);
		assertEquals(0, again.schema.resources.size());
	}

	@Test
	@Timeout(10)
	void awaitThrowsInterruptedExceptionWhileTheLoadIsStillRunning() throws Exception {
		File cli = script("ta-r13b-block", "#!/bin/sh\nsleep 4\nprintf '%s' '{\"provider_schemas\":{}}'\n");
		File cache = dir("ta-r13b-int-cache");
		File project = dir("ta-r13b-int-proj");
		new File(project, ".terraform").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 8);

		CountDownLatch inAwait = new CountDownLatch(1);
		AtomicReference<Throwable> thrown = new AtomicReference<>();
		Thread waiter = new Thread(() -> {
			try {
				inAwait.countDown();
				src.await(project, 6000);
			} catch (Throwable t) {
				thrown.set(t);
			}
		}, "ta-r13b-await");
		waiter.start();
		inAwait.await();
		Thread.sleep(150);
		waiter.interrupt();
		waiter.join(2000);
		assertFalse(waiter.isAlive());
		assertNotNull(thrown.get());
		assertEquals(InterruptedException.class, thrown.get().getClass());
	}

	@Test
	@Timeout(10)
	void timeoutThreadStopsAfterASuccessfulStandInLoad() throws Exception {
		File cli = script("ta-r13b-fast", "#!/bin/sh\nsleep 0.4\nprintf '%s' '{\"provider_schemas\":{}}'\n");
		File cache = dir("ta-r13b-to-cache");
		File project = dir("ta-r13b-to-proj");
		new File(project, ".terraform").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 30);

		java.util.Set<Thread> before = Thread.getAllStackTraces().keySet();
		SchemaSource.Result loading = src.get(project);
		assertEquals(SchemaSource.State.LOADING, loading.state);
		assertEquals(LOADING, loading.message);

		Thread killer = waitForNewThread("TerraArch-schema-timeout", before, 2000);
		assertNotNull(killer);
		assertTrue(killer.isDaemon());
		Thread drain = waitForNewThread("TerraArch-schema-stderr", before, 2000);
		assertNotNull(drain);
		assertTrue(drain.isDaemon());

		SchemaSource.Result ready = src.await(project, 5000);
		assertEquals(SchemaSource.State.READY, ready.state);
		assertEquals(READY, ready.message);

		long deadline = System.currentTimeMillis() + 2000;
		while (killer.isAlive() && System.currentTimeMillis() < deadline) {
			Thread.sleep(20);
		}
		assertFalse(killer.isAlive());
	}

	@Test
	@Timeout(10)
	void firstLineKeepsASingleCharacterAndA159CharacterError() throws Exception {
		File one = script("ta-r13b-one", "#!/bin/sh\nprintf '%s\\n' 'X' 'Y' >&2\nexit 1\n");
		assertEquals(FAILED + "X", failure(one));

		File under = script("ta-r13b-159", "#!/bin/sh\nprintf '%s' '" + "U".repeat(159) + "' >&2\nexit 1\n");
		assertEquals(FAILED + "U".repeat(159), failure(under));

		File mid = script("ta-r13b-mid", "#!/bin/sh\nprintf '%s\\n' 'AB' 'CD' >&2\nexit 1\n");
		assertEquals(FAILED + "AB", failure(mid));
	}

	private static String failure(File cli) throws Exception {
		File cache = dir("ta-r13b-fail");
		File project = dir("ta-r13b-fail-proj");
		new File(project, ".terraform").mkdirs();
		TofuSchemaSource src = new TofuSchemaSource(cache, () -> cli.getAbsolutePath(), 5);
		SchemaSource.Result r = src.await(project, 5000);
		assertEquals(SchemaSource.State.FAILED, r.state);
		assertNull(r.schema);
		return r.message;
	}

	private static Thread waitForNewThread(String name, java.util.Set<Thread> before, long maxMillis)
			throws InterruptedException {
		long end = System.currentTimeMillis() + maxMillis;
		while (System.currentTimeMillis() < end) {
			for (Thread t : Thread.getAllStackTraces().keySet()) {
				if (name.equals(t.getName()) && !before.contains(t)) {
					return t;
				}
			}
			Thread.sleep(20);
		}
		return null;
	}

	private static List<File> writablePathDirsOutsideHomeFallbacks() {
		String path = System.getenv("PATH");
		assertNotNull(path);
		String home = System.getProperty("user.home");
		assertNotNull(home);
		File homeLocal = new File(home, ".local/bin");
		File homeBin = new File(home, "bin");
		List<File> out = new ArrayList<>();
		for (String p : path.split(File.pathSeparator)) {
			if (p.isEmpty()) {
				continue;
			}
			File d = new File(p);
			if (!d.isDirectory() || !d.canWrite()) {
				continue;
			}
			if (sameFile(d, homeLocal) || sameFile(d, homeBin)) {
				continue;
			}
			if (sameFile(d, new File("/usr/local/bin")) || sameFile(d, new File("/usr/bin"))
					|| sameFile(d, new File("/opt/homebrew/bin")) || sameFile(d, new File("/snap/bin"))) {
				continue;
			}
			if (!containsSame(out, d)) {
				out.add(d);
			}
		}
		return out;
	}

	private static File firstPathProgram(String name) {
		String path = System.getenv("PATH");
		assertNotNull(path);
		for (String p : path.split(File.pathSeparator)) {
			if (p.isEmpty()) {
				continue;
			}
			File f = new File(p, name);
			if (f.isFile()) {
				return f;
			}
		}
		return null;
	}

	private static boolean sameFile(File a, File b) {
		try {
			return a.getCanonicalFile().equals(b.getCanonicalFile());
		} catch (IOException e) {
			return a.getAbsoluteFile().equals(b.getAbsoluteFile());
		}
	}

	private static boolean containsSame(List<File> dirs, File d) {
		for (File x : dirs) {
			if (sameFile(x, d)) {
				return true;
			}
		}
		return false;
	}

	private static void deletePlanted(List<File> planted) {
		for (int i = planted.size() - 1; i >= 0; i--) {
			File f = planted.get(i);
			if (f.isDirectory()) {
				f.delete();
			} else {
				f.delete();
			}
		}
	}

	private static <T> T withFindCliLock(LockBody<T> body) throws Exception {
		Path lockPath = Path.of(System.getProperty("java.io.tmpdir"), "ta-r13-tofu-findcli.lock");
		try (FileChannel ch = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
				FileLock lock = ch.lock()) {
			return body.run();
		}
	}

	private interface LockBody<T> {
		T run() throws Exception;
	}

	private static File dir(String name) throws IOException {
		File d = Files.createTempDirectory(name).toFile();
		d.deleteOnExit();
		return d;
	}

	private static File script(String name, String text) throws IOException {
		File f = File.createTempFile(name, ".sh");
		f.deleteOnExit();
		Files.writeString(f.toPath(), text);
		assertTrue(f.setExecutable(true));
		return f;
	}

	private static void writeExecutable(File f, String text) throws IOException {
		Files.writeString(f.toPath(), text);
		assertTrue(f.setExecutable(true));
		assertTrue(f.canExecute());
		f.deleteOnExit();
	}
}
