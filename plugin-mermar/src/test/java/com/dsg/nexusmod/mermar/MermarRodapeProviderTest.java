package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.FooterActionDefinition;

class MermarRodapeProviderTest {

	@Test
	void expoeAcoesDeRodapeParaAlternarPaineisMermar() {
		MermarRodapeProvider provider = new MermarRodapeProvider();
		List<FooterActionDefinition> acoes = provider.footerActions();
		assertEquals(2, acoes.size());

		FooterActionDefinition informacoes = acoes.stream()
				.filter(a -> "Informações da partida".equals(a.tooltip())).findFirst().orElseThrow();
		UiHostFake host = new UiHostFake();
		informacoes.onAction(host);
		assertTrue(host.alternados.contains(MermarPaineis.INFORMACOES));

		FooterActionDefinition acoesPartida = acoes.stream()
				.filter(a -> "Ações da partida".equals(a.tooltip())).findFirst().orElseThrow();
		acoesPartida.onAction(host);
		assertTrue(host.alternados.contains(MermarPaineis.ACOES));
	}
}
