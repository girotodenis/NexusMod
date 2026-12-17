package com.dsg.nexusmod.telemetry;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * Medidor de duração de operações. As durações são registradas em
 * milissegundos agregados pelo host.
 */
public interface Timer {

	/**
	 * Registra uma duração observada.
	 *
	 * @param duration duração; nula ou negativa é ignorada
	 */
	void record(Duration duration);

	/**
	 * Registra uma duração em nanossegundos.
	 *
	 * @param durationNanos duração em nanossegundos; negativa é ignorada
	 */
	default void record(long durationNanos) {
		if (durationNanos >= 0) {
			record(Duration.ofNanos(durationNanos));
		}
	}

	/**
	 * Mede e registra a duração de uma tarefa que retorna valor.
	 *
	 * @param work tarefa a executar
	 * @param <T>  tipo do resultado
	 * @return resultado da tarefa
	 */
	default <T> T record(Supplier<T> work) {
		long start = System.nanoTime();
		try {
			return work.get();
		} finally {
			record(System.nanoTime() - start);
		}
	}

	/**
	 * Mede e registra a duração de uma tarefa sem retorno.
	 *
	 * @param work tarefa a executar
	 */
	default void record(Runnable work) {
		long start = System.nanoTime();
		try {
			work.run();
		} finally {
			record(System.nanoTime() - start);
		}
	}

	/**
	 * Retorna um medidor no-op.
	 *
	 * @return instância compartilhada de timer no-op
	 */
	static Timer noop() {
		return Noop.INSTANCE;
	}

	/**
	 * Implementação no-op de {@link Timer}.
	 */
	final class Noop implements Timer {
		static final Noop INSTANCE = new Noop();

		private Noop() {
		}

		@Override
		public void record(Duration duration) {
		}
	}
}
