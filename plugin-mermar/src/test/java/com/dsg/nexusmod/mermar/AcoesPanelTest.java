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
import javax.swing.JComboBox;
import javax.swing.JList;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonNumber;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.AcaoPorto;
import com.dsg.nexusmod.mermar.dominio.Aleatoriedade;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.Dado;
import com.dsg.nexusmod.mermar.dominio.FaceDado;
import com.dsg.nexusmod.mermar.dominio.Partida;
import com.dsg.nexusmod.mermar.dominio.Preparacao;
import com.dsg.nexusmod.mermar.dominio.TipoNavio;

class AcoesPanelTest {

	private static final class AleatoriedadeNeutra implements Aleatoriedade {

		@Override
		public <T> void embaralhar(List<T> lista) {
		}

		@Override
		public int proximoInt(int limite) {
			return 0;
		}
	}

	private static Partida partidaRevelada() {
		Preparacao preparacao = new Preparacao(Catalogo.carregar(), List.of("J1", "J2"),
				new AleatoriedadeNeutra());
		preparacao.escolherNavio("J1", TipoNavio.ESCUNA);
		preparacao.escolherNavio("J2", TipoNavio.CARAVELA);
		return new Partida("M-ACOES", List.of("J1", "J2"), preparacao,
				Dado.comSorteio(() -> FaceDado.SUCESSO_1));
	}

