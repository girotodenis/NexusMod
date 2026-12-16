package com.dsg.nexusmod.ui;

import java.util.function.Consumer;

import javax.swing.Icon;

import com.dsg.nexusmod.controller.ControllerRoot;

/**
 * Item de menu exibido ao clicar em um ícone de rodapé contribuído por plugin.
 * Imutável.
 *
 * @param text    texto exibido no item
 * @param icon    ícone opcional
 * @param enabled indica se o item está habilitado
 * @param action  ação executada ao acionar o item, recebendo o controller raiz
 */
public record FooterMenuItem(String text, Icon icon, boolean enabled, Consumer<ControllerRoot> action) {

	private static final FooterMenuItem SEPARATOR = new FooterMenuItem(null, null, false, null);

	public FooterMenuItem(String text, Consumer<ControllerRoot> action) {
		this(text, null, true, action);
	}

	public FooterMenuItem(String text, Icon icon, Consumer<ControllerRoot> action) {
		this(text, icon, true, action);
	}

	/**
	 * Cria um separador visual entre itens de menu.
	 */
	public static FooterMenuItem separator() {
		return SEPARATOR;
	}

	/**
	 * Indica se este item é um separador.
	 */
	public boolean isSeparator() {
		return this == SEPARATOR;
	}
}
