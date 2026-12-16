package com.dsg.nexusmod.controller;

import com.dsg.nexusmod.ui.ScreenDefinition;

/**
 * Operações de menu e navegação expostas aos plugins, sem dependência de
 * toolkit gráfico.
 *
 * <p>É implementada pela camada de apresentação e exposta aos plugins através
 * de {@link UiHost}. Os métodos possuem implementações padrão vazias para
 * permitir que adaptadores e implementações de teste existentes continuem
 * compilando; a implementação real sobrescreve os comportamentos
 * necessários.</p>
 *
 * <p>Os métodos devem ser invocados na thread da interface gráfica (EDT) ou
 * pela própria implementação realizar a troca de thread; plugins não devem
 * assumir que a chamada é segura a partir de threads de background.</p>
 *
 * @see UiHost
 * @see ScreenDefinition
 */
public interface MenuHost {

	/**
	 * Adiciona um item de menu associado a uma tela contribuída.
	 *
	 * <p>A implementação padrão não faz nada. Na implementação real, o item é
	 * exibido na navegação lateral e, ao ser acionado, cria/exibe a tela
	 * descrita via {@link #showContent(Object)}.</p>
	 *
	 * @param screen definição da tela que originará o item de menu; não pode
	 *               ser {@code null}
	 */
	default void addMenuItem(ScreenDefinition screen) {
	}

	/**
	 * Exibe um conteúdo na área central da aplicação.
	 *
	 * <p>A implementação padrão não faz nada. O objeto recebido pode ser uma
	 * {@link ScreenDefinition}, um controller ({@link ControllerContent}) ou
	 * outro componente já adaptado pelo host.</p>
	 *
	 * @param screen objeto que representa o conteúdo a ser exibido
	 */
	default void showContent(Object screen) {
	}

	/**
	 * Abre a tela descrita pela definição informada.
	 *
	 * <p>A implementação padrão delega para {@link #showContent(Object)}. Pode
	 * ser sobrescrita para garantir criação via {@link ScreenDefinition#create()}
	 * e aplicação do ciclo de vida da tela.</p>
	 *
	 * @param screen definição da tela a abrir; não pode ser {@code null}
	 */
	default void openScreen(ScreenDefinition screen) {
		showContent(screen);
	}

	/**
	 * Remove um item de menu pelo seu identificador.
	 *
	 * <p>A implementação padrão não faz nada.</p>
	 *
	 * @param id identificador da tela/item de menu a remover
	 */
	default void removeMenu(String id) {
	}

	/**
	 * Remove todos os itens de menu contribuídos por um plugin.
	 *
	 * <p>Normalmente chamado pelo host quando o plugin é desativado,
	 * desinstalado ou atualizado (ver
	 * {@link com.dsg.nexusmod.events.PluginUnloaded}). A implementação padrão
	 * não faz nada.</p>
	 *
	 * @param pluginId identificador do plugin cujos itens serão removidos
	 */
	default void removeMenuByPlugin(String pluginId) {
	}
}
