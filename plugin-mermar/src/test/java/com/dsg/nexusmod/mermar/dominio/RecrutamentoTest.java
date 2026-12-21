package com.dsg.nexusmod.mermar.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;

class RecrutamentoTest {

	private static Partida.ResultadoComando enviar(Partida partida, String jogador, JsonObject comando) {
		return partida.aplicarComando(jogador, partida.ultimaSequencia(jogador) + 1, comando);
	}

	private static RegraJogoException recusar(Partida partida, String jogador, JsonObject comando) {
		return assertThrows(RegraJogoException.class,
				() -> partida.aplicarComando(jogador, partida.ultimaSequencia(jogador) + 1, comando));
	}

	private static JsonObject recrutar(Integer tripulantes) {
		JsonObject.Builder builder = JsonObject.builder()
				.put("acao", Partida.ACAO_PORTO)
				.put("atividade", AcaoPorto.ATIVIDADE_RECRUTAR);
		if (tripulantes != null) {
			builder.put("tripulantes", BigDecimal.valueOf(tripulantes));
		}
		return builder.build();
	}

	private static void definir(Partida partida, String jogador, int tripulacaoAtual, int ouro) {
		partida.definirEstadoPrivado(jogador, JsonObject.builder()
				.put("tripulacaoAtual", BigDecimal.valueOf(tripulacaoAtual))
				.put("ouro", BigDecimal.valueOf(ouro))
				.build());
	}

	private static Partida comTeste(FaceDado... faces) {
		return FixtureFase07.partida(Dado.comResultadosFixos(faces));
	}

	@Test
	void sucessoNoTesteDeLiderancaCompletaATripulacaoAteACapacidadeSemCusto() {
		Partida partida = comTeste(FaceDado.SUCESSO_1, FaceDado.UM);
		definir(partida, "J1", 0, 10);

		Partida.ResultadoComando recrutou = enviar(partida, "J1", recrutar(null));
		assertTrue(recrutou.aplicado());
		assertTrue(recrutou.resultado().getBoolean("sucesso").orElse(false));
		assertEquals(2, recrutou.resultado().getNumber("contratados").orElseThrow().intValue());
		assertEquals(0, recrutou.resultado().getNumber("custo").orElseThrow().intValue());
		assertEquals(2, partida.tripulacaoAtual("J1"));
		assertEquals(10, partida.ouro("J1"));
		assertEquals(1, partida.testesPericia().size());
		assertEquals(Pericia.LIDERANCA, partida.testesPericia().get(0).pericia());
		assertTrue(partida.testesPericia().get(0).sucesso());
		assertTrue(partida.visaoPublicaPara("J1").paraJson().getArray("testesPericia").orElseThrow().toString()
				.contains("LIDERANCA"));
	}

	@Test
	void falhaNoTestePermiteContratacaoPorDoisOurosPorTripulante() {
		Partida partida = comTeste(FaceDado.UM, FaceDado.DOIS);
		definir(partida, "J1", 0, 10);

		Partida.ResultadoComando recrutou = enviar(partida, "J1", recrutar(null));
		assertTrue(recrutou.aplicado());
		assertFalse(recrutou.resultado().getBoolean("sucesso").orElse(true));
		assertEquals(2, recrutou.resultado().getNumber("contratados").orElseThrow().intValue());
		assertEquals(4, recrutou.resultado().getNumber("custo").orElseThrow().intValue());
		assertEquals(2, partida.tripulacaoAtual("J1"));
		assertEquals(6, partida.ouro("J1"));
		assertFalse(partida.testesPericia().get(0).sucesso());
	}

	@Test
	void falhaComOuroLimitadoContrataSomenteOQuePodePagar() {
		Partida partida = comTeste(FaceDado.UM, FaceDado.DOIS);
		definir(partida, "J1", 0, 3);

		Partida.ResultadoComando recrutou = enviar(partida, "J1", recrutar(null));
		assertTrue(recrutou.aplicado());
		assertEquals(1, recrutou.resultado().getNumber("contratados").orElseThrow().intValue());
		assertEquals(2, recrutou.resultado().getNumber("custo").orElseThrow().intValue());
		assertEquals(1, partida.tripulacaoAtual("J1"));
		assertEquals(1, partida.ouro("J1"));
	}

	@Test
	void sucessoEDescansoRespeitamTetoDaCapacidade() {
		Partida sucesso = comTeste(FaceDado.SUCESSO_1, FaceDado.UM);
		definir(sucesso, "J1", 1, 10);
		Partida.ResultadoComando recrutou = enviar(sucesso, "J1", recrutar(null));
		assertEquals(1, recrutou.resultado().getNumber("contratados").orElseThrow().intValue());
		assertEquals(2, sucesso.tripulacaoAtual("J1"));
		assertEquals(10, sucesso.ouro("J1"));

		Partida pedidoInvalido = comTeste(FaceDado.SUCESSO_1, FaceDado.UM);
		definir(pedidoInvalido, "J1", 1, 10);
		RegraJogoException excesso = recusar(pedidoInvalido, "J1", recrutar(2));
		assertEquals(RegraJogoException.LIMITE_TRIPULACAO, excesso.codigo());
		assertEquals(1, pedidoInvalido.tripulacaoAtual("J1"));
		assertTrue(pedidoInvalido.testesPericia().isEmpty(), "recusa não realiza o teste");
		assertEquals(10, pedidoInvalido.ouro("J1"));

		Partida lotada = comTeste(FaceDado.SUCESSO_1, FaceDado.UM);
		definir(lotada, "J1", 2, 10);
		Partida.ResultadoComando semVaga = enviar(lotada, "J1", recrutar(null));
		assertTrue(semVaga.aplicado());
		assertEquals(0, semVaga.resultado().getNumber("contratados").orElseThrow().intValue());
		assertEquals(2, lotada.tripulacaoAtual("J1"));
		assertEquals(10, lotada.ouro("J1"));
	}

	@Test
	void recrutarSoPodeSerRealizadoUmaVezNaAcaoDePorto() {
		Partida partida = comTeste(FaceDado.SUCESSO_1, FaceDado.UM, FaceDado.SUCESSO_1, FaceDado.UM);
		definir(partida, "J1", 0, 10);
		assertTrue(enviar(partida, "J1", recrutar(null)).aplicado());

		RegraJogoException repetida = recusar(partida, "J1", recrutar(null));
		assertEquals(RegraJogoException.ATIVIDADE_REPETIDA, repetida.codigo());
		assertEquals(1, partida.testesPericia().size());
		assertEquals(2, partida.acoesRestantes(), "atividades da mesma ação de porto não consomem nova ação");
	}
}
