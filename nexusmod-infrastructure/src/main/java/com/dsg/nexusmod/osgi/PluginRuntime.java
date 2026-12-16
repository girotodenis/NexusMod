package com.dsg.nexusmod.osgi;

/**
 * Composição interna dos ports de runtime de plugins usada pela
 * infraestrutura (PF4J + filesystem). A apresentação depende apenas do
 * use-case {@code PluginManagementUseCase}.
 * <p>
 * Reúne, em um único contrato, as operações de ciclo de vida
 * ({@link PluginLifecycle}), consulta e manipulação do repositório de plugins
 * ({@link PluginRepository}), persistência do estado habilitado/desativado
 * ({@link PluginStateStore}) e registro de handlers de pontos de extensão
 * ({@link PluginExtensionRegistry}). Implementações típicas são
 * {@link com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter} e o wrapper
 * {@link OsgiCore}.
 * <p>
 * Este tipo é interno à infraestrutura; plugins não devem depender dele
 * diretamente, apenas dos contratos específicos expostos em
 * {@code nexusmod-api}.
 *
 * @see PluginLifecycle
 * @see PluginRepository
 * @see PluginStateStore
 * @see PluginExtensionRegistry
 * @see OsgiCore
 */
public interface PluginRuntime extends PluginLifecycle, PluginRepository, PluginStateStore, PluginExtensionRegistry {
}
