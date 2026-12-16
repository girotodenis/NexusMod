package com.dsg.nexusmod.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.PluginLoader;
import com.dsg.nexusmod.updates.PluginOperationLock;
import com.dsg.ui.AppController;

/**
 * Fábrica do monitor da pasta de plugins ({@link PluginLoader}) integrada à
 * UI do host.
 *
 * <p>O {@link PluginLoader} observa a pasta {@code plugins/} periodicamente e
 * delega instalação/remoção ao runtime de plugins. Esta fábrica fornece o
 * {@link PluginLoader.Listener} que traduz esses eventos em atualizações da
 * interface: ao instalar um plugin, recarrega o menu lateral; ao remover,
 * elimina os itens de menu daquele {@code pluginId} e recarrega o menu.</p>
 *
 * <p>A classe é utilitária (sem estado e não instanciável). A execução dos
 * callbacks ocorre nas threads do monitor/watcher de plugins; os métodos
 * chamados no {@link AppController} são responsáveis por adaptar a atualização
 * à EDT conforme sua própria implementação.</p>
 */
public final class PluginLoaderFactory {

	private static final Logger log = LoggerFactory.getLogger(PluginLoaderFactory.class);

	/**
	 * Construtor privado para impedir instanciação da classe utilitária.
	 */
	private PluginLoaderFactory() {
	}

	/**
	 * Cria um {@link PluginLoader} ligado ao runtime de plugins, à UI e ao
	 * lock de operações, configurando o listener que atualiza o menu lateral.
	 *
	 * @param osgiCore      runtime de plugins usado para instalar, remover e
	 *                      consultar plugins.
	 * @param app           controlador da UI do host; pode ser {@code null},
	 *                      caso em que nenhuma atualização de menu é feita.
	 * @param operationLock lock compartilhado que coordena varreduras da pasta
	 *                      (leitura) com operações transacionais de
	 *                      atualização/instalação (escrita).
	 * @return novo monitor de pasta de plugins pronto para receber
	 *         {@code startMonitoring}.
	 */
	public static PluginLoader create(com.dsg.nexusmod.osgi.PluginRuntime osgiCore, AppController app,
			PluginOperationLock operationLock) {
		return new PluginLoader(osgiCore, new PluginLoader.Listener() {
			/**
			 * Trata a instalação de um plugin: registra em log de nível trace e,
			 * se houver UI disponível, recarrega o menu lateral para exibir
			 * novos itens contribuídos.
			 *
			 * @param pluginId identificador do plugin recém-instalado.
			 */
			@Override
			public void onPluginInstalled(String pluginId) {
				log.trace("plugin instalado: {}", pluginId);
				if (app != null && app.getPanel() != null) {
					app.getPanel().loadMenu();
				}
			}

			/**
			 * Trata a remoção de um plugin: remove os itens de menu associados
			 * ao {@code pluginId} e recarrega o menu lateral. É tolerante a
			 * {@code app} nulo e a painel nulo.
			 *
			 * @param pluginId identificador do plugin removido.
			 */
			@Override
			public void onPluginRemoved(String pluginId) {
				log.trace("plugin removido: {}", pluginId);
				if (app != null) {
					app.removeMenuByPlugin(pluginId);
					if (app.getPanel() != null) {
						app.getPanel().loadMenu();
					}
				}
			}
		}, operationLock);
	}
}
