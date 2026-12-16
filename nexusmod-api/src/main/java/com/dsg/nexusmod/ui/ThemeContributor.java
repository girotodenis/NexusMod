package com.dsg.nexusmod.ui;

import org.pf4j.ExtensionPoint;

/**
 * Contribuição de tema (Look &amp; Feel) descrita por nome de classe, sem
 * importar {@code javax.swing} na API.
 *
 * <p>O plugin informa o nome qualificado da classe do Look &amp; Feel; o host
 * instancia essa classe via reflexão ao aplicar o tema. É registrado no
 * {@link ThemeRegistry} e removido quando o plugin é descarregado.</p>
 *
 * @see ThemeRegistry
 * @see com.dsg.nexusmod.controller.ThemeService
 */
public interface ThemeContributor extends ExtensionPoint {

	/**
	 * Retorna o identificador único do tema.
	 *
	 * @return identificador do tema
	 */
	String id();

	/**
	 * Retorna o nome legível do tema exibido ao usuário.
	 *
	 * @return nome do tema
	 */
	String name();

	/**
	 * Nome qualificado da classe do Look &amp; Feel, que deve ter construtor
	 * público sem argumentos.
	 *
	 * @return nome completo da classe do Look &amp; Feel
	 */
	String lookAndFeelClassName();
}
