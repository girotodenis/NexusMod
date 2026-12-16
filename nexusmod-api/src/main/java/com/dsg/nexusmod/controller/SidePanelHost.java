package com.dsg.nexusmod.controller;

import com.dsg.nexusmod.ui.SidePanelDefinition;

/**
 * Operações de painéis laterais expostas aos plugins (contrato puro).
 *
 * <p>Faz parte de {@link UiHost} e é implementada pela camada de apresentação.
 * Os painéis em si são descritos por {@link SidePanelDefinition} e criados
 * pelo host; este contrato apenas controla abertura, fechamento, expansão e
 * registro/remoção de definições.</p>
 *
 * <p>Os métodos possuem implementações padrão inofensivas (no-op ou retornando
 * {@code false}) para facilitar testes e evolução compatível da API. Chamadas
 * que alteram a UI devem ser feitas na thread de interface.</p>
 *
 * @see UiHost
 * @see SidePanelDefinition
 */
public interface SidePanelHost {

	/**
	 * Abre o painel lateral identificado por {@code id}.
	 *
	 * <p>A implementação padrão não faz nada.</p>
	 *
	 * @param id identificador do painel cadastrado via
	 *           {@link #addSidePanel(SidePanelDefinition, String)}
	 */
	default void openSidePanel(String id) {
	}

	/**
	 * Fecha o painel lateral atualmente aberto.
	 *
	 * <p>A implementação padrão não faz nada.</p>
	 */
	default void closeSidePanel() {
	}

	/**
	 * Alterna entre abrir e fechar o painel lateral identificado.
	 *
	 * <p>A implementação padrão não faz nada.</p>
	 *
	 * @param id identificador do painel
	 */
	default void toggleSidePanel(String id) {
	}

	/**
	 * Recolhe o painel lateral aberto, quando ele é recolhível.
	 *
	 * <p>A implementação padrão não faz nada. Ver
	 * {@link SidePanelDefinition#collapsible()}.</p>
	 */
	default void collapseSidePanel() {
	}

	/**
	 * Expande um painel lateral previamente recolhido.
	 *
	 * <p>A implementação padrão não faz nada.</p>
	 */
	default void expandSidePanel() {
	}

	/**
	 * Informa se existe um painel lateral aberto.
	 *
	 * @return {@code true} se houver painel aberto; a implementação padrão
	 *         retorna {@code false}
	 */
	default boolean isSidePanelOpen() {
		return false;
	}

	/**
	 * Informa se o painel lateral aberto está recolhido.
	 *
	 * @return {@code true} se estiver recolhido; a implementação padrão
	 *         retorna {@code false}
	 */
	default boolean isSidePanelCollapsed() {
		return false;
	}

	/**
	 * Solicita ao host que reavalie e redesenhe as ações do rodapé.
	 *
	 * <p>Útil quando o estado que controla
	 * {@link com.dsg.nexusmod.ui.FooterActionDefinition#active()} ou os itens
	 * dinâmicos mudou. A implementação padrão não faz nada.</p>
	 */
	default void refreshFooterActions() {
	}

	/**
	 * Registra uma definição de painel lateral em nome de um plugin.
	 *
	 * <p>A implementação padrão não faz nada. O {@code pluginId} é usado no
	 * rastreamento para remover os painéis do plugin no unload.</p>
	 *
	 * @param definition definição descritiva do painel; não pode ser
	 *                   {@code null}
	 * @param pluginId   identificador do plugin dono do painel
	 */
	default void addSidePanel(SidePanelDefinition definition, String pluginId) {
	}

	/**
	 * Remove um painel lateral pelo identificador.
	 *
	 * <p>A implementação padrão não faz nada.</p>
	 *
	 * @param id identificador do painel a remover
	 */
	default void removeSidePanel(String id) {
	}
}
