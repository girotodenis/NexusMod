package com.dsg.nexusmod.ui;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão para plugins que contribuem telas centrais.
 *
 * <p>Cada tela é descrita por uma {@link ScreenDefinition}, que informa id,
 * título, grupo, ordem, ícone e a fábrica do objeto de tela. O host registra
 * essas definições no menu/navegação e gerencia a criação e o descarte dos
 * objetos correspondentes.</p>
 *
 * @see ScreenDefinition
 * @see com.dsg.nexusmod.controller.MenuHost
 */
public interface ScreenProvider extends ExtensionPoint {

	/**
	 * Devolve as telas contribuídas por este plugin.
	 *
	 * @return lista de definições de telas; vazia se o plugin não contribuir
	 *         telas
	 */
	List<ScreenDefinition> screens();
}
