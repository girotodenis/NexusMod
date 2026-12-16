package com.dsg.nexusmod.ui;

import org.pf4j.ExtensionPoint;

/**
 * Contribuição de tema (Look &amp; Feel) descrita por nome de classe, sem
 * importar {@code javax.swing} na API.
 */
public interface ThemeContributor extends ExtensionPoint {

	String id();

	String name();

	/**
	 * Nome qualificado da classe do Look &amp; Feel, que deve ter construtor
	 * público sem argumentos.
	 */
	String lookAndFeelClassName();
}
