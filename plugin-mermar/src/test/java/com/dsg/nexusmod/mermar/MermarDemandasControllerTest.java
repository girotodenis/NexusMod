package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import javax.swing.JScrollPane;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.ConfiguracaoRede;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

class MermarDemandasControllerTest {

	private static MermarEstadoJogo estadoSincrono() {
		return new MermarEstadoJogo(Catalogo.carregar(), ConfiguracaoRede.carregar(),
				new BarramentoRede(Runnable::run));
	}

	private static com.dsg.nexusmod.json.JsonObject partida(String zona, String mercadoria) {
		return DemandasPanelTest.payloadPartida("EM_ANDAMENTO",
				List.of(DemandasPanelTest.zona(zona, "Nassau", true, "INGLATERRA")),
				List.of(DemandasPanelTest.porto("P01", "Nassau", zona, "INGLATERRA",
						DemandasPanelTest.demandaRevelada(mercadoria, "Demanda", true))));
	}

	@Test
	void onInitAplicaCacheESincronizaPartidaAteEsconder() {
		MermarEstadoJogo estado = estadoSincrono();
		estado.rede().barramento().publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 1,
				partida("Z01", "ACUCAR")));

		MermarDemandasController controller = new MermarDemandasController(estado);
		assertTrue(controller.getPanel().getComponent(0) instanceof JScrollPane);

		controller.onInit();
		DemandasPanel painel = controller.demandasPanel();
		assertSame(painel, controller.demandasPanel());
		assertEquals(1, painel.totalLinhas());
		assertEquals("Açúcar", painel.linha("Z01").demandaNome());
		assertTrue(painel.linha("Z01").demandaVisivel());

		estado.rede().barramento().publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 2,
				partida("Z01", "RUM")));
		assertEquals("Rum", painel.linha("Z01").demandaNome());

		controller.onChange();
		controller.onHide();
		estado.rede().barramento().publicar(new Envelope(TipoMensagem.ESTADO_PARTIDA, "P1", "J1", 3,
				partida("Z01", "TABACO")));
		assertEquals("Rum", painel.linha("Z01").demandaNome(),
				"após onHide o controller não deve mais receber atualizações");

		controller.onInit();
		assertEquals("Tabaco", painel.linha("Z01").demandaNome(), "nova abertura reaplica o cache atualizado");
		controller.onDispose();
		controller.onDispose();
		estado.encerrar();
	}

	@Test
	void semPartidaEmCacheMantemListaDeZonasDoCatalogo() {
		MermarEstadoJogo estado = estadoSincrono();
		MermarDemandasController controller = new MermarDemandasController(estado);

		controller.onInit();

		DemandasPanel painel = controller.demandasPanel();
		assertEquals(17, painel.totalLinhas());
		assertTrue(painel.textoResumo().contains("nenhuma partida ativa"));
		assertFalse(painel.linha("Z01").partidaAtiva());
		controller.onDispose();
		estado.encerrar();
	}
}
