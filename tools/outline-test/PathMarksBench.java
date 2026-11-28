import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import com.javanut.terraform.parse.BlockType;
import com.javanut.terraform.structure.StorageCache;
import com.javanut.terraform.structure.StructureDataModule;
import com.javanut.terraform.structure.StructureDataModuleManager;

import net.terraarch.outline.OutlinePathMarks;

/** Times OutlinePathMarks.compute on a large file. usage: PathMarksBench FILE.tf  | PathMarksBench chain N */
public class PathMarksBench {
	public static void main(String[] a) throws Exception {
		File dir = Files.createTempDirectory("ta-outline-bench").toFile();
		File tf = new File(dir, "main.tf");
		byte[] data;
		if (a[0].equals("chain")) {
			int n = Integer.parseInt(a[1]);
			StringBuilder sb = new StringBuilder("variable \"root\" {\n  type = string\n}\n");
			sb.append("locals {\n  c0 = var.root\n}\n");
			for (int i = 1; i < n; i++) {
				sb.append("locals {\n  c").append(i).append(" = local.c").append(i - 1).append("\n}\n");
			}
			for (int i = 0; i < n; i += 5) {
				sb.append("resource \"aws_s3_bucket\" \"b").append(i).append("\" {\n  bucket = local.c").append(i)
				  .append("\n  tags = { A = var.root }\n}\n");
			}
			data = sb.toString().getBytes(StandardCharsets.UTF_8);
		} else {
			data = Files.readAllBytes(new File(a[0]).toPath());
		}
		Files.write(tf.toPath(), data);
		File cacheFile = File.createTempFile("ta-outline-bench", ".dat");
		StorageCache cache = StorageCache.instance(cacheFile);
		StructureDataModule m = StructureDataModuleManager.instance.indexModuleFolder(dir, cache, true);
		m.indexInMemoryData(data, tf, cache);
		System.out.println("file bytes=" + data.length);
		String[][] probes = a[0].equals("chain")
				? new String[][] { { "VARIABLE", "", "root" }, { "LOCALS", "", "c0" }, { "LOCALS", "", "c" + (Integer.parseInt(a[1]) - 1) } }
				: new String[][] { { "VARIABLE", "", "env" }, { "RESOURCE", "aws_instance", "n10" } };
		for (String[] p : probes) {
			OutlinePathMarks.Key k = OutlinePathMarks.Key.of(BlockType.valueOf(p[0]), p[1].getBytes(), p[2].getBytes());
			long best = Long.MAX_VALUE; OutlinePathMarks r = null;
			for (int i = 0; i < 15; i++) {
				r = OutlinePathMarks.compute(m, k, Long.MAX_VALUE);
				if (i >= 3) best = Math.min(best, r.nanosUsed());
			}
			System.out.printf("%s: pathDefs=%d truncated=%s best=%.2f ms first-after-warm=%.2f ms%n", k, r.pathDefinitionCount(), r.isTruncated(), best / 1e6, r.nanosUsed() / 1e6);
		}
	}
}
