/*
 * Headless bench for parse and index hot paths.
 * Modes: baseline, parse, index.
 * Parse calls ParseBuffer.tokenizeDocument on each .tf file under the input.
 * Index calls StructureDataModuleManager.indexModuleFolder on one folder,
 * or on each child folder that holds a .tf file when the input has none.
 * This class is a tool. It is not plugin product code.
 */
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.javanut.terraform.parse.ParseBuffer;
import com.javanut.terraform.parse.ParseState;
import com.javanut.terraform.structure.StructureDataModule;
import com.javanut.terraform.structure.StructureDataModuleManager;

public final class BenchParseIndex {

	private BenchParseIndex() {
	}

	public static void main(String[] args) throws Exception {
		if (args.length < 1) {
			System.err.println("usage: BenchParseIndex baseline|parse|index [folder] [warmup] [measure]");
			System.exit(2);
		}
		String mode = args[0];
		int warmup = args.length > 2 ? Integer.parseInt(args[2]) : 5;
		int measure = args.length > 3 ? Integer.parseInt(args[3]) : 20;
		MemoryMXBean mem = ManagementFactory.getMemoryMXBean();
		forceGc();
		long heapAfterLoad = usedHeap(mem);
		if ("baseline".equals(mode)) {
			System.out.println("mode=baseline");
			System.out.println("heap_used_after_load_bytes=" + heapAfterLoad);
			System.out.println("heap_peak_used_bytes=" + heapAfterLoad);
			return;
		}
		if (args.length < 2) {
			System.err.println("folder required");
			System.exit(2);
		}
		File root = new File(args[1]).getAbsoluteFile();
		if (!root.isDirectory()) {
			System.err.println("not a folder: " + root);
			System.exit(2);
		}
		List<File> tfFiles = listTfFiles(root);
		List<File> indexFolders = listIndexFolders(root);
		long inputBytes = 0L;
		for (File f : tfFiles) {
			inputBytes += f.length();
		}
		AtomicLong peakHeap = new AtomicLong(heapAfterLoad);
		AtomicBoolean sample = new AtomicBoolean(true);
		Thread sampler = new Thread(() -> {
			while (sample.get()) {
				long used = usedHeap(mem);
				peakHeap.accumulateAndGet(used, Math::max);
				try {
					Thread.sleep(1L);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "heap-sampler");
		sampler.setDaemon(true);
		sampler.start();

		for (int i = 0; i < warmup; i++) {
			runOnce(mode, root, tfFiles, indexFolders);
		}
		forceGc();
		long heapBeforeMeasure = usedHeap(mem);
		peakHeap.set(Math.max(peakHeap.get(), heapBeforeMeasure));

		long wallStart = System.nanoTime();
		long cpuStart = processCpuNanos();
		for (int i = 0; i < measure; i++) {
			runOnce(mode, root, tfFiles, indexFolders);
			peakHeap.accumulateAndGet(usedHeap(mem), Math::max);
		}
		long cpuEnd = processCpuNanos();
		long wallEnd = System.nanoTime();
		sample.set(false);
		sampler.join(1000L);
		peakHeap.accumulateAndGet(usedHeap(mem), Math::max);

		long wallNs = wallEnd - wallStart;
		long cpuNs = cpuEnd >= 0L && cpuStart >= 0L ? cpuEnd - cpuStart : -1L;
		System.out.println("mode=" + mode);
		System.out.println("folder=" + root.getPath());
		System.out.println("tf_files=" + tfFiles.size());
		System.out.println("tf_bytes=" + inputBytes);
		System.out.println("index_folders=" + indexFolders.size());
		System.out.println("warmup=" + warmup);
		System.out.println("measure=" + measure);
		System.out.println("heap_used_after_load_bytes=" + heapAfterLoad);
		System.out.println("heap_used_before_measure_bytes=" + heapBeforeMeasure);
		System.out.println("heap_peak_used_bytes=" + peakHeap.get());
		System.out.println("wall_ns_total=" + wallNs);
		System.out.println("wall_ns_per_op=" + (wallNs / measure));
		System.out.println("cpu_ns_total=" + cpuNs);
		System.out.println("cpu_ns_per_op=" + (cpuNs < 0L ? -1L : cpuNs / measure));
	}

	private static void runOnce(String mode, File root, List<File> tfFiles, List<File> indexFolders)
			throws Exception {
		if ("parse".equals(mode)) {
			ParseBuffer buf = new ParseBuffer();
			for (File f : tfFiles) {
				byte[] data = Files.readAllBytes(f.toPath());
				ParseState state = new ParseState("");
				buf.tokenizeDocument(data, state);
			}
			return;
		}
		if ("index".equals(mode)) {
			for (File folder : indexFolders) {
				StructureDataModuleManager.instance.indexModuleFolder(folder, null, true);
			}
			return;
		}
		throw new IllegalArgumentException("unknown mode " + mode);
	}

	private static List<File> listTfFiles(File root) {
		List<File> out = new ArrayList<File>();
		walkTf(root, out);
		out.sort(Comparator.comparing(File::getAbsolutePath));
		return out;
	}

	private static void walkTf(File dir, List<File> out) {
		File[] kids = dir.listFiles();
		if (kids == null) {
			return;
		}
		Arrays.sort(kids, Comparator.comparing(File::getName));
		for (File kid : kids) {
			if (kid.isDirectory()) {
				walkTf(kid, out);
			} else if (kid.isFile() && kid.getName().endsWith(".tf")) {
				out.add(kid);
			}
		}
	}

	private static List<File> listIndexFolders(File root) {
		List<File> out = new ArrayList<File>();
		if (folderHasTf(root)) {
			out.add(root);
			return out;
		}
		File[] kids = root.listFiles();
		if (kids == null) {
			return out;
		}
		Arrays.sort(kids, Comparator.comparing(File::getName));
		for (File kid : kids) {
			if (kid.isDirectory() && folderHasTf(kid)) {
				out.add(kid);
			}
		}
		return out;
	}

	private static boolean folderHasTf(File dir) {
		File[] kids = dir.listFiles();
		if (kids == null) {
			return false;
		}
		for (File kid : kids) {
			if (kid.isFile() && kid.getName().endsWith(".tf")) {
				return true;
			}
		}
		return false;
	}

	private static long usedHeap(MemoryMXBean mem) {
		MemoryUsage u = mem.getHeapMemoryUsage();
		return u.getUsed();
	}

	private static void forceGc() {
		System.gc();
		try {
			Thread.sleep(20L);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static long processCpuNanos() {
		java.lang.management.OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
		if (os instanceof com.sun.management.OperatingSystemMXBean) {
			return ((com.sun.management.OperatingSystemMXBean) os).getProcessCpuTime();
		}
		return -1L;
	}
}
