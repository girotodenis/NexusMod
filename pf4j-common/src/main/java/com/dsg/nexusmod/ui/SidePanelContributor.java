package com.dsg.nexusmod.ui;

import javax.swing.Icon;
import javax.swing.JPanel;

import org.pf4j.ExtensionPoint;

import com.dsg.nexusmod.controller.ControllerContent;

/**
 * Permite que um plugin contribua com um painel lateral à direita da tela
 * principal. O conteúdo do painel reaproveita o ciclo de vida de
 * {@link ControllerContent} ({@code OnInit}/{@code OnChange}/{@code OnHide}/
 * {@code OnDispose}).
 */
public interface SidePanelContributor extends ExtensionPoint {

	/**
	 * Identificador único do painel.
	 */
	String id();

	/**
	 * Título exibido no cabeçalho do painel.
	 */
	String title();

	/**
	 * Ícone opcional do painel.
	 */
	default Icon icon() {
		return null;
	}

	/**
	 * Modo de exibição do painel. Padrão: {@link SidePanelMode#DOCKED}.
	 */
	default SidePanelMode mode() {
		return SidePanelMode.DOCKED;
	}

	/**
	 * Largura preferida do painel em pixels. Padrão: 380.
	 */
	default int preferredWidth() {
		return 380;
	}

	/**
	 * Largura mínima do painel em pixels. Padrão: 280.
	 */
	default int minWidth() {
		return 280;
	}

	/**
	 * Largura máxima do painel em pixels. Padrão: 0 (limite seguro aplicado pela
	 * base, por exemplo 50% da janela).
	 */
	default int maxWidth() {
		return 0;
	}

	/**
	 * Indica se o painel pode ser recolhido para uma faixa estreita na borda.
	 * Padrão: {@code true}.
	 */
	default boolean collapsible() {
		return true;
	}

	/**
	 * Indica se o painel deve iniciar recolhido. Padrão: {@code false}.
	 */
	default boolean startCollapsed() {
		return false;
	}

	/**
	 * Ordem de exibição do painel entre múltiplos contribuidores. Padrão: 100.
	 */
	default int order() {
		return 100;
	}

	/**
	 * Cria o controller que fornece o conteúdo do painel.
	 */
	ControllerContent<? extends JPanel> createController();
}
