package com.dsg.nexusmod.ui;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão para plugins que contribuem ações no rodapé.
 */
public interface FooterActionProvider extends ExtensionPoint {

	List<FooterActionDefinition> footerActions();
}
