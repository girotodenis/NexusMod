package com.dsg.nexusmod.osgi;

import java.util.function.BiConsumer;

/**
 * Registro de handlers para pontos de extensão contribuídos por plugins.
 */
public interface PluginExtensionRegistry {

	/**
	 * Registra um handler acionado quando um plugin contribui com uma extensão
	 * do tipo informado.
	 *
	 * @param <T>     tipo do ponto de extensão
	 * @param type    classe do ponto de extensão
	 * @param handler handler que recebe a extensão (ou {@code null}) e o plugin
	 */
	<T> void registerPlugin(Class<T> type, BiConsumer<T, Plugin> handler);
}
