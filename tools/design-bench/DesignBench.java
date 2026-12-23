/*
 * Headless budget harness for parse and index hot paths.
 * Why: SystemsDesign Bm needs a measured memory number and a measured
 * processor number for ParseBuffer.tokenizeDocument and module index.
 * This file is not product code.
 */
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.javanut.terraform.parse.ParseBuffer;
import com.javanut.terraform.parse.doc.DocumentTokenMap;
import com.javanut.terraform.parse.doc.ProviderConstraintImpl;
import com.javanut.terraform.structure.ConfigFiles;
import com.javanut.terraform.structure.IndexFromDisk;
import com.javanut.terraform.structure.StructureDataModule;
import com.javanut.terraform.structure.StructureDataModuleManager;

public final class DesignBench {

	private DesignBench() {
	}

	public static void main(String[] args) throws Exception {
		if (args.length < 2) {
			System.err.println("usage: DesignBench parse|index MODULE_DIR [warmupPasses] [timedPasses]");
			System.exit(2);
		}
		String path = args[0];
		File dir = new File(args[1]).getAbsoluteFile();
		int warmup = args.length > 2 ? Integer.parseInt(args[2]) : 20;
		int timed = args.length > 3 ? Integer.parseInt(args[3]) : 50;
		if (!dir.isDirectory()) {
			throw new IllegalArgumentException("not a directory: " + dir);
		}

		File[] indexFiles = ConfigFiles.listIndexFiles(dir);
		Arrays.sort(indexFiles);
		long bytes = 0L;
		for (File f : indexFiles) {
			bytes += f.length();
		}

		MemoryMXBean mem = ManagementFactory.getMemoryMXBean();
		ThreadMXBean threads = ManagementFactory.getThreadMXBean();
		if (threads.isCurrentThreadCpuTimeSupported()) {
			threads.setThreadCpuTimeEnabled(true);
		}

		System.gc();
		Thread.sleep(50);
		long heapBefore = usedHeap(mem);
		long committedBefore = mem.getHeapMemoryUsage().getCommitted();

		AtomicBoolean sample = new AtomicBoolean(true);
		AtomicLong heapPeak = new AtomicLong(heapBefore);
		Thread sampler = new Thread(() -> {
			while (sample.get()) {
				long used = usedHeap(mem);
				heapPeak.accumulateAndGet(used, Math::max);
				try {
					Thread.sleep(1);
				} catch (InterruptedException e) {
					return;
				}
			}
			heapPeak.accumulateAndGet(usedHeap(mem), Math::max);
		}, "heap-sampler");
		sampler.setDaemon(true);
		sampler.start();

		ParseStateHolder parseState = null;
		if ("parse".equals(path)) {
			parseState = prepareParse(dir, indexFiles);
			runParse(parseState, warmup);
		} else if ("index".equals(path)) {
			runIndex(dir, warmup);
		} else {
			throw new IllegalArgumentException("path must be parse or index");
		}

		long wallStart = System.nanoTime();
		long cpuStart = cpuNanos(threads);
		if ("parse".equals(path)) {
			runParse(parseState, timed);
		} else {
			runIndex(dir, timed);
		}
		long cpuEnd = cpuNanos(threads);
		long wallEnd = System.nanoTime();

		sample.set(false);
		sampler.join(1000);
		long heapAfter = usedHeap(mem);
		heapPeak.accumulateAndGet(heapAfter, Math::max);
		MemoryUsage after = mem.getHeapMemoryUsage();

		long wallNs = wallEnd - wallStart;
		long cpuNs = cpuEnd >= 0 && cpuStart >= 0 ? cpuEnd - cpuStart : -1L;
		double wallMsPass = (wallNs / 1_000_000.0) / timed;
		double cpuMsPass = cpuNs < 0 ? -1.0 : (cpuNs / 1_000_000.0) / timed;

		System.out.println("RESULT"
				+ " path=" + path
				+ " dir=" + dir.getPath()
				+ " files=" + indexFiles.length
				+ " bytes=" + bytes
				+ " warmup_passes=" + warmup
				+ " timed_passes=" + timed
				+ " wall_ns_total=" + wallNs
				+ " cpu_ns_total=" + cpuNs
				+ " wall_ms_per_pass=" + wallMsPass
				+ " cpu_ms_per_pass=" + cpuMsPass
				+ " heap_used_before_bytes=" + heapBefore
				+ " heap_committed_before_bytes=" + committedBefore
				+ " heap_used_peak_bytes=" + heapPeak.get()
				+ " heap_used_after_bytes=" + heapAfter
				+ " heap_committed_after_bytes=" + after.getCommitted()
				+ " heap_max_bytes=" + after.getMax());
	}

	private static final class ParseStateHolder {
		final StructureDataModule module;
		final ProviderConstraintImpl pci;
		final ParseBuffer buffer;
		final List<byte[]> docs;

		ParseStateHolder(StructureDataModule module, ProviderConstraintImpl pci, ParseBuffer buffer, List<byte[]> docs) {
			this.module = module;
			this.pci = pci;
			this.buffer = buffer;
			this.docs = docs;
		}
	}

	private static ParseStateHolder prepareParse(File dir, File[] files) throws Exception {
		StructureDataModule module = new StructureDataModule(0, dir);
		IndexFromDisk.indexModule(module, null);
		ProviderConstraintImpl pci = new ProviderConstraintImpl(null);
		ParseBuffer buffer = new ParseBuffer();
		List<byte[]> docs = new ArrayList<byte[]>();
		for (File f : files) {
			docs.add(Files.readAllBytes(f.toPath()));
		}
		return new ParseStateHolder(module, pci, buffer, docs);
	}

	private static void runParse(ParseStateHolder state, int passes) {
		for (int p = 0; p < passes; p++) {
			for (byte[] data : state.docs) {
				DocumentTokenMap tokenMap = new DocumentTokenMap(state.module, false, state.pci);
				state.buffer.tokenizeDocument(data, tokenMap);
			}
		}
	}

	private static void runIndex(File dir, int passes) {
		for (int p = 0; p < passes; p++) {
			StructureDataModuleManager.instance.indexModuleFolder(dir, null, true);
		}
	}

	private static long usedHeap(MemoryMXBean mem) {
		return mem.getHeapMemoryUsage().getUsed();
	}

	private static long cpuNanos(ThreadMXBean threads) {
		if (!threads.isCurrentThreadCpuTimeSupported()) {
			return -1L;
		}
		return threads.getCurrentThreadCpuTime();
	}
}
