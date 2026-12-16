package com.dsg.nexusmod.osgi.pf4j;

import java.lang.ref.WeakReference;
import java.time.Duration;

/**
 * Utilitário de teste para forçar coleta e medir heap retido de forma
 * tolerante a variações do GC.
 */
public final class MemoryProbe {

	private MemoryProbe() {
	}

	public static long usedHeapAfterGc() {
		for (int i = 0; i < 3; i++) {
			System.gc();
			System.runFinalization();
			sleep(25);
		}
		Runtime runtime = Runtime.getRuntime();
		return runtime.totalMemory() - runtime.freeMemory();
	}

	public static boolean awaitCollected(WeakReference<?> reference, Duration timeout) {
		long deadline = System.nanoTime() + timeout.toNanos();
		while (System.nanoTime() < deadline) {
			if (reference.get() == null) {
				return true;
			}
			System.gc();
			System.runFinalization();
			sleep(30);
			byte[][] pressure = new byte[4][1024 * 1024];
			pressure[0] = null;
			pressure[1] = null;
			pressure[2] = null;
			pressure[3] = null;
			pressure = null;
		}
		return reference.get() == null;
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
