package com.dsg.nexusmod.ui;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão para plugins que contribuem painéis laterais.
 */
public interface SidePanelProvider extends ExtensionPoint {

	List<SidePanelDefinition> sidePanels();
}
