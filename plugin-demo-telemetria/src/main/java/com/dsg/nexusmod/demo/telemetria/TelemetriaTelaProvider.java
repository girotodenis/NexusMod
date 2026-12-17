package com.dsg.nexusmod.demo.telemetria;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;

@Extension
public class TelemetriaTelaProvider implements ScreenProvider {

	@Inject
	private PluginServices services;

	@Override
	public List<ScreenDefinition> screens() {
		return List.of(ScreenDefinition.builder()
				.id("demo-telemetria.tela")
				.title("Demo Telemetria")
				.group("Demos")
				.order(10)
				.iconDescription("FileChooser.detailsViewIcon")
				.factory(() -> new TelemetriaTelaController(DemoTelemetriaAmbiente.obter(services)))
				.build());
	}
}
