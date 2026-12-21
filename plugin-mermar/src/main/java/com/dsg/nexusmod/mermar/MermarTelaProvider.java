package com.dsg.nexusmod.mermar;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;

@Extension
public class MermarTelaProvider implements ScreenProvider {

	@Inject
	private PluginServices services;

	@Override
	public List<ScreenDefinition> screens() {
		return List.of(ScreenDefinition.builder()
				.id("mermar.jogo")
				.title("Jogo")
				.group("Mermar")
				.order(10)
				.iconDescription("FileChooser.detailsViewIcon")
				.factory(this::criarController)
				.build());
	}

	private MermarTelaController criarController() {
		PluginServices atuais = services;
		MermarEstadoJogo estado = atuais == null
				? new MermarEstadoJogo(Catalogo.carregar())
				: MermarEstadoJogo.obter(atuais);
		return new MermarTelaController(estado);
	}
}
