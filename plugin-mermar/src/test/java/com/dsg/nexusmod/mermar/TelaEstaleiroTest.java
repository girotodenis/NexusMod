package com.dsg.nexusmod.mermar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import javax.swing.JButton;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.mermar.dominio.AcaoPorto;
import com.dsg.nexusmod.mermar.dominio.ArmasEspeciais;
import com.dsg.nexusmod.mermar.dominio.Carta;
import com.dsg.nexusmod.mermar.dominio.Catalogo;
import com.dsg.nexusmod.mermar.dominio.Partida;
import com.dsg.nexusmod.mermar.dominio.TipoCarta;
import com.dsg.nexusmod.mermar.dominio.TipoModificacao;
import com.dsg.nexusmod.mermar.rede.Envelope;
import com.dsg.nexusmod.mermar.rede.TipoMensagem;

class TelaEstaleiroTest {

	private static JsonObject danos(int casco, int mastros, int carga, int canhoes) {
		return JsonObject.builder()
				.put("casco", BigDecimal.valueOf(casco))
				.put("mastros", BigDecimal.valueOf(mastros))
				.put("carga", BigDecimal.valueOf(carga))
				.put("tripulacao", BigDecimal.ZERO)
				.put("canhoes", BigDecimal.valueOf(canhoes))
				.build();
	}

	private static JsonObject modificacaoPorto(String tipo, boolean revelada) {
		JsonObject.Builder builder = JsonObject.builder().put("revelada", revelada);
		if (revelada && tipo != null) {
			TipoModificacao modificacao = TipoModificacao.valueOf(tipo);
			builder.put("modificacao", modificacao.name())
					.put("rotulo", modificacao.rotulo())
					.put("efeito", modificacao.efeito());
		}
		return builder.build();
	}

	private static JsonObject payload(String jogadorAtivo, int ouro, int acoes, boolean portoAberto,
			List<String> modificacoes, List<String> armas, String modificacaoPorto, boolean modificacaoRevelada,
			List<String> atividades, boolean cascoUsado) {
		JsonObject publica = JsonObject.builder()
				.put("estado", "EM_ANDAMENTO")
				.put("jogadorAtivo", jogadorAtivo)
				.put("acoesRestantes", BigDecimal.valueOf(acoes))
				.putStrings("jogadores", List.of("J1", "J2"))
				.put("posicoes", JsonObject.builder()
						.put("J1", JsonObject.builder()
								.put("zona", "Z02").put("porto", "P02").put("local", "PORTO").build())
						.build())
				.put("tabuleiro", JsonObject.builder()
						.put("portos", JsonArray.of(JsonObject.builder()
								.put("id", "P02")
								.put("nome", "Havana")
								.put("nacionalidade", "ESPANHA")
								.put("modificacao", modificacaoPorto(modificacaoPorto, modificacaoRevelada))
								.build()))
						.build())
				.build();
		JsonObject.Builder recursos = JsonObject.builder()
				.put("ouro", BigDecimal.valueOf(ouro))
				.put("capitao", JsonObject.builder()
						.put("id", "CAP-01").put("nome", "Edward Taylor")
						.put("nacionalidade", "ESPANHA").build())
				.put("navio", JsonObject.builder()
						.put("id", "NAV-1").put("tipo", "GALEAO").put("tipoRotulo", "Galeão")
						.put("rigidez", BigDecimal.valueOf(4))
						.put("carga", BigDecimal.valueOf(5))
						.put("tripulacao", BigDecimal.valueOf(4))
						.put("canhoes", BigDecimal.valueOf(4))
						.put("manobrabilidade", BigDecimal.valueOf(2))
						.build())
				.put("danos", danos(2, 1, 0, 0))
				.put("locaisImpacto", JsonObject.builder()
						.put("casco", BigDecimal.valueOf(4))
						.put("mastros", BigDecimal.valueOf(4))
						.put("carga", BigDecimal.valueOf(5))
						.put("tripulacao", BigDecimal.valueOf(4))
						.put("canhoes", BigDecimal.valueOf(4))
						.build())
				.putStrings("modificacoes", modificacoes)
				.putStrings("armasEspeciais", armas)
				.put("carga", JsonArray.empty());
		if (cascoUsado) {
			recursos.put("cascoReforcadoUsado", true);
		}
		JsonObject privada = JsonObject.builder()
				.put("jogador", "J1")
				.put("recursos", recursos.build())
				.build();
		if (portoAberto) {
			privada = JsonObject.builder()
					.put("jogador", "J1")
					.put("recursos", recursos.build())
					.put("porto", JsonObject.builder()
							.put("porto", "P02")
							.putStrings("atividadesUtilizadas", atividades)
							.build())
					.build();
		}
		return JsonObject.builder()
				.put("visaoPublica", publica)
				.put("visaoPrivada", privada)
				.build();
	}

