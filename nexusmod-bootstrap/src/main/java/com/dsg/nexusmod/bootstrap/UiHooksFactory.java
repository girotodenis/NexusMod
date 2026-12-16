package com.dsg.nexusmod.bootstrap;

import javax.swing.SwingUtilities;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.updates.PluginUiHooks;
import com.dsg.ui.AppController;

/**
 * Fábrica dos hooks de UI usados pelo fluxo de atualização de plugins.
 *
 * <p>O instalador transacional executa a troca de JARs fora da EDT. Estes
 * hooks permitem que a UI acompanhe a operação de forma segura: antes de
 * substituir o arquivo, os itens de menu do plugin são removidos; depois da
 * substituição, é publicado um {@link LoadMenuRequested} para recarregar o
 * menu. Ambos os efeitos são despachados com
 * {@link SwingUtilities#invokeLater(Runnable)}, garantindo que alterações em
 * componentes Swing ocorram na Event Dispatch Thread.</p>
 *
 * <p>A classe é utilitária, sem estado, e tolera referências nulas a
 * {@code app} ou {@code eventBus} (os hooks simplesmente não fazem nada).</p>
 */
public final class UiHooksFactory {

	/**
	 * Construtor privado para impedir instanciação da classe utilitária.
	 */
	private UiHooksFactory() {
	}

	/**
	 * Cria uma implementação de {@link PluginUiHooks} que interage com a UI do
	 * host de forma assíncrona na EDT.
	 *
	 * @param app      controlador da UI usado para remover o menu do plugin
	 *                 antes da troca; pode ser {@code null}.
	 * @param eventBus barramento de eventos usado para publicar
	 *                 {@link LoadMenuRequested} após a troca; pode ser
	 *                 {@code null}.
	 * @return hooks prontos para serem associados ao instalador de plugins.
	 */
	public static PluginUiHooks create(AppController app, EventBus eventBus) {
		return new PluginUiHooks() {
			/**
			 * Agenda na EDT a remoção dos itens de menu do plugin que será
			 * substituído, evitando que a UI referencie controllers obsoletos
			 * durante a troca de arquivos.
			 *
			 * @param pluginId identificador do plugin em substituição.
			 */
			@Override
			public void beforeReplace(String pluginId) {
				SwingUtilities.invokeLater(() -> {
					if (app != null) {
						app.removeMenuByPlugin(pluginId);
					}
				});
			}

			/**
			 * Agenda na EDT a publicação de {@link LoadMenuRequested} para que a
			 * UI reconstrua o menu lateral com os itens da nova versão do
			 * plugin.
			 *
			 * @param pluginId identificador do plugin substituído.
			 */
			@Override
			public void afterReplace(String pluginId) {
				SwingUtilities.invokeLater(() -> {
					if (eventBus != null) {
						eventBus.publish(new LoadMenuRequested());
					}
				});
			}
		};
	}
}
