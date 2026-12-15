package com.dsg.nexusmod.osgi;

import org.pf4j.ExtensionPoint;


public interface OsgiPlugin extends ExtensionPoint{
	
	/**
	 * Chamado quando o plugin é instalado/carregado. Recebe os recursos da base
	 * (sessão de banco, serviço OSGi, metadados e configurações).
	 */
	void load(CoreResourses resourses);
	
	/**
	 * Chamado quando o plugin é iniciado. Libera/incializa recursos como threads,
	 * conexões e listeners.
	 */
	default void start() {}

	/**
	 * Chamado quando o plugin é parado. Deve liberar recursos ativos (timers,
	 * threads, conexões, listeners registrados).
	 */
	default void stop() {}

	/**
	 * Chamado quando o plugin é removido/desinstalado. Liberação final de
	 * recursos.
	 */
	default void dispose() {}
}
