package com.dsg.nexusmod.ui;

import java.util.List;

import javax.swing.Icon;

import org.pf4j.ExtensionPoint;

import com.dsg.nexusmod.controller.ControllerRoot;

/**
 * Permite que um plugin contribua com um ícone/ação no rodapé da aplicação, à
 * esquerda do ícone de Configurações globais.
 */
public interface FooterAction extends ExtensionPoint {

	/**
	 * Identificador único da ação.
	 */
	String id();

	/**
	 * Texto de dica exibido ao passar o mouse sobre o ícone.
	 */
	String tooltip();

	/**
	 * Ícone exibido no rodapé.
	 */
	Icon icon();

	/**
	 * Ordem de exibição entre as ações contribuídas (esquerda para direita).
	 * Padrão: 100.
	 */
	default int order() {
		return 100;
	}

	/**
	 * Ação executada ao clicar no ícone quando não há itens de menu.
	 */
	default void onAction(ControllerRoot root) {
	}

	/**
	 * Itens do menu exibido ao clicar no ícone. Quando vazio, o clique executa
	 * {@link #onAction(ControllerRoot)}.
	 */
	default List<FooterMenuItem> menuItems() {
		return List.of();
	}

	/**
	 * Realce opcional do ícone quando a ação está ativa. Padrão: {@code false}.
	 */
	default boolean active() {
		return false;
	}
}
