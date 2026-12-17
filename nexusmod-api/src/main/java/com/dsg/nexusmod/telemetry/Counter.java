package com.dsg.nexusmod.telemetry;

/**
 * Contador monotônico de métricas. Implementações do host são seguras para uso
 * concorrente e ignoram valores não finitos ou negativos.
 */
public interface Counter {

	/**
	 * Incrementa o contador em uma unidade.
	 */
	void increment();

	/**
	 * Acrescenta um valor ao contador.
	 *
	 * @param delta valor a somar; deve ser finito e não negativo
	 */
	void add(double delta);

	/**
	 * Retorna um contador no-op que descarta todas as operações.
	 *
	 * @return instância compartilhada de contador no-op
	 */
	static Counter noop() {
		return Noop.INSTANCE;
	}

	/**
	 * Implementação no-op de {@link Counter}.
	 */
	final class Noop implements Counter {
		static final Noop INSTANCE = new Noop();

		private Noop() {
		}

		@Override
		public void increment() {
		}

		@Override
		public void add(double delta) {
		}
	}
}
