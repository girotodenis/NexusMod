package com.dsg.nexusmod.ui;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão para plugins que contribuem telas centrais.
 */
public interface ScreenProvider extends ExtensionPoint {

	List<ScreenDefinition> screens();
}
