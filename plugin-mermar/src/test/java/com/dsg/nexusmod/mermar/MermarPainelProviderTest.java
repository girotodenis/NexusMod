package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;

class MermarPainelProviderTest {

	@Test
	void expoeAcoesDockedEInformacoesOverlay() {
		MermarPainelProvider provider = new MermarPainelProvider();
		List<SidePanelDefinition> paineis = provider.sidePanels();

		assertEquals(2, paineis.size());

		SidePanelDefinition acoes = paineis.stream()
				.filter(p -> MermarPaineis.ACOES.equals(p.id())).findFirst().orElseThrow();
		assertEquals("Ações da partida", acoes.title());
		assertEquals(SidePanelMode.DOCKED, acoes.mode());
		assertEquals(420, acoes.preferredWidth());
		assertEquals(320, acoes.minWidth());
		assertEquals(10, acoes.order());
		assertTrue(acoes.collapsible());
		assertInstanceOf(MermarAcoesController.class, acoes.create());

		SidePanelDefinition informacoes = paineis.stream()
				.filter(p -> MermarPaineis.INFORMACOES.equals(p.id())).findFirst().orElseThrow();
		assertEquals("Informações da partida", informacoes.title());
		assertEquals(SidePanelMode.OVERLAY, informacoes.mode());
		assertEquals(420, informacoes.preferredWidth());
		assertEquals(320, informacoes.minWidth());
		assertEquals(20, informacoes.order());
		assertInstanceOf(MermarInformacoesController.class, informacoes.create());
	}
}
