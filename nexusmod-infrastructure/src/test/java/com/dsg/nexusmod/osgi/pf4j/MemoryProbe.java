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

	/**
	 * Executa coletas de lixo repetidas e retorna o heap atualmente em uso.
	 *
	 * @return quantidade de bytes de heap em uso após tentativas de GC
	 */
	public static long usedHeapAfterGc() {
		for (int i = 0; i < 3; i++) {
			System.gc();
			System.runFinalization();
			sleep(25);
		}
		Runtime runtime = Runtime.getRuntime();
		return runtime.totalMemory() - runtime.freeMemory();
	}

	/**
	 * Aguarda até o timeout que um objeto referenciado apenas por {@link WeakReference} seja
	 * coletado, forçando GC e alocando pressão de memória temporária a cada rodada.
	 *
	 * @param reference referência fraca ao objeto monitorado
	 * @param timeout tempo máximo de espera
	 * @return {@code true} se a referência foi limpa dentro do prazo; {@code false} caso contrário
	 */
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

	/**
	 * Dorme o intervalo solicitado, restaurando a flag de interrupção em caso de interrupção.
	 *
	 * @param millis tempo de espera em milissegundos
	 */
	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
