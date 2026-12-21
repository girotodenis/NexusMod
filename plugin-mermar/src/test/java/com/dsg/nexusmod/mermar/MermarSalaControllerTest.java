package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JPanel;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.Sala;
import com.dsg.nexusmod.mermar.dominio.SalaSnapshot;
import com.dsg.nexusmod.mermar.rede.BarramentoRede;
import com.dsg.nexusmod.mermar.rede.ConfiguracaoRede;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

class MermarSalaControllerTest {

	private static MermarEstadoJogo estadoSincrono() {
		return new MermarEstadoJogo(Catalogo.carregar(), ConfiguracaoRede.carregar(),
				new BarramentoRede(Runnable::run));
	}

	private static SalaSnapshot salaAguardando() {
		return new SalaSnapshot("SALA-1", "Sala Teste", Sala.Estado.AGUARDANDO, 2, 5, false, "J1",
				List.of(new SalaSnapshot.Participante("J1", "Ana", true, false, true),
						new SalaSnapshot.Participante("J2", "Beto", false, false, true)));
	}

	@Test
	void painelContemSalaPanelSemEscolhaDeEmbarcacao() {
		MermarSalaController controller = new MermarSalaController(estadoSincrono());
		JPanel panel = controller.getPanel();

		assertNotNull(controller.salaPanel());
		assertTrue(contem(panel, SalaPanel.class));
		assertFalse(contemBotao(panel, "Escolher Escuna"));
		assertFalse(contemBotao(panel, "Escolher Caravela"));
		assertTrue(contemCheckBox(panel, "Modo teste: Jogador 2 automático (sempre passa a vez)"));
		controller.salaPanel(); // acesso de pacote exposto para testes
	}

	@Test
	void onInitIniciaPainelAplicaCacheEOnDisposeParaIdempotente() {
		MermarEstadoJogo estado = estadoSincrono();
		estado.rede().barramento().publicar(new Envelope(TipoMensagem.ESTADO_SALA, "SALA-1", "J1", 1,
				salaAguardando().paraJson()));
		MermarSalaController controller = new MermarSalaController(estado);
		UiHostFake host = new UiHostFake();

		controller.onInit(host);
		assertTrue(controller.salaPanel().ouvindo());
		assertTrue(controller.salaPanel().lobbyVisivel(), "estado de sala em cache deve ser reaplicado");
		assertTrue(controller.salaPanel().tituloLobby().contains("Sala Teste"));

		controller.onInit(host);
		controller.onDispose();
		assertFalse(controller.salaPanel().ouvindo());
		controller.onDispose();
		assertFalse(controller.salaPanel().ouvindo());
		estado.encerrar();
	}

	@Test
	void onInitFechaPaineisMermarVisiveis() {
		MermarEstadoJogo estado = estadoSincrono();
		MermarSalaController controller = new MermarSalaController(estado);
		UiHostFake host = new UiHostFake();
		estado.definirPainelAcoesVisivel(true);

		controller.onInit(host);

		assertEquals(1, host.fechamentos);
		assertFalse(estado.painelAcoesVisivel());
		controller.onDispose();
		estado.encerrar();
	}

	private static boolean contem(Container raiz, Class<?> tipo) {
		for (Component componente : raiz.getComponents()) {
			if (tipo.isInstance(componente)) {
				return true;
			}
			if (componente instanceof Container container && contem(container, tipo)) {
				return true;
			}
		}
		return false;
	}

	private static boolean contemBotao(Container raiz, String texto) {
		for (Component componente : raiz.getComponents()) {
			if (componente instanceof JButton botao && texto.equals(botao.getText())) {
				return true;
			}
			if (componente instanceof Container container && contemBotao(container, texto)) {
				return true;
			}
		}
		return false;
	}

	private static boolean contemCheckBox(Container raiz, String texto) {
		for (Component componente : raiz.getComponents()) {
			if (componente instanceof JCheckBox caixa && texto.equals(caixa.getText())) {
				return true;
			}
			if (componente instanceof Container container && contemCheckBox(container, texto)) {
				return true;
			}
		}
		return false;
	}
}
