package com.dsg.nexusmod.mermar.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;

class RumorTest {

	private static Partida.ResultadoComando enviar(Partida partida, String jogador, JsonObject comando) {
		return partida.aplicarComando(jogador, partida.ultimaSequencia(jogador) + 1, comando);
	}

	private static RegraJogoException recusar(Partida partida, String jogador, JsonObject comando) {
		return assertThrows(RegraJogoException.class,
				() -> partida.aplicarComando(jogador, partida.ultimaSequencia(jogador) + 1, comando));
	}

	private static JsonObject passar() {
		return JsonObject.builder().put("acao", Partida.ACAO_PASSAR).build();
	}

	private static void avancarParaProximoTurnoDeJ1(Partida partida) {
		enviar(partida, "J1", passar());
		enviar(partida, "J2", passar());
		assertEquals("J1", partida.jogadorAtivo());
	}

	private static JsonObject atividade(String atividade) {
		return JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", atividade)
				.build();
	}

	@Test
	void obterRumorPagaDoisTestaInfluenciaEMantemCartaEmSegredo() {
		Partida partida = FixtureFase08.partida();
		Partida.ResultadoComando obteve = enviar(partida, "J1", atividade(AcaoPorto.ATIVIDADE_RUMOR));
		assertTrue(obteve.aplicado());
		assertTrue(obteve.resultado().getBoolean("sucesso").orElse(false));
		assertEquals(8, partida.ouro("J1"), "10 iniciais − 2 ouros do rumor");
		assertEquals(1, partida.testesPericia().size());
		assertEquals(Pericia.INFLUENCIA, partida.testesPericia().get(0).pericia());
		Rumor rumor = partida.rumorDe("J1").orElseThrow();
		assertEquals("RUMOR-01", rumor.id());
		assertEquals(2, partida.acoesRestantes(), "obter rumor faz parte da ação de porto");

		String publica = partida.visaoPublicaPara("J2").paraJson().toString();
		assertFalse(publica.contains("RUMOR-01"), "visão pública não revela o rumor");
		assertFalse(publica.contains("Rumor verdadeiro de porto"), "visão pública não revela o texto do rumor");
		assertTrue(partida.visaoPrivadaPara("J1").paraJson().toString().contains("RUMOR-01"));
		assertFalse(partida.visaoPrivadaPara("J2").paraJson().toString().contains("RUMOR-01"));

		Partida.ResultadoComando investigou = enviar(partida, "J1",
				atividade(AcaoPorto.ATIVIDADE_INVESTIGAR_RUMOR));
		assertTrue(investigou.aplicado());
		assertTrue(investigou.resultado().getBoolean("sucesso").orElse(false));
		assertTrue(investigou.resultado().getBoolean("cartaRevelada").orElse(false));
		assertTrue(partida.rumorDe("J1").isEmpty());
		assertEquals(13, partida.ouro("J1"), "8 restantes + 5 de recompensa do rumor");
		assertEquals(1, partida.gloriaPublica("J1"));
		assertEquals(2, partida.preparacao().cartasGloria("J1").size());
		assertEquals(1, partida.preparacao().rumoresNoDescarte());
		assertTrue(partida.registrosGloriaDe("J1").stream()
				.anyMatch(registro -> registro.motivo() == MotivoGloria.RUMOR_VERDADEIRO));
	}

	@Test
	void rumorFalsoNoTesteDeInvestigacaoEDescartadoSemGloria() {
		FaceDado[] faces = new FaceDado[] { FaceDado.SUCESSO_1, FaceDado.SUCESSO_1, FaceDado.UM, FaceDado.DOIS };
		Partida partida = FixtureFase08.partida(Dado.comResultadosFixos(faces));
		assertTrue(enviar(partida, "J1", atividade(AcaoPorto.ATIVIDADE_RUMOR)).aplicado());
		assertTrue(partida.rumorDe("J1").isPresent());
		int cartasAntes = partida.preparacao().cartasGloria("J1").size();

		Partida.ResultadoComando investigou = enviar(partida, "J1",
				atividade(AcaoPorto.ATIVIDADE_INVESTIGAR_RUMOR));
		assertTrue(investigou.aplicado());
		assertFalse(investigou.resultado().getBoolean("sucesso").orElse(true));
		assertTrue(partida.rumorDe("J1").isEmpty(), "rumor falso é descartado");
		assertEquals(1, partida.preparacao().rumoresNoDescarte());
		assertEquals(0, partida.gloriaPublica("J1"));
		assertEquals(cartasAntes, partida.preparacao().cartasGloria("J1").size());
		assertEquals(8, partida.ouro("J1"));
	}

