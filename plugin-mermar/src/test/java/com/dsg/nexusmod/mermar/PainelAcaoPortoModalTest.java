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
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.ListCellRenderer;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonString;
import com.dsg.nexusmod.json.JsonValue;
import com.dsg.nexusmod.mermar.dominio.AcaoPorto;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.Partida;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

class PainelAcaoPortoModalTest {

	@SuppressWarnings("unchecked")
	private static <T extends Component> T achar(Container raiz, Class<T> tipo, String nomeOuTexto) {
		for (Component componente : raiz.getComponents()) {
			if (tipo.isInstance(componente)) {
				if (componente instanceof JButton botao && nomeOuTexto.equals(botao.getText())) {
					return (T) botao;
				}
				if (componente instanceof JList<?> lista && nomeOuTexto.equals(lista.getName())) {
					return (T) lista;
				}
			}
			if (componente instanceof Container container) {
				T encontrado = achar(container, tipo, nomeOuTexto);
				if (encontrado != null) {
					return encontrado;
				}
			}
		}
		return null;
	}

	private static JsonObject payloadPorto(boolean comPorto, String jogadorAtivo) {
		JsonObject.Builder publica = JsonObject.builder()
				.put("estado", "EM_ANDAMENTO")
				.put("jogadorAtivo", jogadorAtivo)
				.put("acoesRestantes", BigDecimal.valueOf(3))
				.put("posicoes", JsonObject.builder()
						.put("J1", JsonObject.builder()
								.put("zona", "Z01").put("porto", "P01").put("local", "PORTO").build())
						.build())
				.put("missoes", JsonArray.of(JsonObject.builder()
						.put("id", "MIS-1").put("status", "ATIVA").put("texto", "Levar carga").build()));
		JsonObject.Builder privada = JsonObject.builder()
				.put("jogador", "J1")
				.put("recursos", JsonObject.builder()
						.put("ouro", BigDecimal.valueOf(20))
						.put("carga", JsonArray.of(JsonObject.builder()
								.put("id", "CARGA-1").put("mercadoria", "Rum").build()))
						.build());
		if (comPorto) {
			privada.put("porto", JsonObject.builder()
					.put("porto", "P01")
					.put("compraEmAndamento", false)
					.put("vendasBloqueadas", false)
					.put("atividadesUtilizadas", JsonArray.empty())
					.put("oferta", JsonArray.of(
							JsonObject.builder()
									.put("id", "OFERTA-1").put("mercadoria", "Açúcar")
									.put("quantidadeNaOferta", BigDecimal.ONE).build(),
							JsonObject.builder()
									.put("id", "OFERTA-2").put("mercadoria", "")
									.put("quantidadeNaOferta", BigDecimal.valueOf(4)).build()))
					.build());
		}
		return JsonObject.builder()
				.put("visaoPublica", publica.build())
				.put("visaoPrivada", privada.build())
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

	private static List<String> strings(JsonArray array) {
		return array.values().stream()
				.map(valor -> valor instanceof JsonString texto ? texto.value() : String.valueOf(valor.toJavaObject()))
				.toList();
	}

	@Test
	void abasCompraEVenderSaoAsDuasPrimeirasESelecaoInicialSegueAtividade() {
		PainelAcaoPortoModal compra = new PainelAcaoPortoModal(Catalogo.carregar(), comando -> {
		}, AcaoPorto.ATIVIDADE_COMPRAR);
		assertEquals("Compra", compra.abas().getTitleAt(0));
		assertEquals("Vender", compra.abas().getTitleAt(1));
		assertEquals(PainelAcaoPortoModal.ABA_COMPRA, compra.abas().getSelectedIndex());

		PainelAcaoPortoModal venda = new PainelAcaoPortoModal(Catalogo.carregar(), comando -> {
		}, AcaoPorto.ATIVIDADE_VENDER);
		assertEquals(PainelAcaoPortoModal.ABA_VENDER, venda.abas().getSelectedIndex());

		PainelAcaoPortoModal enterro = new PainelAcaoPortoModal(Catalogo.carregar(), comando -> {
		}, AcaoPorto.ATIVIDADE_ENTERRAR_OURO);
		assertEquals(PainelAcaoPortoModal.ABA_ESPECIALISTA, enterro.abas().getSelectedIndex());
	}

	@Test
	void abrirModalNaoEnviaComandoENaoConfirmaOperacao() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		PainelAcaoPortoModal painel = new PainelAcaoPortoModal(Catalogo.carregar(), enviados::add,
				AcaoPorto.ATIVIDADE_VENDER);
		painel.atualizar(payloadPorto(false, "J1"));

		assertTrue(enviados.isEmpty(), "abrir a modal não pode enviar comando");
		assertFalse(painel.operacaoConfirmada());
		assertTrue(painel.textoStatus().contains("P01"));
		assertTrue(painel.textoFeedback().toLowerCase().contains("cancela"));
	}

	@Test
	@SuppressWarnings({ "unchecked", "rawtypes" })
	void venderSelecionaCargaEEnviaComandoVender() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		PainelAcaoPortoModal painel = new PainelAcaoPortoModal(Catalogo.carregar(), enviados::add,
				AcaoPorto.ATIVIDADE_VENDER);
		painel.atualizar(payloadPorto(false, "J1"));

