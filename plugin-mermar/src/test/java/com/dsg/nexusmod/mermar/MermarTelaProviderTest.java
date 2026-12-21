package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.ScreenDefinition;

class MermarTelaProviderTest {

	@Test
	void expoeTelaMermarJogo() {
		MermarTelaProvider provider = new MermarTelaProvider();
		List<ScreenDefinition> screens = provider.screens();

		assertEquals(1, screens.size());
		ScreenDefinition screen = screens.get(0);
		assertEquals("mermar.jogo", screen.id());
		assertEquals("Jogo", screen.title());
		assertEquals("Mermar", screen.group());
		assertInstanceOf(MermarTelaController.class, screen.create());
	}
}
