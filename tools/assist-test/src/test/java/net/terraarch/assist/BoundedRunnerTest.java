package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

/** Regression test for the editor hang: work for the UI thread must never make it wait for long. */
// r[verify assist.time-limit]
class BoundedRunnerTest {

	@Test
	void fastWorkReturnsItsResult() {
		BoundedRunner r = new BoundedRunner("t1");
		assertEquals("ok", r.call(() -> "ok", 500, null));
		assertEquals(0, r.fallbacks());
	}

	@Test
	void stuckWorkReturnsTheFallbackAfterTheLimit() {
		BoundedRunner r = new BoundedRunner("t2");
		final CountDownLatch never = new CountDownLatch(1);
		long t0 = System.nanoTime();
		String got = r.call(() -> {
			never.await(); // simulates a stuck disk, a stuck process or an endless loop
			return "late";
		}, 100, null);
		long ms = (System.nanoTime() - t0) / 1_000_000;
		assertNull(got);
		assertTrue(ms < 1000, "waited " + ms + " ms");
		never.countDown();
	}

	@Test
	void whileATaskIsStillStuckNewCallsReturnAtOnce() throws Exception {
		BoundedRunner r = new BoundedRunner("t3");
		final CountDownLatch release = new CountDownLatch(1);
		final AtomicInteger started = new AtomicInteger();
		r.call(() -> {
			started.incrementAndGet();
			release.await();
			return "x";
		}, 50, null);
		long t0 = System.nanoTime();
		for (int i = 0; i < 100; i++) {
			assertNull(r.call(() -> {
				started.incrementAndGet();
				return "y";
			}, 5000, null));
		}
		long ms = (System.nanoTime() - t0) / 1_000_000;
		assertTrue(ms < 500, "100 keystrokes while stuck took " + ms + " ms");
		assertEquals(1, started.get(), "no new work is queued behind the stuck one");
		release.countDown();
		// after the stuck task ends, work runs again
		String again = null;
		for (int i = 0; i < 50 && again == null; i++) {
			again = r.call(() -> "back", 500, null);
			Thread.sleep(20);
		}
		assertEquals("back", again);
	}

	@Test
	void anExceptionInTheWorkGivesTheFallback() {
		BoundedRunner r = new BoundedRunner("t4");
		assertEquals("fb", r.call(() -> {
			throw new IllegalStateException("boom");
		}, 500, "fb"));
	}
}
