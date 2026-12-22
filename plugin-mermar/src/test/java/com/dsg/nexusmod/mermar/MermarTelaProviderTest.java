package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.ScreenDefinition;

class MermarTelaProviderTest {

	@Test
	void expoeTelaSalaTelaJogoECapitaesNoGrupoMermar() {
		MermarTelaProvider provider = new MermarTelaProvider();
		List<ScreenDefinition> screens = provider.screens();

		assertEquals(3, screens.size());
		ScreenDefinition sala = screens.stream().filter(s -> "mermar.sala".equals(s.id())).findFirst().orElseThrow();
		assertEquals("Sala de rede local", sala.title());
		assertEquals("Mermar", sala.group());
		assertEquals(5, sala.order());
		assertInstanceOf(MermarSalaController.class, sala.create());

		ScreenDefinition jogo = screens.stream().filter(s -> "mermar.jogo".equals(s.id())).findFirst().orElseThrow();
		assertEquals("Jogo", jogo.title());
		assertEquals("Mermar", jogo.group());
		assertEquals(10, jogo.order());
		assertInstanceOf(MermarTelaController.class, jogo.create());

		ScreenDefinition capitaes = screens.stream().filter(s -> "mermar.capitaes".equals(s.id())).findFirst()
				.orElseThrow();
		assertEquals("Capitães", capitaes.title());
		assertEquals("Mermar", capitaes.group());
		assertEquals(15, capitaes.order());
		assertInstanceOf(MermarCapitaesController.class, capitaes.create());
	}
}