	@Test
	void limiteDeUmRumorDevolveRejeitadoAoBaralhoECoexisteComTesteDeAcaoDePorto() {
		Partida partida = FixtureFase08.partida();
		assertTrue(enviar(partida, "J1", atividade(AcaoPorto.ATIVIDADE_RUMOR)).aplicado());
		assertEquals("RUMOR-01", partida.rumorDe("J1").orElseThrow().id());
		int restantesAntes = partida.preparacao().cartasRestantes(TipoCarta.RUMOR);
		avancarParaProximoTurnoDeJ1(partida);

		Partida.ResultadoComando segundo = enviar(partida, "J1", atividade(AcaoPorto.ATIVIDADE_RUMOR));
		assertTrue(segundo.aplicado());
		assertTrue(segundo.resultado().getBoolean("escolhaPendente").orElse(false));
		assertEquals("J1", partida.decisaoPendente().jogadorId());
		assertEquals(java.util.List.of("RUMOR-01", "RUMOR-02"), partida.decisaoPendente().opcoes());
		assertFalse(partida.visaoPublicaPara("J2").paraJson().toString().contains("RUMOR-02"));
		assertTrue(partida.visaoPrivadaPara("J2").paraJson().toString().contains("RUMOR-02") == false);

		assertTrue(enviar(partida, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_RESOLVER_DECISAO)
				.put("decisaoId", partida.decisaoPendente().id())
				.put("opcao", "RUMOR-02")
				.build()).aplicado());
		assertEquals("RUMOR-02", partida.rumorDe("J1").orElseThrow().id());
		assertEquals(restantesAntes, partida.preparacao().cartasRestantes(TipoCarta.RUMOR),
				"rumor rejeitado (RUMOR-01) volta ao baralho");
	}

	@Test
	void rumorEspecialFicaVisivelECoexisteComORumorSecreto() {
		Partida partida = FixtureFase08.partida();
		assertTrue(enviar(partida, "J1", atividade(AcaoPorto.ATIVIDADE_RUMOR)).aplicado());
		assertEquals("RUMOR-01", partida.rumorDe("J1").orElseThrow().id());
		avancarParaProximoTurnoDeJ1(partida);

		for (int i = 0; i < 3; i++) {
			assertTrue(partida.preparacao().comprarCarta(TipoCarta.RUMOR).isPresent(),
					"descarta RUMOR-02..04 para alcançar o rumor especial de teste");
		}
		Partida.ResultadoComando especial = enviar(partida, "J1", atividade(AcaoPorto.ATIVIDADE_RUMOR));
		assertTrue(especial.aplicado());
		assertTrue(especial.resultado().getBoolean("rumorEspecial").orElse(false));
		assertFalse(especial.resultado().getBoolean("escolhaPendente").orElse(false));
		assertTrue(partida.decisaoPendente() == null, "rumor especial não abre escolha de limite");
		assertEquals("RUMOR-01", partida.rumorDe("J1").orElseThrow().id(),
				"rumor secreto atual é preservado");
		assertEquals(1, partida.rumoresVisiveisDe("J1").size());
		assertEquals("RUMOR-05", partida.rumoresVisiveisDe("J1").get(0).id());
		assertTrue(partida.visaoPublicaPara("J2").paraJson().toString().contains("RUMOR-05"),
				"rumor especial mantido visível aparece na visão pública");
		assertTrue(partida.visaoPrivadaPara("J1").paraJson().toString().contains("RUMOR-05"));
		assertEquals(6, partida.ouro("J1"), "10 iniciais − 2 do primeiro rumor − 2 do especial");
	}

	@Test
	void investigacaoNoMarValidaLocalEAcaoERevelaSomenteQuandoExigido() {
		Partida partida = FixtureFase08.partida();
		assertTrue(enviar(partida, "J1", atividade(AcaoPorto.ATIVIDADE_RUMOR)).aplicado());
		avancarParaProximoTurnoDeJ1(partida);
		assertTrue(enviar(partida, "J1", atividade(AcaoPorto.ATIVIDADE_RUMOR)).aplicado());
		assertTrue(enviar(partida, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_RESOLVER_DECISAO)
				.put("decisaoId", partida.decisaoPendente().id())
				.put("opcao", "RUMOR-02")
				.build()).aplicado());

		RegraJogoException acaoErrada = recusar(partida, "J1", atividade(AcaoPorto.ATIVIDADE_INVESTIGAR_RUMOR));
		assertEquals(RegraJogoException.RUMOR_ACAO_INVALIDA, acaoErrada.codigo());
		RegraJogoException localErrado = recusar(partida, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_RASTREAR)
				.put("investigarRumor", true)
				.build());
		assertEquals(RegraJogoException.RUMOR_LOCAL_INVALIDO, localErrado.codigo());

		avancarParaProximoTurnoDeJ1(partida);
		assertTrue(enviar(partida, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_MOVER)
				.put("zona", "Z01")
				.build()).aplicado());
		assertEquals(2, partida.acoesRestantes());
		Partida.ResultadoComando investigou = enviar(partida, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_RASTREAR)
				.put("investigarRumor", true)
				.build());
		assertTrue(investigou.aplicado());
		assertTrue(investigou.resultado().getBoolean("sucesso").orElse(false));
		assertFalse(investigou.resultado().getBoolean("cartaRevelada").orElse(true));
		assertTrue(partida.rumorDe("J1").isEmpty());
		assertEquals(1, partida.gloriaPublica("J1"));
		assertEquals(2, partida.preparacao().cartasGloria("J1").size());
		String publica = partida.visaoPublicaPara("J2").paraJson().toString();
		assertFalse(publica.contains("RUMOR-02"), "rumor sem revelação obrigatória não aparece na visão pública");
		assertFalse(publica.contains("Rumor de mar"), "texto do rumor não vaza na visão pública");
		assertEquals(1, partida.acoesRestantes(), "investigar por Rastrear consome a ação");
	}
}
