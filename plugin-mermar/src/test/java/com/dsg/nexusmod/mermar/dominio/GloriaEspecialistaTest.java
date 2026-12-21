package com.dsg.nexusmod.mermar.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;

class GloriaEspecialistaTest {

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

	private static JsonObject usarCarta(String id) {
		return JsonObject.builder()
				.put("acao", Partida.ACAO_USAR_CARTA_GLORIA)
				.put("carta", id)
				.build();
	}

	private static JsonObject especialista(String id) {
		return JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_ESPECIALISTA)
				.put("carta", id)
				.build();
	}

	private static Carta cartaGloria(Catalogo catalogo, String id) {
		return catalogo.cartas(TipoCarta.GLORIA).stream().filter(carta -> carta.id().equals(id)).findFirst()
				.orElseThrow();
	}

	@Test
	void quintaCartaExigeDescarteAntesDeUsarQualquerCarta() {
		Partida partida = FixtureFase08.partida();
		for (int i = 0; i < 3; i++) {
			assertTrue(partida.concederGloriaPublica("J1", MotivoGloria.VENDA_DEMANDA));
		}
		assertEquals(4, partida.preparacao().cartasGloria("J1").size());
		assertNull(partida.decisaoPendente());

		assertTrue(partida.concederGloriaPublica("J1", MotivoGloria.VENDA_DEMANDA));
		assertEquals(5, partida.preparacao().cartasGloria("J1").size());
		Partida.DecisaoPendente decisao = partida.decisaoPendente();
		assertTrue(decisao != null);
		assertEquals("J1", decisao.jogadorId());
		assertEquals(5, decisao.opcoes().size());
		String publica = partida.visaoPublicaPara("J2").paraJson().toString();
		for (String opcao : decisao.opcoes()) {
			assertFalse(publica.contains(opcao), "opções de descarte são privadas: " + opcao);
		}
		assertTrue(partida.visaoPrivadaPara("J1").paraJson().getObject("decisaoPendente").isPresent());
		assertFalse(partida.visaoPrivadaPara("J2").paraJson().toString().contains("Mão de glória"));

		RegraJogoException bloqueada = recusar(partida, "J1", usarCarta("GLORIA-03"));
		assertEquals(RegraJogoException.AGUARDANDO_DECISAO, bloqueada.codigo());
		assertEquals(5, partida.preparacao().cartasGloria("J1").size(), "carta não foi usada antes do descarte");

		String descartar = decisao.opcoes().get(0);
		assertTrue(enviar(partida, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_RESOLVER_DECISAO)
				.put("decisaoId", decisao.id())
				.put("opcao", descartar)
				.build()).aplicado());
		assertNull(partida.decisaoPendente());
		assertEquals(4, partida.preparacao().cartasGloria("J1").size());
		assertEquals(1, partida.preparacao().cartasGloriaNoDescarte());

		Partida.ResultadoComando usou = enviar(partida, "J1", usarCarta("GLORIA-03"));
		assertTrue(usou.aplicado());
		assertEquals(2, usou.resultado().getNumber("acoesAdicionais").orElseThrow().intValue());
		assertEquals(5, partida.acoesRestantes(), "sucesso em Navegação concede ações adicionais");
		assertEquals(3, partida.preparacao().cartasGloria("J1").size());
		assertEquals(2, partida.preparacao().cartasGloriaNoDescarte());
	}

	@Test
	void janelasForaEDuranteCombateSaoRespeitadas() {
		Partida partida = FixtureFase08.partida();
		partida.definirContextoUso(ContextoUso.COMBATE_NAVAL);
		RegraJogoException foraDeCombateNoCombate = recusar(partida, "J1", usarCarta("GLORIA-01"));
		assertEquals(RegraJogoException.JANELA_INVALIDA, foraDeCombateNoCombate.codigo());

		partida.definirContextoUso(ContextoUso.FORA_COMBATE);
		Carta combate = cartaGloria(partida.preparacao().catalogo(), "GLORIA-02");
		partida.preparacao().adicionarCartaGloria("J1", combate);
		RegraJogoException combateForaDeCombate = recusar(partida, "J1", usarCarta("GLORIA-02"));
		assertEquals(RegraJogoException.JANELA_INVALIDA, combateForaDeCombate.codigo());
		assertEquals(2, partida.preparacao().cartasGloria("J1").size(), "carta não foi descartada na recusa");

		partida.definirContextoUso(ContextoUso.COMBATE_NAVAL);
		Partida.ResultadoComando usou = enviar(partida, "J1", usarCarta("GLORIA-02"));
		assertTrue(usou.aplicado());
		assertEquals("NAVEGAR_PERFEITAMENTE", usou.resultado().getString("efeito").orElse(""));
		assertEquals(1, partida.preparacao().cartasGloria("J1").size());
	}

	@Test
	void efeitoNaoConfirmadoFicaBloqueadoEIdentificado() {
		Partida partida = FixtureFase08.partida();
		Carta placeholder = cartaGloria(partida.preparacao().catalogo(), "GLORIA-11");
		partida.preparacao().adicionarCartaGloria("J1", placeholder);
		RegraJogoException bloqueada = recusar(partida, "J1", usarCarta("GLORIA-11"));
		assertEquals(RegraJogoException.EFEITO_PLACEHOLDER, bloqueada.codigo());
		assertTrue(bloqueada.getMessage().contains("GLORIA-11"));
		assertTrue(bloqueada.getMessage().contains("placeholder"));
		assertEquals(2, partida.preparacao().cartasGloria("J1").size());
		RegraJogoException naoPossuida = recusar(partida, "J1", usarCarta("GLORIA-02"));
		assertEquals(RegraJogoException.CARTA_NAO_POSSIDA, naoPossuida.codigo());
	}

	@Test
	void especialistaEExpostoPublicamenteENaoDuplicaTipo() {
		Partida partida = FixtureFase08.partida();
		Partida.ResultadoComando contratou = enviar(partida, "J1", especialista("GLORIA-07"));
		assertTrue(contratou.aplicado());
		assertTrue(contratou.resultado().getBoolean("contratado").orElse(false));
		List<Especialista> especialistas = partida.especialistasDe("J1");
		assertEquals(1, especialistas.size());
		assertEquals(TipoEspecialista.MEDICO_DO_NAVIO, especialistas.get(0).tipo());
		assertFalse(especialistas.get(0).efeitoConfirmado(), "efeito não confirmado fica marcado");
		RegraJogoException efeitoBloqueado = assertThrows(RegraJogoException.class,
				() -> especialistas.get(0).exigirEfeitoConfirmado());
		assertEquals(RegraJogoException.EFEITO_PLACEHOLDER, efeitoBloqueado.codigo());
		assertTrue(efeitoBloqueado.getMessage().contains("GLORIA-07"));
		String publica = partida.visaoPublicaPara("J2").paraJson().toString();
		assertTrue(publica.contains("GLORIA-07"));
		assertTrue(publica.contains("MEDICO_DO_NAVIO"));
		assertTrue(publica.contains("\"jogador\":\"J1\"") || publica.contains("J1"));

		avancarParaProximoTurnoDeJ1(partida);
		RegraJogoException duplicado = recusar(partida, "J1", especialista("GLORIA-09"));
		assertEquals(RegraJogoException.ESPECIALISTA_DUPLICADO, duplicado.codigo());
		assertTrue(enviar(partida, "J1", especialista("GLORIA-08")).aplicado());
		assertEquals(2, partida.especialistasDe("J1").size(), "tipos diferentes podem coexistir");
		RegraJogoException portoErrado = recusar(partida, "J1", especialista("GLORIA-10"));
		assertEquals(RegraJogoException.ESPECIALISTA_PORTO_INVALIDO, portoErrado.codigo());
		RegraJogoException placeholder = recusar(partida, "J1", especialista("GLORIA-99"));
		assertEquals(RegraJogoException.EFEITO_PLACEHOLDER, placeholder.codigo());
		assertTrue(placeholder.getMessage().contains("GLORIA-99"));
	}

	@Test
	void falhaNoTesteDeEspecialistaPermitePagarDoisOurosOuDesistir() {
		FaceDado[] falha = new FaceDado[] { FaceDado.UM, FaceDado.DOIS };
		Partida partida = FixtureFase08.partida(Dado.comResultadosFixos(falha));
		Partida.ResultadoComando tentativa = enviar(partida, "J1", especialista("GLORIA-07"));
		assertTrue(tentativa.aplicado());
		assertTrue(tentativa.resultado().getBoolean("escolhaPendente").orElse(false));
		assertTrue(partida.especialistasDe("J1").isEmpty());
		assertEquals(10, partida.ouro("J1"));
		assertEquals(List.of(Partida.OPCAO_PAGAR_DOIS, Partida.OPCAO_DESISTIR),
				partida.decisaoPendente().opcoes());

		assertTrue(enviar(partida, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_RESOLVER_DECISAO)
				.put("decisaoId", partida.decisaoPendente().id())
				.put("opcao", Partida.OPCAO_PAGAR_DOIS)
				.build()).aplicado());
		assertEquals(1, partida.especialistasDe("J1").size());
		assertEquals(8, partida.ouro("J1"), "falha permite pagar 2 ouros pela contratação");
		assertTrue(partida.visaoPublicaPara("J2").paraJson().toString().contains("GLORIA-07"));

		Partida outra = FixtureFase08.partida(Dado.comResultadosFixos(falha));
		assertTrue(enviar(outra, "J1", especialista("GLORIA-07")).aplicado());
		assertTrue(enviar(outra, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_RESOLVER_DECISAO)
				.put("decisaoId", outra.decisaoPendente().id())
				.put("opcao", Partida.OPCAO_DESISTIR)
				.build()).aplicado());
		assertTrue(outra.especialistasDe("J1").isEmpty());
		assertEquals(10, outra.ouro("J1"));
	}

	@Test
	void auditoriaDeCatalogoClassificaEfeitosComoConfirmadosOuPlaceholder() {
		Catalogo real = Catalogo.carregar();
		assertTrue(real.cartas().stream().allMatch(Carta::placeholder),
				"catálogo oficial continua integralmente marcado como placeholder");
		assertTrue(real.cartas().stream().allMatch(carta -> carta.detalhes().placeholder()
				&& !carta.detalhes().possuiEfeitoConfirmado()));

		Catalogo fixture = FixtureFase08.catalogoTeste();
		assertTrue(fixture.cartas().stream().allMatch(this::classificado));
		assertTrue(fixture.cartas(TipoCarta.GLORIA).stream()
				.anyMatch(carta -> carta.detalhes().possuiEfeitoConfirmado()));
		assertTrue(fixture.cartas(TipoCarta.MISSAO).stream().anyMatch(Carta::placeholder));
	}

	private boolean classificado(Carta carta) {
		if (carta.placeholder()) {
			return true;
		}
		DetalhesCarta detalhes = carta.detalhes();
		if (detalhes.placeholder()) {
			return true;
		}
		if (!detalhes.possuiEfeitoConfirmado()) {
			return true;
		}
		return EfeitoCarta.MISSAO_PADRAO.equals(detalhes.efeito().codigo())
				|| EfeitoCarta.RUMOR_PADRAO.equals(detalhes.efeito().codigo())
				|| EfeitoCarta.NAVEGAR_PERFEITAMENTE.equals(detalhes.efeito().codigo());
	}
}
