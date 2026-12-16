package com.dsg.nexusmod.ui;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão para plugins que contribuem painéis laterais.
 *
 * <p>O host consulta {@link #sidePanels()} e registra as definições no
 * {@link com.dsg.nexusmod.controller.SidePanelHost} associadas ao plugin. Ao
 * desativar/remover o plugin, os painéis correspondentes são removidos.</p>
 *
 * @see SidePanelDefinition
 * @see com.dsg.nexusmod.controller.SidePanelHost
 */
public interface SidePanelProvider extends ExtensionPoint {

	/**
	 * Devolve os painéis laterais contribuídos por este plugin.
	 *
	 * @return lista de definições de painéis laterais; vazia se nenhum
	 */
	List<SidePanelDefinition> sidePanels();
}
