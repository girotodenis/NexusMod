package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import javax.swing.JPanel;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.ConfiguracaoRede;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

class MermarTelaControllerTest {

	private static MermarEstadoJogo estadoSincrono() {
		return new MermarEstadoJogo(Catalogo.carregar(), ConfiguracaoRede.carregar(),
				new BarramentoRede(Runnable::run));
	}

	private static JsonObject payloadPartida() {
		return JsonObject.builder()
				.put("visaoPublica", JsonObject.builder()
						.put("estado", "EM_ANDAMENTO")
						.put("jogadorAtivo", "J1")
						.put("acoesRestantes", BigDecimal.valueOf(1))
						.put("tabuleiro", JsonObject.builder()
								.put("mapaPlaceholder", true)
								.put("zonas", com.dsg.nexusmod.json.JsonArray.empty())
								.put("portos", com.dsg.nexusmod.json.JsonArray.empty())
								.build())
						.build())
				.put("visaoPrivada", JsonObject.builder().put("jogador", "J1").build())
				.build();
	}

	@Test
	void timerIniciaEmOnInitEParaEmOnDispose() {
		MermarTelaController controller = new MermarTelaController();
		assertFalse(controller.tabuleiro().isAnimando());

		controller.onInit(new UiHostFake());
		assertTrue(controller.tabuleiro().isAnimando());

		controller.onDispose();
		assertFalse(controller.tabuleiro().isAnimando());
	}

	@Test
	void timerParaEmOnHide() {
		MermarTelaController controller = new MermarTelaController();
		controller.onInit(new UiHostFake());
		assertTrue(controller.tabuleiro().isAnimando());

		controller.onHide();
		assertFalse(controller.tabuleiro().isAnimando());
	}

	@Test
	void telaContemSomenteTabuleiroERodapeSemPaineisFixos() {
		MermarTelaController controller = new MermarTelaController();
		JPanel panel = controller.getPanel();

		assertSame(panel, controller.getPanel());
		assertSame(controller.tabuleiro().getParent(), panel);
		assertFalse(contem(panel, SalaPanel.class));
		assertFalse(contem(panel, AcoesPanel.class));
		assertFalse(contem(panel, InformacoesPanel.class));
		assertNotNull(controller.statusLabel());
		assertTrue(controller.statusLabel().getText().contains("Sala de rede local"));
	}

	@Test
	void onInitAbrePainelDeAcoesEOnHideFechaPainelMermarVisivel() {
		MermarEstadoJogo estado = estadoSincrono();
		MermarTelaController controller = new MermarTelaController(estado);
		UiHostFake host = new UiHostFake();

		controller.onInit(host);
		assertTrue(host.abertos.contains(MermarPaineis.ACOES), "Jogo deve abrir o painel lateral fixo de ações");

		estado.definirPainelAcoesVisivel(true);
		controller.onHide();
		assertEquals(1, host.fechamentos);
		assertFalse(estado.painelAcoesVisivel());
		estado.encerrar();
	}

	@Test
	void estadoPartidaAtualizaTabuleiroECacheSobreviveAReabertura() {
		MermarEstadoJogo estado = estadoSincrono();
		MermarTelaController primeiro = new MermarTelaController(estado);
		primeiro.onInit(new UiHostFake());
		estado.rede().barramento().publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 1,
				payloadPartida()));
		assertTrue(primeiro.statusLabel().getText().startsWith("Mermar — protótipo"));
		assertNotNull(estado.ultimoEstadoPartida());
		primeiro.onDispose();

		MermarTelaController segundo = new MermarTelaController(estado);
		segundo.onInit(new UiHostFake());
		assertTrue(segundo.statusLabel().getText().startsWith("Mermar — protótipo"),
				"reabrir a tela deve rehidratar a última visão do tabuleiro");
		segundo.onDispose();
		estado.encerrar();
	}

	private static boolean contem(java.awt.Container raiz, Class<?> tipo) {
		for (java.awt.Component componente : raiz.getComponents()) {
			if (tipo.isInstance(componente)) {
				return true;
			}
			if (componente instanceof java.awt.Container container && contem(container, tipo)) {
				return true;
			}
		}
		return false;
	}
}
