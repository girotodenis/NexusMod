package com.dsg.nexusmod.mermar.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;

class MissaoTest {

	private static Partida.ResultadoComando enviar(Partida partida, String jogador, JsonObject comando) {
		return partida.aplicarComando(jogador, partida.ultimaSequencia(jogador) + 1, comando);
	}

	private static RegraJogoException recusar(Partida partida, String jogador, JsonObject comando) {
		return assertThrows(RegraJogoException.class,
				() -> partida.aplicarComando(jogador, partida.ultimaSequencia(jogador) + 1, comando));
	}

	private static JsonObject missao(String operacao, String id) {
		JsonObject.Builder builder = JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_MISSAO)
				.put("missao", id);
		if (operacao != null) {
			builder.put("operacao", operacao);
		}
		return builder.build();
	}

	private static JsonObject passar() {
		return JsonObject.builder().put("acao", Partida.ACAO_PASSAR).build();
	}

	private static void avancarParaProximoTurnoDeJ1(Partida partida) {
		enviar(partida, "J1", passar());
		enviar(partida, "J2", passar());
		assertEquals("J1", partida.jogadorAtivo());
	}

	private static FaceDado[] falhas(int quantidade) {
		FaceDado[] faces = new FaceDado[quantidade];
		for (int i = 0; i < quantidade; i++) {
			faces[i] = i % 2 == 0 ? FaceDado.UM : FaceDado.DOIS;
		}
		return faces;
	}

	@Test
	void tentativaFrustradaMantemMissaoDisponivelEPermiteNovaTentativaNoProximoTurno() {
		FaceDado[] faces = new FaceDado[4];
		faces[0] = FaceDado.UM;
		faces[1] = FaceDado.DOIS;
		faces[2] = FaceDado.SUCESSO_1;
		faces[3] = FaceDado.SUCESSO_1;
		Partida partida = FixtureFase08.partida(Dado.comResultadosFixos(faces));
		assertEquals(2, partida.missoes().size());

		Partida.ResultadoComando falhou = enviar(partida, "J1", missao(null, "MISSAO-01"));
		assertTrue(falhou.aplicado());
		assertFalse(falhou.resultado().getBoolean("sucesso").orElse(true));
		assertTrue(falhou.resultado().getBoolean("missaoMantidaDisponivel").orElse(false));
		assertEquals(Missao.Status.DISPONIVEL,
				partida.missoes().stream().filter(m -> m.id().equals("MISSAO-01")).findFirst().orElseThrow()
						.status());
		assertTrue(partida.missaoDoJogador("J1").isEmpty());
		assertEquals(2, partida.missoes().size(), "tentativa frustrada não revela nova missão");
		assertEquals(2, partida.acoesRestantes());
		assertEquals(1, partida.testesPericia().size());

		RegraJogoException semOutraAcaoPorto = recusar(partida, "J1", missao(null, "MISSAO-01"));
		assertEquals(RegraJogoException.ATIVIDADE_REPETIDA, semOutraAcaoPorto.codigo());
		assertEquals(1, partida.testesPericia().size(), "recusa não repete a rolagem");

		avancarParaProximoTurnoDeJ1(partida);
		Partida.ResultadoComando sucesso = enviar(partida, "J1", missao(null, "MISSAO-01"));
		assertTrue(sucesso.aplicado());
		assertTrue(sucesso.resultado().getBoolean("sucesso").orElse(false));
		assertEquals("MISSAO-01", partida.missaoDoJogador("J1").orElseThrow().id());
		assertEquals(3, partida.missoes().size(), "nova missão é revelada ao reivindicar");
		assertTrue(partida.missoes().stream()
				.anyMatch(m -> m.id().equals("MISSAO-03") && m.status() == Missao.Status.DISPONIVEL));
		JsonObject publica = partida.visaoPublicaPara("J2").paraJson();
		assertTrue(publica.getArray("missoes").orElseThrow().toString().contains("MISSAO-01"));
		assertTrue(publica.getArray("missoes").orElseThrow().toString().contains("J1"));
		assertEquals("MISSAO-01", partida.visaoPrivadaPara("J1").paraJson().getObject("recursos")
				.flatMap(recursos -> recursos.getObject("missao"))
				.flatMap(missao -> missao.getString("id")).orElse(""));
	}

	@Test
	void conclusaoConcedeGloriaCartaEBeneficioConfirmado() {
		Partida partida = FixtureFase08.partida();
		assertTrue(enviar(partida, "J1", missao("REIVINDICAR", "MISSAO-01")).aplicado());
		int cartasAntes = partida.preparacao().cartasGloria("J1").size();
		avancarParaProximoTurnoDeJ1(partida);

		Partida.ResultadoComando concluiu = enviar(partida, "J1", missao("CONCLUIR", "MISSAO-01"));
		assertTrue(concluiu.aplicado());
		assertTrue(concluiu.resultado().getBoolean("gloriaGanha").orElse(false));
		assertEquals(10, concluiu.resultado().getNumber("ouroRecebido").orElseThrow().intValue());
		assertEquals(20, partida.ouro("J1"), "10 iniciais + 10 da missão");
		assertEquals(1, partida.gloriaPublica("J1"));
		assertEquals(cartasAntes + 1, partida.preparacao().cartasGloria("J1").size());
		assertTrue(partida.missaoDoJogador("J1").isEmpty());
		assertTrue(partida.registrosGloriaDe("J1").stream()
				.anyMatch(registro -> registro.motivo() == MotivoGloria.MISSAO_CONCLUIDA));

		RegraJogoException naoReivindicada = recusar(partida, "J1", missao("CONCLUIR", "MISSAO-03"));
		assertEquals(RegraJogoException.MISSAO_NAO_REIVINDICADA, naoReivindicada.codigo());
	}

	@Test
	void limiteDeUmaMissaoExigeEscolhaAoReivindicarNova() {
		Partida partida = FixtureFase08.partida();
		assertTrue(enviar(partida, "J1", missao(null, "MISSAO-01")).aplicado());
		avancarParaProximoTurnoDeJ1(partida);

		Partida.ResultadoComando segunda = enviar(partida, "J1", missao(null, "MISSAO-03"));
		assertTrue(segunda.aplicado());
		assertTrue(segunda.resultado().getBoolean("escolhaPendente").orElse(false));
		assertTrue(partida.decisaoPendente() != null);
		assertEquals("J1", partida.decisaoPendente().jogadorId());
		assertEquals(List.of("MISSAO-01", "MISSAO-03"), partida.decisaoPendente().opcoes());
		assertFalse(partida.visaoPublicaPara("J2").paraJson().toString().contains("Limite de uma missão"));

		Partida.ResultadoComando escolheu = enviar(partida, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_RESOLVER_DECISAO)
				.put("decisaoId", partida.decisaoPendente().id())
				.put("opcao", "MISSAO-03")
				.build());
		assertTrue(escolheu.aplicado());
		assertTrue(partida.decisaoPendente() == null);
		assertEquals("MISSAO-03", partida.missaoDoJogador("J1").orElseThrow().id());
		assertEquals(Missao.Status.DESCARTADA,
				partida.missoes().stream().filter(m -> m.id().equals("MISSAO-01")).findFirst().orElseThrow()
						.status());
		assertTrue(partida.missoes().stream().anyMatch(m -> m.id().equals("MISSAO-04") && m.placeholder()),
				"nova missão placeholder é revelada, mas identificada");
	}

	@Test
	void missaoPlaceholderFicaMarcadaEBloqueadaEmJogo() {
		Partida partida = FixtureFase08.partida();
		assertTrue(enviar(partida, "J1", missao(null, "MISSAO-01")).aplicado());
		avancarParaProximoTurnoDeJ1(partida);
		assertTrue(enviar(partida, "J1", missao(null, "MISSAO-03")).aplicado());
		assertTrue(enviar(partida, "J1", JsonObject.builder()
				.put("acao", Partida.ACAO_RESOLVER_DECISAO)
				.put("decisaoId", partida.decisaoPendente().id())
				.put("opcao", "MISSAO-03")
				.build()).aplicado());
		avancarParaProximoTurnoDeJ1(partida);

		RegraJogoException bloqueada = recusar(partida, "J1", missao(null, "MISSAO-04"));
		assertEquals(RegraJogoException.EFEITO_PLACEHOLDER, bloqueada.codigo());
		assertTrue(bloqueada.getMessage().contains("MISSAO-04"));
		assertTrue(bloqueada.getMessage().contains("placeholder"));

		Partida semConteudo = FixtureFase07.partida();
		RegraJogoException catalogoPlaceholder = recusar(semConteudo, "J1",
				missao(null, semConteudo.missoes().get(0).id()));
		assertEquals(RegraJogoException.EFEITO_PLACEHOLDER, catalogoPlaceholder.codigo());
	}

	@Test
	void requisitosEPortoDaMissaoSaoValidados() {
		Partida partida = FixtureFase08.partida(Dado.comResultadosFixos(falhas(4)));
		RegraJogoException inexistente = recusar(partida, "J1", missao(null, "MISSAO-999"));
		assertEquals(RegraJogoException.MISSAO_INVALIDA, inexistente.codigo());
		enviar(partida, "J1", passar());
		RegraJogoException porto = recusar(partida, "J2", missao(null, "MISSAO-01"));
		assertEquals(RegraJogoException.MISSAO_PORTO_INVALIDO, porto.codigo());
	}
}