	private static JsonObject padrao() {
		return payload("J1", 100, 2, true, List.of(), List.of(), "CASCO_REFORCADO", true,
				List.of(), false);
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

	@SuppressWarnings("unchecked")
	private static <T extends Component> T achar(Container raiz, Class<T> tipo, String nome) {
		for (Component componente : raiz.getComponents()) {
			if (tipo.isInstance(componente) && componente instanceof JButton botao
					&& nome.equals(botao.getName())) {
				return (T) botao;
			}
			if (componente instanceof Container container) {
				T encontrado = achar(container, tipo, nome);
				if (encontrado != null) {
					return encontrado;
				}
			}
		}
		return null;
	}

	private static void assertComandoEstaleiro(JsonObject comando, String servico) {
		assertEquals(Partida.ACAO_PORTO, comando.getString("acao").orElse(""));
		assertEquals(AcaoPorto.ATIVIDADE_ESTALEIRO, comando.getString("atividade").orElse(""));
		assertEquals(servico, comando.getString("servico").orElse(""));
	}

	@Test
	void iniciarSemPortoAbertoNaoEnviaComando() throws Exception {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), enviados::add, null, () -> {
		});
		tela.iniciar(padrao());
		Thread.sleep(60);
		assertTrue(enviados.isEmpty(), "o estaleiro só envia comando ao clicar em um serviço");
	}

	@Test
	void reparaUmPontoETudoEnviaComandos() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), enviados::add, null, () -> {
		});
		tela.iniciar(padrao());

		JButton repararCasco = achar(tela, JButton.class, "reparar-CASCO");
		JButton repararTudoCasco = achar(tela, JButton.class, "repararTudo-CASCO");
		assertNotNull(repararCasco);
		assertNotNull(repararTudoCasco);
		assertTrue(repararCasco.isEnabled());
		assertTrue(repararTudoCasco.getText().contains("4 Ouro"), "2 pontos de dano custam 4 Ouro");

		repararCasco.doClick();
		JsonObject um = aguardarComando(enviados,
				comando -> "REPARAR".equals(comando.getString("servico").orElse("")));
		assertComandoEstaleiro(um, AcaoPorto.SERVICO_REPARAR);
		assertEquals("CASCO", um.getString("local").orElse(""));
		assertEquals(1, um.getNumber("pontos").orElseThrow().intValue());

		enviados.clear();
		repararTudoCasco.doClick();
		JsonObject tudo = aguardarComando(enviados,
				comando -> "REPARAR".equals(comando.getString("servico").orElse(""))
						&& comando.getNumber("pontos").map(numero -> numero.intValue() == 2).orElse(false));
		assertEquals("CASCO", tudo.getString("local").orElse(""));

		JButton repararTudoCarga = achar(tela, JButton.class, "repararTudo-CARGA");
		assertNotNull(repararTudoCarga);
		assertFalse(repararTudoCarga.isEnabled(), "local sem dano não pode ser reparado");
		assertEquals("SEM DANO", repararTudoCarga.getText());
	}

	@Test
	void reparoJaUsadoNaAcaoDePortoDesabilitaBotoes() throws Exception {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), enviados::add, null, () -> {
		});
		tela.iniciar(payload("J1", 100, 2, true, List.of(), List.of(), "CASCO_REFORCADO", true,
				List.of(AcaoPorto.chaveEstaleiro(AcaoPorto.SERVICO_REPARAR)), false));

		JButton repararCasco = achar(tela, JButton.class, "reparar-CASCO");
		assertNotNull(repararCasco);
		assertFalse(repararCasco.isEnabled());
		repararCasco.doClick();
		Thread.sleep(60);
		assertTrue(enviados.isEmpty());
	}

	@Test
	void compraNavioEnviaTipoEAtualFicaBloqueado() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), enviados::add, null, () -> {
		});
		tela.iniciar(padrao());

		JButton fragata = achar(tela, JButton.class, "comprarNavio-FRAGATA");
		assertNotNull(fragata);
		assertTrue(fragata.isEnabled());
		fragata.doClick();
		JsonObject comando = aguardarComando(enviados,
				enviado -> "COMPRAR_NAVIO".equals(enviado.getString("servico").orElse("")));
		assertComandoEstaleiro(comando, AcaoPorto.SERVICO_COMPRAR_NAVIO);
		assertEquals("FRAGATA", comando.getString("navio").orElse(""));

		JButton galeao = achar(tela, JButton.class, "comprarNavio-GALEAO");
		assertNotNull(galeao);
		assertFalse(galeao.isEnabled(), "a embarcação atual não pode ser comprada");
		assertEquals("SEU NAVIO", galeao.getText());
		assertNull(achar(tela, JButton.class, "comprarNavio-MAN_O_WAR"));
	}

	@Test
	void instalacaoSoFicaDisponivelParaAModificacaoReveladaDoPorto() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), enviados::add, null, () -> {
		});
		tela.iniciar(padrao());

		JButton casco = achar(tela, JButton.class, "modificacao-CASCO_REFORCADO");
		JButton puas = achar(tela, JButton.class, "modificacao-PUAS");
		assertNotNull(casco);
		assertNotNull(puas);
		assertTrue(casco.isEnabled());
		assertTrue(casco.getText().startsWith("INSTALAR"));
		assertFalse(puas.isEnabled(), "apenas a modificação do porto pode ser instalada");

		casco.doClick();
		JsonObject comando = aguardarComando(enviados,
				enviado -> "COMPRAR_MODIFICACAO".equals(enviado.getString("servico").orElse("")));
		assertComandoEstaleiro(comando, AcaoPorto.SERVICO_MODIFICACAO);
	}

	@Test
	void modificacaoCompradaMostraCompradoEReativacaoDeCascoUsaServicoProprio() {
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), enviados::add, null, () -> {
		});
		tela.iniciar(payload("J1", 100, 2, true, List.of("CASCO_REFORCADO"), List.of(),
				"CASCO_REFORCADO", true, List.of(), false));

		JButton casco = achar(tela, JButton.class, "modificacao-CASCO_REFORCADO");
		assertNotNull(casco);
		assertFalse(casco.isEnabled());
		assertTrue(casco.getText().contains("COMPRADO"));

		tela.iniciar(payload("J1", 100, 2, true, List.of("CASCO_REFORCADO"), List.of(),
				"CASCO_REFORCADO", true, List.of(), true));
		assertTrue(casco.isEnabled(), "casco reforçado inativo pode ser reativado no porto");
		casco.doClick();
		JsonObject comando = aguardarComando(enviados,
				enviado -> "REATIVAR_CASCO".equals(enviado.getString("servico").orElse("")));
		assertComandoEstaleiro(comando, AcaoPorto.SERVICO_REATIVAR_CASCO);
	}

	@Test
	void armaEspecialCompraCartaClassificadaEVendeCartaPossuida() {
		Catalogo catalogo = Catalogo.carregar();
		String ganchosId = catalogo.cartas(TipoCarta.ARMA_ESPECIAL).stream()
				.filter(carta -> ArmasEspeciais.classificarEstruturado(carta).orElse(null)
						== ArmasEspeciais.Tipo.GANCHOS)
				.map(Carta::id)
				.findFirst()
				.orElseThrow();
		List<JsonObject> enviados = new CopyOnWriteArrayList<>();
		TelaEstaleiro tela = new TelaEstaleiro(catalogo, enviados::add, null, () -> {
		});
		tela.iniciar(padrao());

		JButton ganchos = achar(tela, JButton.class, "arma-GANCHOS");
		assertNotNull(ganchos);
		assertTrue(ganchos.getText().contains("COMPRAR"));
		ganchos.doClick();
		JsonObject compra = aguardarComando(enviados,
				enviado -> "ARMA_ESPECIAL".equals(enviado.getString("servico").orElse("")));
		assertComandoEstaleiro(compra, AcaoPorto.SERVICO_ARMA_ESPECIAL);
		assertEquals("COMPRAR", compra.getString("operacao").orElse(""));
		assertEquals(ganchosId, compra.getString("arma").orElse(""));

		enviados.clear();
		tela.iniciar(payload("J1", 100, 2, true, List.of(), List.of("CARTA-ARMA_ESPECIAL-05"),
				"CASCO_REFORCADO", true, List.of(), false));
		JButton corrente = achar(tela, JButton.class, "arma-TIROS_DE_CORRENTE");
		assertNotNull(corrente);
		assertTrue(corrente.getText().contains("VENDER"));
		corrente.doClick();
		JsonObject venda = aguardarComando(enviados,
				enviado -> "ARMA_ESPECIAL".equals(enviado.getString("servico").orElse("")));
		assertEquals("VENDER", venda.getString("operacao").orElse(""));
		assertEquals("CARTA-ARMA_ESPECIAL-05", venda.getString("arma").orElse(""));
	}

	@Test
	void foraDaVezDesabilitaServicos() {
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), comando -> {
		}, null, () -> {
		});
		tela.iniciar(payload("J2", 100, 2, false, List.of(), List.of(), "CASCO_REFORCADO", true,
				List.of(), false));

		JButton repararCasco = achar(tela, JButton.class, "reparar-CASCO");
		JButton fragata = achar(tela, JButton.class, "comprarNavio-FRAGATA");
		JButton casco = achar(tela, JButton.class, "modificacao-CASCO_REFORCADO");
		JButton ganchos = achar(tela, JButton.class, "arma-GANCHOS");
		assertNotNull(repararCasco);
		assertNotNull(fragata);
		assertNotNull(casco);
		assertNotNull(ganchos);
		assertFalse(repararCasco.isEnabled());
		assertFalse(fragata.isEnabled());
		assertFalse(casco.isEnabled());
		assertFalse(ganchos.isEnabled());
	}

	@Test
	void acaoDePortoAbertaPermiteServicosMesmoSemAcoesRestantes() {
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), comando -> {
		}, null, () -> {
		});
		tela.iniciar(payload("J1", 100, 0, true, List.of(), List.of(), "CASCO_REFORCADO", true,
				List.of(), false));

		JButton repararCasco = achar(tela, JButton.class, "reparar-CASCO");
		assertNotNull(repararCasco);
		assertTrue(repararCasco.isEnabled(),
				"com a ação de porto já aberta, os serviços seguem disponíveis mesmo sem ações restantes");

		tela.iniciar(payload("J1", 100, 0, false, List.of(), List.of(), "CASCO_REFORCADO", true,
				List.of(), false));
		assertFalse(repararCasco.isEnabled(), "sem ação de porto aberta e sem ações, não pode iniciar serviço");
	}

	@Test
	void resultadoAplicadoMantemEstaleiroAbertoESairVoltaAoTabuleiro() {
		List<Integer> voltas = new ArrayList<>();
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), comando -> {
		}, null, () -> voltas.add(1));
		tela.iniciar(padrao());

		JsonObject resultado = JsonObject.builder()
				.put("aplicado", true)
				.put("duplicado", false)
				.put("resultado", JsonObject.builder()
						.put("detalhe", "Reparou 1 ponto(s) em CASCO no porto P02 (2 ouros)")
						.put("servico", AcaoPorto.SERVICO_REPARAR)
						.build())
				.build();
		tela.aoReceber(new Envelope(TipoMensagem.RESULTADO_COMANDO, "P1", "J1", 1, resultado));

		assertTrue(voltas.isEmpty(), "cada serviço não deve fechar o estaleiro");
		assertFalse(tela.operacaoConfirmada());
		assertTrue(tela.textoFeedback().contains("Reparou 1 ponto"));

		tela.botaoVoltar().doClick();
		assertEquals(1, voltas.size());
	}

	@Test
	void erroDeComandoMantemATelaComFeedback() {
		List<Integer> voltas = new ArrayList<>();
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), comando -> {
		}, null, () -> voltas.add(1));
		tela.iniciar(padrao());

		JsonObject erro = JsonObject.builder()
				.put("codigo", "OURO_INSUFICIENTE")
				.put("mensagem", "Ouro insuficiente para reparar")
				.build();
		tela.aoReceber(new Envelope(TipoMensagem.ERRO, "P1", "J1", 1, erro));

		assertTrue(tela.textoFeedback().contains("OURO_INSUFICIENTE"));
		assertTrue(voltas.isEmpty());
		assertFalse(tela.operacaoConfirmada());
	}

	@Test
	void estadoAtualizaModificacaoEListaDeArmas() {
		TelaEstaleiro tela = new TelaEstaleiro(Catalogo.carregar(), comando -> {
		}, null, () -> {
		});
		tela.iniciar(payload("J1", 100, 2, true, List.of(), List.of("CARTA-ARMA_ESPECIAL-01"),
				"CASCO_REFORCADO", false, List.of(), false));

		JButton casco = achar(tela, JButton.class, "modificacao-CASCO_REFORCADO");
		assertNotNull(casco);
		assertFalse(casco.isEnabled(), "modificação virada para baixo não pode ser instalada");
		JButton ganchos = achar(tela, JButton.class, "arma-GANCHOS");
		assertNotNull(ganchos);
		assertTrue(ganchos.getText().contains("VENDER"));
	}
}
