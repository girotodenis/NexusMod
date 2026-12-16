package com.dsg.nexusmod.osgi;

/**
 * Ponto de extensão (SPI) que marca a intenção de um plugin em participar do
 * carregamento de plugins do host.
 * <p>
 * A interface é propositalmente vazia: funciona como um tipo marcador
 * registrado via {@link PluginExtensionRegistry} para que a infraestrutura
 * identifique extensões interessadas no ciclo de carga de outros plugins.
 * Plugins podem implementá-la diretamente, sem métodos obrigatórios.
 *
 * @see PluginExtensionRegistry
 */
public interface LoadPlugin {

}
