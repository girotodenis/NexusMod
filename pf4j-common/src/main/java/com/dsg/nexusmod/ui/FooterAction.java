package com.dsg.nexusmod.ui;

import java.util.List;

import javax.swing.Icon;

import org.pf4j.ExtensionPoint;

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.controller.SidePanelHost;

/**
 * Permite que um plugin contribua com um ícone/ação no rodapé da aplicação, à
 * esquerda do ícone de Configurações globais.
 */
public interface FooterAction extends ExtensionPoint {

	String id();

	String tooltip();

	Icon icon();

	default int order() {
		return 100;
	}

	/**
	 * @deprecated sobrescreva {@link #onAction(SidePanelHost)}.
	 */
	@Deprecated
	default void onAction(ControllerRoot root) {
	}

	/**
	 * Ação executada ao clicar no ícone quando não há itens de menu.
	 */
	default void onAction(SidePanelHost host) {
		if (host instanceof ControllerRoot legacy) {
			onAction(legacy);
		}
	}

	default List<FooterMenuItem> menuItems() {
		return List.of();
	}

	default boolean active() {
		return false;
	}
}
