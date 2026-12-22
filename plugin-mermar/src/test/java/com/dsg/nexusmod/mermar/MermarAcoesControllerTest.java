package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.swing.JButton;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.ConfiguracaoRede;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

class MermarAcoesControllerTest {

	private static MermarEstadoJogo estadoSincrono() {
		return new MermarEstadoJogo(Catalogo.carregar(), ConfiguracaoRede.carregar(),
				new BarramentoRede(Runnable::run));
	}

	private static JsonObject payloadPreparacao(boolean revelada) {
		return JsonObject.builder()
				.put("visaoPublica", JsonObject.builder()
						.put("estado", "EM_ANDAMENTO")
						.put("jogadorAtivo", "J1")
						.put("acoesRestantes", BigDecimal.ZERO)
						.build())
				.put("visaoPrivada", JsonObject.builder().put("jogador", "J1").build())
				.put("preparacao", JsonObject.builder()
						.put("publica", JsonObject.builder()
								.put("revelada", revelada)
								.put("aguardandoEscolha", JsonArray.ofStrings(List.of("J1", "J2")))
								.build())
						.put("privada", JsonObject.builder()
								.put("decisaoPendente", JsonObject.builder()
										.put("descricao", "Escolha embarcação")
										.build())
								.build())
						.build())
				.build();
	}

	@Test
	void onInitAplicaEstadoEmCacheEMantemOuvinteUnico() {
		MermarEstadoJogo estado = estadoSincrono();
		estado.rede().barramento().publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 1,
				payloadPreparacao(false)));
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		AcoesPanel acoes = new AcoesPanel(enviados::add);
		MermarAcoesController controller = new MermarAcoesController(estado, acoes);

		controller.onInit();
		assertTrue(estado.painelAcoesVisivel());
		JButton escuna = botao(acoes, "Escuna");
		assertTrue(escuna != null && escuna.isEnabled(), "cache deve habilitar escolha pendente no card");
		assertTrue(acoes.cartasJogador().escolhaNavioVisivel());

		controller.onChange();
		controller.onHide();
		assertFalse(estado.painelAcoesVisivel());
		estado.rede().barramento().publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 2,
				payloadPreparacao(true)));
		assertTrue(escuna.isEnabled(),
				"após onHide o controller não deve mais receber atualizações");

		controller.onInit();
		assertFalse(escuna.isEnabled(), "estado revelado desabilita escolha");
		assertFalse(acoes.cartasJogador().escolhaNavioVisivel());
		controller.onDispose();
		controller.onDispose();
		assertFalse(estado.painelAcoesVisivel());
		estado.encerrar();
	}

	private static JButton botao(Container raiz, String texto) {
		for (Component componente : raiz.getComponents()) {
			if (componente instanceof JButton botao && texto.equals(botao.getText())) {
				return botao;
			}
			if (componente instanceof Container container) {
				JButton encontrado = botao(container, texto);
				if (encontrado != null) {
					return encontrado;
				}
			}
		}
		return null;
	}
}
