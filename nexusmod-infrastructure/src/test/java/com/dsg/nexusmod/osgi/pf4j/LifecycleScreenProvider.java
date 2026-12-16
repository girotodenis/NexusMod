package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;

/**
 * Contribuidor de fixture que expõe uma tela ({@code lifecycle-screen}) cujo controlador é criado
 * sob demanda por {@link LifecycleTestController}.
 *
 * <p>Serve para verificar a abertura e o descarte de telas no ciclo de vida do plugin, incluindo o
 * acesso injetado a {@link PluginServices}.</p>
 */
@Extension
public class LifecycleScreenProvider implements ScreenProvider {

	@Inject
	private PluginServices services;

	/**
	 * Retorna a lista com a tela de fixture, cuja fábrica cria um
	 * {@link LifecycleTestController} associado ao barramento de eventos do host quando disponível.
	 *
	 * @return lista contendo a definição da tela {@code lifecycle-screen}
	 */
	@Override
	public List<ScreenDefinition> screens() {
		return List.of(ScreenDefinition.builder()
				.id("lifecycle-screen")
				.title("Lifecycle Screen")
				.group("Lifecycle")
				.order(1)
				.iconDescription("FileView.fileIcon")
				.factory(() -> new LifecycleTestController("screen", services == null ? null : services.events()))
				.build());
	}
}
