package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.nexusmod.ui.SidePanelProvider;

/**
 * Contribuidor de fixture que expõe dois painéis laterais ({@code DOCKED} e {@code OVERLAY}), usados
 * para validar o registro e a remoção de painéis no ciclo de vida do plugin.
 */
@Extension
public class LifecycleSidePanelProvider implements SidePanelProvider {

	@Inject
	private PluginServices services;

	/**
	 * Retorna as definições dos painéis laterais ancorado e sobreposto, cada um com uma fábrica de
	 * {@link LifecycleTestController}.
	 *
	 * @return lista com os painéis {@code lifecycle-dock} e {@code lifecycle-overlay}
	 */
	@Override
	public List<SidePanelDefinition> sidePanels() {
		return List.of(
				SidePanelDefinition.builder()
						.id("lifecycle-dock")
						.title("Lifecycle Dock")
						.mode(SidePanelMode.DOCKED)
						.factory(() -> new LifecycleTestController("dock",
								services == null ? null : services.events()))
						.build(),
				SidePanelDefinition.builder()
						.id("lifecycle-overlay")
						.title("Lifecycle Overlay")
						.mode(SidePanelMode.OVERLAY)
						.factory(() -> new LifecycleTestController("overlay",
								services == null ? null : services.events()))
						.build());
	}
}
