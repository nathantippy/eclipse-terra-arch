/*
 * Runs assist work off the UI thread and waits only a short time.
 * If the work is late, the caller gets a fallback so typing does not stop.
 */
package net.terraarch.assist;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Runs work for the UI thread on one background thread and waits at most a short time. When the work
 * is slower (a stuck disk, a huge file, a bug) the caller gets the fallback after the limit and the UI keeps
 * running. While a late task is still running, new calls return the fallback at once, so typing is never
 * delayed twice. Pure Java.
 */
public final class BoundedRunner {

	private final ExecutorService pool;
	private volatile Future<?> running;
	private volatile long timeouts;

	public BoundedRunner(String threadName) {
		this.pool = Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, threadName);
			t.setDaemon(true);
			t.setPriority(Thread.NORM_PRIORITY - 1);
			return t;
		});
	}

	/** Number of calls that returned the fallback because the work was too slow or still busy. */
	public long fallbacks() {
		return timeouts;
	}

	// r[impl assist.time-limit]
	public <T> T call(Callable<T> work, long limitMillis, T fallback) {
		Future<?> late = running;
		if (late != null && !late.isDone()) {
			timeouts++;
			return fallback;
		}
		Future<T> f = pool.submit(work);
		running = f;
		try {
			return f.get(limitMillis, TimeUnit.MILLISECONDS);
		} catch (TimeoutException e) {
			timeouts++;
			return fallback; // the task keeps running on its own thread; running stays set until it is done
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return fallback;
		} catch (Exception e) {
			return fallback;
		}
	}
}
