package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.ConfiguracaoRede;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

class MermarInformacoesControllerTest {

	private static MermarEstadoJogo estadoSincrono() {
		return new MermarEstadoJogo(Catalogo.carregar(), ConfiguracaoRede.carregar(),
				new BarramentoRede(Runnable::run));
	}

	private static JsonObject payload(int rodada) {
		return JsonObject.builder()
				.put("visaoPublica", JsonObject.builder()
						.put("estado", "EM_ANDAMENTO")
						.put("rodada", BigDecimal.valueOf(rodada))
						.put("jogadorAtivo", "J1")
						.put("acoesRestantes", BigDecimal.valueOf(1))
						.build())
				.put("visaoPrivada", JsonObject.builder().put("jogador", "J1").build())
				.build();
	}

	@Test
	void onInitAplicaCacheERemoveOuvinteEmOnDispose() {
		MermarEstadoJogo estado = estadoSincrono();
		estado.rede().barramento().publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 1,
				payload(2)));
		MermarInformacoesController controller = new MermarInformacoesController(estado);

		controller.onInit();
		assertTrue(estado.painelInformacoesVisivel());
		assertTrue(controller.informacoesPanel().textoIndicadores().contains("Rodada: 2"));

		controller.onHide();
		assertFalse(estado.painelInformacoesVisivel());
		estado.rede().barramento().publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 2,
				payload(5)));
		assertTrue(controller.informacoesPanel().textoIndicadores().contains("Rodada: 2"),
				"painel oculto não deve continuar ouvindo o barramento");

		controller.onDispose();
		MermarInformacoesController reaberto = new MermarInformacoesController(estado);
		reaberto.onInit();
		assertTrue(reaberto.informacoesPanel().textoIndicadores().contains("Rodada: 5"),
				"reabrir deve rehidratar a última visão do cache");
		reaberto.onDispose();
		estado.encerrar();
	}

	@Test
	void semPartidaNoCacheLimpaPainel() {
		MermarEstadoJogo estado = estadoSincrono();
		MermarInformacoesController controller = new MermarInformacoesController(estado);
		controller.onInit();
		assertTrue(controller.informacoesPanel().textoIndicadores().contains("Sem partida iniciada"));
		controller.onDispose();
		estado.encerrar();
	}
}
