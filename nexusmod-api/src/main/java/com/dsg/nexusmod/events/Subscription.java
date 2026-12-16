package com.dsg.nexusmod.events;

/**
 * Assinatura de evento que pode ser cancelada.
 *
 * <p>Devolvida por {@link EventBus#subscribe(Class, java.util.function.Consumer)},
 * representa o vínculo entre um listener e um tipo de evento. Deve ser
 * cancelada quando o listener não for mais necessário; sendo
 * {@link AutoCloseable}, também pode ser usada com try-with-resources ou em
 * rotinas de limpeza no unload do plugin.</p>
 *
 * <p>A implementação de {@link #unsubscribe()} deve ser idempotente: chamadas
 * repetidas não devem causar erro.</p>
 *
 * @see EventBus
 */
public interface Subscription extends AutoCloseable {

	/**
	 * Cancela a assinatura, impedindo novas entregas de eventos ao listener.
	 *
	 * <p>Eventos já em entrega na thread do emissor podem ainda ser concluídos.
	 * Chamadas repetidas são seguras (idempotentes).</p>
	 */
	void unsubscribe();

	/**
	 * Fecha a assinatura, delegando para {@link #unsubscribe()}.
	 *
	 * <p>Permite o uso de {@code try-with-resources} e a integração com rotinas
	 * genéricas de {@link AutoCloseable}.</p>
	 */
	@Override
	default void close() {
		unsubscribe();
	}
}
