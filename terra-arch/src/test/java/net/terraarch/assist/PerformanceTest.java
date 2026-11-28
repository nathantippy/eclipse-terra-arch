package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

class PerformanceTest {

	@Test
	void completionIsFastOnALargeProject() throws IOException {
		ProjectFixture f = new ProjectFixture();
		for (int file = 0; file < 20; file++) {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < 100; i++) {
				sb.append("resource \"aws_s3_bucket\" \"b").append(file).append('_').append(i).append("\" {\n  bucket = \"x\"\n  tags = { a = var.region }\n  versioning {\n    enabled = true\n  }\n}\n");
				sb.append("variable \"v").append(file).append('_').append(i).append("\" {\n  type = string\n  description = \"d\"\n}\n");
			}
			f.write("big" + file + ".tf", sb.toString());
		}
		Schema s = SchemaJson.parse(new StringReader(CompletionEngineTest.SCHEMA_JSON));
		CompletionEngine e = new CompletionEngine(x -> new SchemaSource.Result(SchemaSource.State.READY, s, "ok"));
		StringBuilder cur = new StringBuilder();
		for (int i = 0; i < 400; i++) {
			cur.append("resource \"aws_instance\" \"i").append(i).append("\" {\n  ami = \"a\"\n  x = var.region\n}\n");
		}
		String text = cur + "y = aws_s3_bucket.b3_4.";
		List<Long> times = new ArrayList<>();
		for (int i = 0; i < 60; i++) {
			long t0 = System.nanoTime();
			CompletionEngine.Result r = e.compute(text, text.length(), f.file("current.tf"));
			times.add((System.nanoTime() - t0) / 1000);
			assertTrue(r.items.size() >= 3);
		}
		String text2 = cur + "y = var.";
		for (int i = 0; i < 60; i++) {
			long t0 = System.nanoTime();
			CompletionEngine.Result r = e.compute(text2, text2.length(), f.file("current.tf"));
			times.add((System.nanoTime() - t0) / 1000);
			assertTrue(r.items.size() >= 100);
		}
		Collections.sort(times);
		long median = times.get(times.size() / 2);
		long p95 = times.get((int) (times.size() * 0.95));
		long max = times.get(times.size() - 1);
		System.out.println("PERF 2000 resources + 2000 variables, 60 KB open file: median " + median + " us, p95 " + p95 + " us, max " + max + " us");
		assertTrue(p95 < 50_000, "p95 under 50 ms but was " + p95 + " us");
	}
}
