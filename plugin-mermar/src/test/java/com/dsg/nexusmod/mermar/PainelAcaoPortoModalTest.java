package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import javax.swing.JButton;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.AcaoPorto;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.Partida;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

class PainelAcaoPortoModalTest {

	@SuppressWarnings("unchecked")
	private static <T extends Component> T achar(Container raiz, Class<T> tipo, String texto) {
		for (Component componente : raiz.getComponents()) {
			if (tipo.isInstance(componente)) {
				if (componente instanceof JButton botao && texto.equals(botao.getText())) {
					return (T) botao;
				}
			}
			if (componente instanceof Container container) {
				T encontrado = achar(container, tipo, texto);
				if (encontrado != null) {
					return encontrado;
				}
			}
		}
		return null;
	}

	private static JsonObject payloadPorto(String jogadorAtivo) {
		return JsonObject.builder()
				.put("visaoPublica", JsonObject.builder()
						.put("estado", "EM_ANDAMENTO")
						.put("jogadorAtivo", jogadorAtivo)
						.put("acoesRestantes", BigDecimal.valueOf(3))
						.put("posicoes", JsonObject.builder()
								.put("J1", JsonObject.builder()
										.put("zona", "Z01").put("porto", "P01").put("local", "PORTO").build())
								.build())
						.put("missoes", JsonArray.of(JsonObject.builder()
								.put("id", "MIS-1").put("status", "ATIVA").put("texto", "Levar carga").build()))
						.build())
				.put("visaoPrivada", JsonObject.builder()
						.put("jogador", "J1")
						.put("recursos", JsonObject.builder()
								.put("ouro", BigDecimal.valueOf(20))
								.build())
						.put("porto", JsonObject.builder()
								.put("porto", "P01")
								.put("compraEmAndamento", false)
								.put("vendasBloqueadas", false)
								.put("atividadesUtilizadas", JsonArray.empty())
								.build())
						.build())
				.build();
	}

	private static JsonObject aguardarComando(List<JsonObject> enviados, Predicate<JsonObject> condicao) {
		long prazo = System.nanoTime() + 2_000_000_000L;
		while (System.nanoTime() < prazo) {
			for (JsonObject comando : enviados) {
				if (condicao.test(comando)) {
					return comando;
				}
			}
			try {
				Thread.sleep(5);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new AssertionError(e);
			}
		}
		throw new AssertionError("Comando não enviado; enviados=" + enviados);
	}

	@Test
	void modalMantemSomenteAsAbasDasOutrasAtividadesESelecaoInicialSegueAtividade() {
		PainelAcaoPortoModal estaleiro = new PainelAcaoPortoModal(Catalogo.carregar(), comando -> {
		}, AcaoPorto.ATIVIDADE_ESTALEIRO);
		assertEquals(3, estaleiro.abas().getTabCount());
		assertEquals("Estaleiro", estaleiro.abas().getTitleAt(0));
		assertEquals("Tripulação/Missão/Rumor", estaleiro.abas().getTitleAt(1));
		assertEquals("Especialista/Ouro", estaleiro.abas().getTitleAt(2));
		assertEquals(PainelAcaoPortoModal.ABA_ESTALEIRO, estaleiro.abas().getSelectedIndex());

		PainelAcaoPortoModal rumor = new PainelAcaoPortoModal(Catalogo.carregar(), comando -> {
		}, AcaoPorto.ATIVIDADE_RUMOR);
		assertEquals(PainelAcaoPortoModal.ABA_TRIPULACAO, rumor.abas().getSelectedIndex());

		PainelAcaoPortoModal enterro = new PainelAcaoPortoModal(Catalogo.carregar(), comando -> {
		}, AcaoPorto.ATIVIDADE_ENTERRAR_OURO);
		assertEquals(PainelAcaoPortoModal.ABA_ESPECIALISTA, enterro.abas().getSelectedIndex());
	}

	@Test
	void abrirModalNaoEnviaComandoENaoConfirmaOperacao() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		PainelAcaoPortoModal painel = new PainelAcaoPortoModal(Catalogo.carregar(), enviados::add,
				AcaoPorto.ATIVIDADE_RUMOR);
		painel.atualizar(payloadPorto("J1"));

		assertTrue(enviados.isEmpty(), "abrir a modal não pode enviar comando");
		assertFalse(painel.operacaoConfirmada());
		assertTrue(painel.textoStatus().contains("P01"));
		assertTrue(painel.textoFeedback().toLowerCase().contains("cancela"));
	}

	@Test
	void recrutarEnviaComandoDeAtividadeDoPorto() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		PainelAcaoPortoModal painel = new PainelAcaoPortoModal(Catalogo.carregar(), enviados::add,
				AcaoPorto.ATIVIDADE_RECRUTAR);
		painel.atualizar(payloadPorto("J1"));

		JButton recrutar = achar(painel, JButton.class, "Recrutar");
		assertNotNull(recrutar);
		assertTrue(recrutar.isEnabled());
		recrutar.doClick();

		JsonObject comando = aguardarComando(enviados,
				enviado -> AcaoPorto.ATIVIDADE_RECRUTAR.equals(enviado.getString("atividade").orElse("")));
		assertEquals(Partida.ACAO_PORTO, comando.getString("acao").orElse(""));
	}

	@Test
	void foraDaVezControlesFicamDesabilitados() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		PainelAcaoPortoModal painel = new PainelAcaoPortoModal(Catalogo.carregar(), enviados::add,
				AcaoPorto.ATIVIDADE_RECRUTAR);
		painel.atualizar(payloadPorto("J2"));

		JButton recrutar = achar(painel, JButton.class, "Recrutar");
		JButton estaleiro = achar(painel, JButton.class, "Executar estaleiro");
		assertNotNull(recrutar);
		assertNotNull(estaleiro);
		assertFalse(recrutar.isEnabled());
		assertFalse(estaleiro.isEnabled());
		recrutar.doClick();
		estaleiro.doClick();
		assertTrue(enviados.isEmpty());
	}

	@Test
	void resultadoAplicadoAtualizaFeedbackEMarcaOperacaoConfirmada() {
		PainelAcaoPortoModal painel = new PainelAcaoPortoModal(Catalogo.carregar(), comando -> {
		}, AcaoPorto.ATIVIDADE_RUMOR);
		painel.atualizar(payloadPorto("J1"));
		JsonObject payload = JsonObject.builder()
				.put("aplicado", true)
				.put("duplicado", false)
				.put("resultado", JsonObject.builder().put("detalhe", "Rumor obtido").build())
				.build();
		painel.aoReceber(new Envelope(TipoMensagem.RESULTADO_COMANDO, "P1", "J1", 1, payload));

		assertTrue(painel.operacaoConfirmada());
		assertEquals("Rumor obtido", painel.textoFeedback());
		assertFalse(painel.textoStatus().isBlank());
	}
}
