package com.dsg.nexusmod.osgi;

import java.util.function.BiConsumer;

/**
 * Registro de handlers para pontos de extensão contribuídos por plugins.
 *
 * <p>Contrato mais simples que {@link ExtensionPointRegistry}, usado quando o host
 * precisa apenas associar um handler de carga a um tipo de extensão. A
 * implementação concreta deve encaminhar para o registro interno de handlers e
 * permitir o registro antes do carregamento dos plugins.</p>
 *
 * @see ExtensionPointRegistry
 * @see Plugin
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
