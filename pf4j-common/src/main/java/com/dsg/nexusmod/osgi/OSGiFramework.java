package com.dsg.nexusmod.osgi;

import java.util.List;
import java.util.function.BiConsumer;

public interface OSGiFramework {
	
	 /**
     * Inicializa e inicia o framework OSGi.
     */
    void start();

    /**
     * Para o framework OSGi.
     */
    void stop();

    /**
     *  instalar um plugin  automaticamente.
     *
     * @param directoryPath Caminho do diretório.
     */
    String installBundle(String directoryPath, boolean started);
  
    /**
     * Registra os plugins que implementam ClassT
     * @param <T>
     * @param classPlugin
     * @param putter
     */
    void registerPlugin(Class classPlugin, BiConsumer putter );

    /**
     * Para um bundle específico.
     *
     * @param bundleId ID do bundle a ser parado.
     */
    void stopBundle(String bundleId);

    /**
     * Reinicia um bundle específico.
     *
     * @param bundleId ID do bundle a ser reiniciado.
     */
    void restartBundle(String bundleId);
    
    /**
     * deletar da pasta de plugins um bundle específico.
     * @param pluginId
     */
    void deleteBundle(String pluginId);

    /**
     * Desinstala um bundle específico.
     *
     * @param bundleId ID do bundle a ser desinstalado.
     */
    void uninstallBundle(String bundleId);
    
    /**
     * Desativa um plugin: para sua execução e persiste o estado desativado para
     * que ele não seja iniciado novamente.
     *
     * @param pluginId ID do plugin a ser desativado.
     */
    void disablePlugin(String pluginId);

    /**
     * Reativa um plugin previamente desativado.
     *
     * @param pluginId ID do plugin a ser ativado.
     */
    void enablePlugin(String pluginId);

    /**
     * Indica se o plugin está marcado como desativado.
     *
     * @param pluginId ID do plugin.
     */
    boolean isPluginDisabled(String pluginId);
    
    /**
     * @return lista de plugins carregados no gerenciador.
     */
    List<Plugin> bundles();

    /**
     * @return lista de plugins disponíveis na pasta de plugins, incluindo os que
     *         estão desativados ou ainda não carregados.
     */
    List<Plugin> availablePlugins();

	void loadPlugins();

	void copyInstallBundle(String canonicalPath);

	/**
	 * Retorna as instâncias de extensions de um extension point declaradas por
	 * um plugin.
	 */
	default <T> List<T> getExtensions(Class<T> extensionPoint, String pluginId) {
		return List.of();
	}

//    /**
//     * Carrega todos os bundles de um diretório específico.
//     * @param directoryPath
//     */
//    void loadBundles(String directoryPath);

}
