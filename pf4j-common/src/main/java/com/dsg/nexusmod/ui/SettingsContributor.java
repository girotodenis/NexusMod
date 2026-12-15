package com.dsg.nexusmod.ui;

import javax.swing.Icon;
import javax.swing.JPanel;

import org.pf4j.ExtensionPoint;

/**
 * Permite que um plugin contribua com uma seção de configurações nas
 * configurações globais do sistema. A base coleta todas as implementações e
 * as exibe na tela de configurações.
 */
public interface SettingsContributor extends ExtensionPoint {

	/**
	 * Identificador único da seção dentro das configurações globais.
	 */
	String id();

	/**
	 * Título exibido na lista lateral da tela de configurações.
	 */
	String title();

	/**
	 * Ícone opcional da seção.
	 */
	default Icon icon() {
		return null;
	}

	/**
	 * Painel com as configurações do plugin.
	 */
	JPanel createPanel();
}
