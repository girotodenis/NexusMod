package com.dsg.nexusmod.telemetry;

/**
 * Alça de uma métrica tipo gauge registrada com um fornecedor de valor.
 * Fechar a alça remove o gauge do registro do host.
 */
public interface Gauge extends AutoCloseable {

	/**
	 * Remove o gauge do registro. Idempotente.
	 */
	@Override
	default void close() {
	}

	/**
	 * Retorna um gauge no-op.
	 *
	 * @return instância compartilhada de gauge no-op
	 */
	static Gauge noop() {
		return Noop.INSTANCE;
	}

	/**
	 * Implementação no-op de {@link Gauge}.
	 */
	final class Noop implements Gauge {
		static final Noop INSTANCE = new Noop();

		private Noop() {
		}
	}
}
