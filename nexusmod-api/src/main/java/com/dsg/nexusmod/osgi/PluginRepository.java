package com.dsg.nexusmod.osgi;

import java.util.List;

/**
 * Consulta e manipulação do repositório de plugins do host.
 */
public interface PluginRepository {

	/**
	 * Instala um plugin a partir de um diretório.
	 *
	 * @param directoryPath Caminho do diretório.
	 * @param started       Indica se o plugin deve ser iniciado.
	 * @return ID do plugin instalado.
	 */
	String installBundle(String directoryPath, boolean started);

	/**
	 * Remove um bundle da pasta de plugins.
	 *
	 * @param pluginId ID do plugin.
	 */
	void deleteBundle(String pluginId);

	/**
	 * Desinstala um bundle específico.
	 *
	 * @param bundleId ID do bundle a ser desinstalado.
	 */
	void uninstallBundle(String bundleId);

	/**
	 * @return lista de plugins carregados no gerenciador.
	 */
	List<Plugin> bundles();

	/**
	 * @return lista de plugins disponíveis na pasta de plugins, incluindo os que
	 *         estão desativados ou ainda não carregados.
	 */
	List<Plugin> availablePlugins();

	/**
	 * Copia um plugin JAR para a pasta de plugins do host.
	 *
	 * @param canonicalPath Caminho canônico do arquivo.
	 */
	void copyInstallBundle(String canonicalPath);
}
