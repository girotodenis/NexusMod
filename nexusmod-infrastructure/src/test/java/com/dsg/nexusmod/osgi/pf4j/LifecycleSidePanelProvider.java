package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.nexusmod.ui.SidePanelProvider;

@Extension
public class LifecycleSidePanelProvider implements SidePanelProvider {

	@Inject
	private PluginServices services;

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
