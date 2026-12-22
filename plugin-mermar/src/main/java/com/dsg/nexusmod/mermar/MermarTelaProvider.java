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
		return List.of(
				ScreenDefinition.builder()
						.id("mermar.sala")
						.title("Sala de rede local")
						.group("Mermar")
						.order(5)
						.iconDescription("FileChooser.homeFolderIcon")
						.factory(this::criarSalaController)
						.build(),
				ScreenDefinition.builder()
						.id("mermar.jogo")
						.title("Jogo")
						.group("Mermar")
						.order(10)
						.iconDescription("FileChooser.detailsViewIcon")
						.factory(this::criarTelaController)
						.build(),
				ScreenDefinition.builder()
						.id("mermar.capitaes")
						.title("Capitães")
						.group("Mermar")
						.order(15)
						.iconDescription("FileChooser.listViewIcon")
						.factory(this::criarCapitaesController)
						.build());
	}

	private MermarSalaController criarSalaController() {
		return new MermarSalaController(estadoAtual());
	}

	private MermarTelaController criarTelaController() {
		return new MermarTelaController(estadoAtual());
	}

	private MermarCapitaesController criarCapitaesController() {
		return new MermarCapitaesController(estadoAtual());
	}

	private MermarEstadoJogo estadoAtual() {
		PluginServices atuais = services;
		return atuais == null ? new MermarEstadoJogo(Catalogo.carregar()) : MermarEstadoJogo.obter(atuais);
	}
}