		JList<?> cargoList = achar(painel, JList.class, "cargoListModal");
		assertNotNull(cargoList);
		assertEquals(1, cargoList.getModel().getSize());
		cargoList.setSelectedIndex(0);
		ListCellRenderer rendererCarga = cargoList.getCellRenderer();
		Component celulaCarga = rendererCarga.getListCellRendererComponent(cargoList,
				cargoList.getModel().getElementAt(0), 0, false, false);
		assertTrue(celulaCarga instanceof JLabel);
		assertTrue(((JLabel) celulaCarga).getText().contains("Rum"));
		assertNotNull(((JLabel) celulaCarga).getIcon(), "carga deve exibir o token da mercadoria");
		JButton vender = achar(painel, JButton.class, "Vender selecionadas");
		assertNotNull(vender);
		assertTrue(vender.isEnabled());
		vender.doClick();

		JsonObject comando = aguardarComando(enviados,
				enviado -> AcaoPorto.ATIVIDADE_VENDER.equals(enviado.getString("atividade").orElse("")));
		assertEquals(List.of("CARGA-1"), strings(comando.getArray("cargas").orElseThrow()));
	}

	@Test
	@SuppressWarnings({ "unchecked", "rawtypes" })
	void comprarConsultaOfertaEDepoisEnviaCargasSelecionadas() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		PainelAcaoPortoModal painel = new PainelAcaoPortoModal(Catalogo.carregar(), enviados::add,
				AcaoPorto.ATIVIDADE_COMPRAR);
		painel.atualizar(payloadPorto(false, "J1"));

		JButton comprar = achar(painel, JButton.class, "Comprar selecionadas");
		assertNotNull(comprar);
		assertFalse(comprar.isEnabled(), "sem oferta consultada não há o que comprar");
		JButton consultar = achar(painel, JButton.class, "Consultar oferta");
		assertNotNull(consultar);
		assertTrue(consultar.isEnabled());
		consultar.doClick();
		JsonObject consulta = aguardarComando(enviados,
				enviado -> AcaoPorto.ATIVIDADE_COMPRAR.equals(enviado.getString("atividade").orElse(""))
						&& enviado.getArray("cargas").isEmpty());
		assertEquals(Partida.ACAO_PORTO, consulta.getString("acao").orElse(""));

		painel.atualizar(payloadPorto(true, "J1"));
		JList<?> ofertaList = achar(painel, JList.class, "ofertaListModal");
		assertNotNull(ofertaList);
		assertEquals(2, ofertaList.getModel().getSize());
		assertTrue(comprar.isEnabled());
		ListCellRenderer rendererOferta = ofertaList.getCellRenderer();
		Component celulaOferta = rendererOferta.getListCellRendererComponent(ofertaList,
				ofertaList.getModel().getElementAt(0), 0, false, false);
		assertTrue(celulaOferta instanceof JLabel);
		assertTrue(((JLabel) celulaOferta).getText().contains("Açúcar"));
		assertNotNull(((JLabel) celulaOferta).getIcon(), "oferta deve exibir o token da mercadoria");
		Component celulaSemMercadoria = rendererOferta.getListCellRendererComponent(ofertaList,
				ofertaList.getModel().getElementAt(1), 1, false, false);
		assertTrue(celulaSemMercadoria instanceof JLabel);
		assertTrue(((JLabel) celulaSemMercadoria).getText().contains("Carga ?"));
		assertNotNull(((JLabel) celulaSemMercadoria).getIcon(),
				"carga sem mercadoria conhecida ainda exibe o token de reserva");
		ofertaList.setSelectedIndex(0);
		comprar.doClick();
		JsonObject compra = aguardarComando(enviados,
				enviado -> AcaoPorto.ATIVIDADE_COMPRAR.equals(enviado.getString("atividade").orElse(""))
						&& enviado.getArray("cargas").map(array -> !array.values().isEmpty()).orElse(false));
		assertEquals(List.of("OFERTA-1"), strings(compra.getArray("cargas").orElseThrow()));
	}

	@Test
	void foraDaVezControlesFicamDesabilitados() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		PainelAcaoPortoModal painel = new PainelAcaoPortoModal(Catalogo.carregar(), enviados::add,
				AcaoPorto.ATIVIDADE_VENDER);
		painel.atualizar(payloadPorto(false, "J2"));

		JButton vender = achar(painel, JButton.class, "Vender selecionadas");
		JButton consultar = achar(painel, JButton.class, "Consultar oferta");
		assertNotNull(vender);
		assertNotNull(consultar);
		assertFalse(vender.isEnabled());
		assertFalse(consultar.isEnabled());
		vender.doClick();
		consultar.doClick();
		assertTrue(enviados.isEmpty());
	}

	@Test
	void resultadoAplicadoAtualizaFeedbackEMarcaOperacaoConfirmada() {
		PainelAcaoPortoModal painel = new PainelAcaoPortoModal(Catalogo.carregar(), comando -> {
		}, AcaoPorto.ATIVIDADE_VENDER);
		painel.atualizar(payloadPorto(false, "J1"));
		JsonObject payload = JsonObject.builder()
				.put("aplicado", true)
				.put("duplicado", false)
				.put("resultado", JsonObject.builder().put("detalhe", "Venda aplicada").build())
				.build();
		painel.aoReceber(new Envelope(TipoMensagem.RESULTADO_COMANDO, "P1", "J1", 1, payload));

		assertTrue(painel.operacaoConfirmada());
		assertEquals("Venda aplicada", painel.textoFeedback());
		assertFalse(painel.textoStatus().isBlank());
	}
}
