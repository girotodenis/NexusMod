package com.dsg.nexusmod.ui;

import javax.swing.LookAndFeel;

import org.pf4j.ExtensionPoint;

/**
 * Permite que um plugin contribua com um novo tema (Look & Feel) para a
 * aplicação. As implementações são coletadas pela base e exibidas na seção
 * "Aparência" das configurações globais.
 */
public interface ThemeContributor extends ExtensionPoint {

	/**
	 * Identificador único do tema (usado para persistência da escolha).
	 */
	String id();

	/**
	 * Nome exibido na lista de temas.
	 */
	String name();

	/**
	 * Classe do Look & Feel. Deve ter um construtor público sem argumentos.
	 */
	Class<? extends LookAndFeel> lookAndFeel();
}