	@SuppressWarnings("unchecked")
	private static <T extends Component> T achar(Container raiz, Class<T> tipo, String nomeOuTexto) {
		for (Component componente : raiz.getComponents()) {
			if (tipo.isInstance(componente)) {
				if (componente instanceof JButton botao && nomeOuTexto.equals(botao.getText())) {
					return (T) botao;
				}
				if (componente instanceof JComboBox<?> combo && nomeOuTexto.equals(combo.getName())) {
					return (T) combo;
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
	void antesDaPartidaNaoHabilitaAcoes() {
		AcoesPanel painel = new AcoesPanel(comando -> { });
		assertFalse(achar(painel, JButton.class, "Passar").isEnabled());
		assertFalse(achar(painel, JButton.class, "Declarar vitória").isEnabled());
		assertFalse(achar(painel, JButton.class, "Abrir ação de porto").isEnabled());
	}

	@Test
	void controlesDeTurnoPortoEConsultaDeCompraEnviamComandosCorretos() {
		Partida partida = partidaRevelada();
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		AcoesPanel painel = new AcoesPanel(enviados::add);
		painel.atualizar(partida.visaoPara("J1"));

		JButton passar = achar(painel, JButton.class, "Passar");
		assertNotNull(passar);
		assertTrue(passar.isEnabled(), "J1 é o jogador ativo e deve poder passar");
		passar.doClick();
		assertEquals(Partida.ACAO_PASSAR, aguardarComando(enviados,
				comando -> Partida.ACAO_PASSAR.equals(comando.getString("acao").orElse("")))
				.getString("acao").orElse(""));

		JButton abrirPorto = achar(painel, JButton.class, "Abrir ação de porto");
		assertNotNull(abrirPorto);
		assertTrue(abrirPorto.isEnabled(), "J1 começa em porto válido do mapa placeholder");
		enviados.clear();
		abrirPorto.doClick();
		JsonObject comandoPorto = aguardarComando(enviados,
				comando -> Partida.ACAO_PORTO.equals(comando.getString("acao").orElse(""))
						&& !comando.contains("atividade"));
		partida.aplicarComando("J1", partida.ultimaSequencia("J1") + 1, comandoPorto);
		painel.atualizar(partida.visaoPara("J1"));

		JButton consultar = achar(painel, JButton.class, "Consultar oferta");
		assertNotNull(consultar);
		assertTrue(consultar.isEnabled(), "ação de porto aberta deve permitir consultar oferta");
		enviados.clear();
		consultar.doClick();
		JsonObject consulta = aguardarComando(enviados,
				comando -> AcaoPorto.ATIVIDADE_COMPRAR.equals(comando.getString("atividade").orElse("")));
		partida.aplicarComando("J1", partida.ultimaSequencia("J1") + 1, consulta);
		painel.atualizar(partida.visaoPara("J1"));

		JList<?> ofertaList = achar(painel, JList.class, "ofertaList");
		assertNotNull(ofertaList);
		assertTrue(ofertaList.getModel().getSize() > 0, "consulta secreta deve preencher a oferta privada");
		ofertaList.setSelectedIndex(0);
		JButton comprar = achar(painel, JButton.class, "Comprar selecionadas");
		assertNotNull(comprar);
		assertTrue(comprar.isEnabled());
		enviados.clear();
		comprar.doClick();
		JsonObject compra = aguardarComando(enviados,
				comando -> AcaoPorto.ATIVIDADE_COMPRAR.equals(comando.getString("atividade").orElse(""))
						&& comando.getArray("cargas").map(array -> array.size() > 0).orElse(false));
		assertEquals(1, compra.getArray("cargas").orElseThrow().size());
	}

	@Test
	void jogadorForaDoTurnoEFicaoPendenteSaoExibidosEDecisaoEnviaOpcao() {
		Partida partida = partidaRevelada();
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		AcoesPanel painel = new AcoesPanel(enviados::add);
		painel.atualizar(partida.visaoPara("J2"));
		JButton passarJ2 = achar(painel, JButton.class, "Passar");
		assertNotNull(passarJ2);
		assertFalse(passarJ2.isEnabled(), "J2 não pode agir no turno de J1");

		partida.definirDecisaoPendente("DEC-TESTE", "J1", "Escolher uma opção", List.of("A", "B"));
		painel.atualizar(partida.visaoPara("J1"));
		JComboBox<?> opcoes = achar(painel, JComboBox.class, "decisaoOpcoesCombo");
		assertNotNull(opcoes);
		assertEquals(2, opcoes.getItemCount());
		opcoes.setSelectedIndex(1);
		JButton responder = achar(painel, JButton.class, "Responder decisão");
		assertNotNull(responder);
		assertTrue(responder.isEnabled());
		responder.doClick();
		JsonObject decisao = aguardarComando(enviados,
				comando -> Partida.ACAO_RESOLVER_DECISAO.equals(comando.getString("acao").orElse("")));
		assertEquals("DEC-TESTE", decisao.getString("decisaoId").orElse(""));
		assertEquals("B", decisao.getString("opcao").orElse(""));
	}

	@Test
	void decisaoComDadosSelecionaveisEnviaSubconjuntoEscolhido() {
		JsonObject payload = JsonObject.builder()
				.put("visaoPublica", JsonObject.builder()
						.put("estado", "EM_ANDAMENTO")
						.put("jogadorAtivo", "J1")
						.put("acoesRestantes", BigDecimal.valueOf(1))
						.build())
				.put("visaoPrivada", JsonObject.builder().put("jogador", "J1").build())
				.put("decisaoPendente", JsonObject.builder()
						.put("id", "COMBATE_GANCHOS_1")
						.put("jogador", "J1")
						.put("descricao", "Escolha os dados a repetir")
						.put("opcoes", JsonArray.ofStrings(List.of(Partida.OPCAO_USAR_GANCHOS,
								Partida.OPCAO_NAO_USAR)))
						.put("dadosSelecionaveis", JsonArray.of(new JsonNumber(BigDecimal.ZERO),
								new JsonNumber(BigDecimal.ONE), new JsonNumber(BigDecimal.valueOf(2))))
						.build())
				.build();
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		AcoesPanel painel = new AcoesPanel(enviados::add);
		painel.atualizar(payload);

		JList<?> dados = achar(painel, JList.class, "decisaoDadosList");
		assertNotNull(dados);
		assertEquals(3, dados.getModel().getSize());
		assertEquals("Dado 1", String.valueOf(dados.getModel().getElementAt(0)));
		dados.setSelectedIndices(new int[] { 1, 2 });
		JButton responder = achar(painel, JButton.class, "Responder decisão");
		assertNotNull(responder);
		assertTrue(responder.isEnabled());
		responder.doClick();
		JsonObject comando = aguardarComando(enviados,
				enviado -> Partida.ACAO_RESOLVER_DECISAO.equals(enviado.getString("acao").orElse("")));
		assertEquals("COMBATE_GANCHOS_1", comando.getString("decisaoId").orElse(""));
		assertEquals(Partida.OPCAO_USAR_GANCHOS, comando.getString("opcao").orElse(""));
		JsonArray array = comando.getArray("dados").orElseThrow();
		assertEquals(2, array.size());
		assertEquals(1, ((JsonNumber) array.get(0)).value().intValue());
		assertEquals(2, ((JsonNumber) array.get(1)).value().intValue());
	}

	@Test
	void saquePendenteHabilitaAcoesDeSaque() {
		JsonObject payload = JsonObject.builder()
				.put("visaoPublica", JsonObject.builder()
						.put("estado", "EM_ANDAMENTO")
						.put("jogadorAtivo", "J1")
						.put("acoesRestantes", BigDecimal.valueOf(1))
						.build())
				.put("visaoPrivada", JsonObject.builder()
						.put("jogador", "J1")
						.put("saquePendente", JsonObject.builder()
								.put("alvo", "J2")
								.put("tipoAlvo", "JOGADOR")
								.put("ouroDisponivel", BigDecimal.valueOf(7))
								.put("cargas", JsonArray.empty())
								.put("cartasGloria", JsonArray.empty())
								.put("armas", JsonArray.empty())
								.put("especialistas", JsonArray.empty())
								.put("podeCapturarNavio", true)
								.build())
						.build())
				.build();
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		AcoesPanel painel = new AcoesPanel(enviados::add);
		painel.atualizar(payload);

		JButton saquear = achar(painel, JButton.class, "Saquear tudo");
		assertNotNull(saquear);
		assertTrue(saquear.isEnabled());
		saquear.doClick();
		JsonObject comando = aguardarComando(enviados,
				comandoSaque -> Partida.ACAO_APLICAR_SAQUE.equals(comandoSaque.getString("acao").orElse("")));
		assertEquals("TUDO", comando.getString("modo").orElse(""));
	}
}
