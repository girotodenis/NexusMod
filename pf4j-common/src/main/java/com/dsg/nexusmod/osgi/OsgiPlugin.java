package com.dsg.nexusmod.osgi;

import org.pf4j.ExtensionPoint;

public interface OsgiPlugin extends ExtensionPoint {

	/**
	 * Recebe os serviços tipados do host. Plugins novos devem sobrescrever este
	 * método.
	 */
	default void configure(PluginServices services) {
	}

	/**
	 * Compatibilidade com plugins antigos.
	 *
	 * @deprecated sobrescreva {@link #configure(PluginServices)}.
	 */
	@Deprecated
	default void load(CoreResourses resourses) {
	}

	/**
	 * Chamado quando o plugin é iniciado. Libera/inicializa recursos como threads,
	 * conexões e listeners.
	 */
	default void start() {
	}

	/**
	 * Chamado quando o plugin é parado. Deve liberar recursos ativos (timers,
	 * threads, conexões, listeners registrados). Idempotente.
	 */
	default void stop() {
	}

	/**
	 * Chamado quando o plugin é removido/desinstalado. Liberação final de
	 * recursos. Idempotente.
	 */
	default void dispose() {
	}
}
