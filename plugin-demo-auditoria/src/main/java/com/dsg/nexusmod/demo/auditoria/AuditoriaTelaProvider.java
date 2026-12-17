package com.dsg.nexusmod.demo.auditoria;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;

@Extension
public class AuditoriaTelaProvider implements ScreenProvider {

	@Inject
	private PluginServices services;

	@Override
	public List<ScreenDefinition> screens() {
		return List.of(ScreenDefinition.builder()
				.id("demo-auditoria.tela")
				.title("Demo Auditoria")
				.group("Demos")
				.order(20)
				.iconDescription("FileChooser.detailsViewIcon")
				.factory(() -> new AuditoriaTelaController(DemoAuditoriaAmbiente.obter(services)))
				.build());
	}
}
