package com.dsg.nexusmod.mermar;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonNull;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonValue;

/**
 * Painel de informações da partida: indicadores públicos (jogador ativo,
 * rodada, ações restantes, decisão pendente), resumo público da mesa, recursos
 * privados do próprio jogador, histórico público e mensagens privadas. Exibe
 * somente os dados presentes nas visões pública/privada enviadas pelo servidor.
 */
final class InformacoesPanel extends JPanel {

	private static final long serialVersionUID = 1L;

	private final JLabel titulo = new JLabel("Informações da partida");
	private final JTextArea indicadoresArea = criarArea(4);
	private final JTextArea mesaArea = criarArea(6);
	private final JTextArea recursosArea = criarArea(10);
	private final JTextArea testesArea = criarArea(4);
	private final JTextArea historicoArea = criarArea(5);
	private final JTextArea mensagensArea = criarArea(3);

	InformacoesPanel() {
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		setPreferredSize(new Dimension(340, 620));

		titulo.setFont(titulo.getFont().deriveFont(Font.BOLD, titulo.getFont().getSize2D() + 2f));
		titulo.setAlignmentX(Component.LEFT_ALIGNMENT);
		add(titulo);
		add(Box.createVerticalStrut(6));
		add(criarSecao("Indicadores", indicadoresArea));
		add(criarSecao("Mesa (pública)", mesaArea));
		add(criarSecao("Meus recursos (privado)", recursosArea));
		add(criarSecao("Testes de perícia", testesArea));
		add(criarSecao("Histórico público", historicoArea));
		add(criarSecao("Mensagens privadas", mensagensArea));

		limpar();
	}

	private static JTextArea criarArea(int linhas) {
		JTextArea area = new JTextArea(linhas, 26);
		area.setEditable(false);
		area.setLineWrap(true);
		area.setWrapStyleWord(true);
		area.setOpaque(false);
		area.setBorder(null);
		area.setFont(area.getFont().deriveFont(area.getFont().getSize2D() - 1f));
		return area;
	}

	private JPanel criarSecao(String tituloSecao, JTextArea area) {
		JPanel secao = new JPanel(new BorderLayout());
		secao.setBorder(BorderFactory.createTitledBorder(tituloSecao));
		secao.setAlignmentX(Component.LEFT_ALIGNMENT);
		JScrollPane rolagem = new JScrollPane(area);
		rolagem.setBorder(null);
		rolagem.setOpaque(false);
		rolagem.getViewport().setOpaque(false);
		rolagem.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		secao.add(rolagem, BorderLayout.CENTER);
		secao.setMaximumSize(new Dimension(Integer.MAX_VALUE, Math.max(90, area.getRows() * 26 + 24)));
		return secao;
	}

	void atualizar(JsonObject visaoPublica, JsonObject visaoPrivada, JsonObject payloadCompleto) {
		JsonObject publica = visaoPublica == null ? JsonObject.empty() : visaoPublica;
		JsonObject privada = visaoPrivada == null ? JsonObject.empty() : visaoPrivada;
		if (publica.isEmpty() && payloadCompleto != null) {
			publica = payloadCompleto.getObject("visaoPublica").orElse(JsonObject.empty());
		}
		if (privada.isEmpty() && payloadCompleto != null) {
			privada = payloadCompleto.getObject("visaoPrivada").orElse(JsonObject.empty());
		}
		atualizarIndicadores(publica, privada);
		atualizarMesa(publica, payloadCompleto);
		atualizarRecursos(privada, payloadCompleto);
		atualizarTestes(publica);
		atualizarHistorico(publica, payloadCompleto);
		atualizarMensagensPrivadas(privada);
	}

	void limpar() {
		indicadoresArea.setText("Sem partida iniciada.");
		mesaArea.setText("Aguardando estado público da mesa.");
		recursosArea.setText("Aguardando visão privada do jogador.");
		testesArea.setText("Sem testes de perícia registrados.");
		historicoArea.setText("Sem ações públicas registradas.");
		mensagensArea.setText("Sem mensagens privadas.");
	}

	String textoIndicadores() {
		return indicadoresArea.getText();
	}

	String textoMesa() {
		return mesaArea.getText();
	}

	String textoRecursos() {
		return recursosArea.getText();
	}

	String textoHistorico() {
		return historicoArea.getText();
	}

	String textoMensagensPrivadas() {
		return mensagensArea.getText();
	}

	String textoTestesPericia() {
		return testesArea.getText();
	}

	private void atualizarIndicadores(JsonObject publica, JsonObject privada) {
		int rodada = numeroInteiro(publica, "rodada");
		String jogadorAtivo = publica.getString("jogadorAtivo").orElse("");
		int acoes = numeroInteiro(publica, "acoesRestantes");
		String aguardando = publica.getString("aguardandoDecisaoDe")
				.filter(texto -> !texto.isBlank())
				.or(() -> publica.getString("aguardandoJogador"))
				.orElse("");

		StringBuilder texto = new StringBuilder();
		texto.append("Rodada: ").append(rodada)
				.append(" | Jogador ativo: ").append(jogadorAtivo.isBlank() ? "—" : jogadorAtivo)
				.append("\nAções restantes: ").append(acoes);
		boolean acaoPortoUtilizada = publica.getBoolean("acaoPortoUtilizada").orElse(false);
		texto.append(" | Ação de porto: ").append(acaoPortoUtilizada ? "utilizada neste turno" : "disponível");
		JsonObject evento = publica.getObject("eventoAtual").orElse(null);
		if (evento != null && !evento.isEmpty()) {
			texto.append("\nEvento: ").append(evento.getString("id").orElse("?"))
					.append(evento.getBoolean("placeholder").orElse(false) ? " (placeholder)" : "");
			String efeitoCodigo = evento.getString("efeitoCodigo").orElse("");
			if (!efeitoCodigo.isBlank()) {
				texto.append(" [").append(efeitoCodigo).append("]");
				if (!evento.getBoolean("efeitoConfirmado").orElse(false)) {
					texto.append(" (efeito bloqueado)");
				}
			}
		}
		String motivoEncerramento = publica.getString("motivoEncerramento").orElse("");
		if (!motivoEncerramento.isBlank()) {
			texto.append("\nEncerrada: ").append(motivoEncerramento);
		}
		JsonObject resultado = publica.getObject("resultado").orElse(null);
		if (resultado != null && !resultado.isEmpty()) {
			String condicao = resultado.getString("condicaoEncerramento")
					.filter(textoCondicao -> !textoCondicao.isBlank())
					.orElse(motivoEncerramento);
			String desempate = resultado.getString("desempate").orElse("");
			List<String> vencedores = textos(resultado.getArray("vencedores").orElse(JsonArray.empty()));
			texto.append("\nCondição de encerramento: ").append(condicao.isBlank() ? "—" : condicao);
			if (!desempate.isBlank()) {
				texto.append("\nDesempate utilizado: ").append(desempate);
			}
			if (!vencedores.isEmpty()) {
				texto.append("\nVencedores: ").append(String.join(", ", vencedores));
			}
			JsonArray pontuacoes = resultado.getArray("pontuacoes").orElse(JsonArray.empty());
			for (JsonValue valor : pontuacoes.values()) {
				if (valor instanceof JsonObject pontuacao) {
					texto.append("\n  ").append(pontuacao.getString("jogador").orElse("?"))
							.append(": pública ").append(numeroInteiro(pontuacao, "gloriaPublica"))
							.append(" + secretos ").append(numeroInteiro(pontuacao, "pontosSecretos"))
							.append(" = ").append(numeroInteiro(pontuacao, "pontosTotais"))
							.append(" (ouro enterrado ").append(numeroInteiro(pontuacao, "ouroEnterrado"))
							.append(")");
				}
			}
		}
		JsonObject declaracao = publica.getObject("declaracaoVitoria").orElse(null);
		if (declaracao != null && !declaracao.isEmpty() && resultado == null) {
			texto.append("\nDeclaração de vitória: ")
					.append(declaracao.getString("jogador").orElse("?"))
					.append(" — glória pública ").append(numeroInteiro(declaracao, "gloriaPublica"))
					.append(" + secretos ").append(numeroInteiro(declaracao, "pontosSecretos"))
					.append(" = ").append(numeroInteiro(declaracao, "pontosTotais"))
					.append(" (ouro enterrado revelado ").append(numeroInteiro(declaracao, "ouroEnterrado"))
					.append(", meta ").append(numeroInteiro(declaracao, "meta")).append(")");
		}
		JsonObject combate = publica.getObject("combate").orElse(null);
		if (combate != null && !combate.isEmpty()) {
			boolean encerrado = combate.getBoolean("encerrado").orElse(false);
			texto.append("\nCombate: ").append(combate.getString("agressor").orElse("?"))
					.append(" x ").append(combate.getString("defensor").orElse("?"))
					.append(" | rodada ").append(numeroInteiro(combate, "rodada"))
					.append(" | ").append(combate.getString("desfecho").orElse(""))
					.append(encerrado ? " (encerrado)" : " (em andamento)");
		}
		JsonObject decisao = privada.getObject("decisaoPendente").orElse(null);
		if (decisao != null) {
			texto.append("\nDecisão pendente: SUA — ")
					.append(decisao.getString("descricao").orElse("escolha pendente"));
			List<String> opcoes = textos(decisao.getArray("opcoes").orElse(JsonArray.empty()));
			if (!opcoes.isEmpty()) {
				texto.append(" (opções legais: ").append(String.join(", ", opcoes)).append(")");
			}
		} else if (!aguardando.isBlank()) {
			texto.append("\nDecisão pendente: aguardando ").append(aguardando);
		} else {
			texto.append("\nDecisão pendente: nenhuma");
		}
		indicadoresArea.setText(texto.toString());
	}

	private void atualizarMesa(JsonObject publica, JsonObject payloadCompleto) {
		JsonObject mesa = publica.getObject("tabuleiro").orElse(publica);
		if (mesa.isEmpty() && payloadCompleto != null) {
			mesa = payloadCompleto.getObject("tabuleiro").orElse(mesa);
		}
		StringBuilder texto = new StringBuilder();
		boolean mapaPlaceholder = mesa.getBoolean("mapaPlaceholder").orElse(false);
		if (mapaPlaceholder) {
			texto.append(mesa.getString("avisoMapa").orElse("MAPA PLACEHOLDER — mapa oficial pendente"))
					.append("\n");
		}
		int zonas = mesa.getArray("zonas").map(JsonArray::size).orElse(0);
		int portos = mesa.getArray("portos").map(JsonArray::size).orElse(0);
		texto.append("Zonas: ").append(zonas).append(" | Portos: ").append(portos);

		List<String> missoes = new ArrayList<>();
		mesa.getArray("missoesReveladas").ifPresent(array -> {
			for (JsonValue valor : array.values()) {
				if (valor instanceof JsonObject missao) {
					missoes.add(missao.getString("id").orElse("?"));
				}
			}
		});
		texto.append("\nMissões expostas: ").append(missoes.isEmpty() ? "nenhuma" : String.join(", ", missoes));

		JsonObject gloria = mesa.getObject("trilhaGloria")
				.flatMap(trilha -> trilha.getObject("valores"))
				.orElse(null);
		if (gloria == null) {
			gloria = mesa.getObject("gloriaPublica").orElse(JsonObject.empty());
		}
		texto.append("\nGlória pública: ").append(mapaValores(gloria));

		JsonObject recompensas = mesa.getObject("trilhaRecompensas")
				.flatMap(trilha -> trilha.getObject("porJogador"))
				.orElse(JsonObject.empty());
		texto.append("\nRecompensas: ").append(mapaValores(recompensas));

		int mercadores = mesa.getArray("trilhaMercadores").map(JsonArray::size).orElse(0);
		int fichasNaTrilha = numeroInteiro(mesa, "fichasNaTrilhaMercadores");
		texto.append("\nMercadores: ").append(mercadores).append(" zonas (virados para baixo)")
				.append(" | na trilha: ").append(fichasNaTrilha);

		JsonObject reservas = mesa.getObject("reservas").orElse(JsonObject.empty());
		if (!reservas.isEmpty()) {
			texto.append("\nReservas: ").append(mapaValores(reservas));
		}

		List<String> navios = new ArrayList<>();
		publica.getArray("navios").ifPresent(array -> {
			for (JsonValue valor : array.values()) {
				if (valor instanceof JsonObject navio) {
					String jogador = navio.getString("jogador").orElse("?");
					JsonObject posicao = navio.getObject("posicao").orElse(JsonObject.empty());
					String local = posicao.getString("local").orElse("?");
					String zona = posicao.getString("zona").orElse("?");
					String porto = posicao.getString("porto").orElse("");
					navios.add(jogador + "=" + local + (porto.isBlank() ? " em " + zona
							: " em " + porto + "/" + (zona.isBlank() ? "?" : zona)));
				}
			}
		});
		if (!navios.isEmpty()) {
			texto.append("\nNavios públicos: ").append(String.join(", ", navios));
		}
		List<String> npcs = new ArrayList<>();
		publica.getArray("npcs").ifPresent(array -> {
			for (JsonValue valor : array.values()) {
				if (valor instanceof JsonObject npc) {
					npcs.add(npc.getString("id").orElse("?") + "="
							+ npc.getString("embarcacao").orElse("?") + " em "
							+ npc.getString("zona").orElse("?"));
				}
			}
		});
		if (!npcs.isEmpty()) {
			texto.append("\nNPCs públicos: ").append(String.join(", ", npcs));
		}
		mesaArea.setText(texto.toString());
	}

	private void atualizarRecursos(JsonObject privada, JsonObject payloadCompleto) {
		JsonObject recursos = privada.getObject("recursos").orElse(JsonObject.empty());
		if (recursos.isEmpty() && payloadCompleto != null) {
			recursos = payloadCompleto.getObject("preparacao")
					.flatMap(preparacao -> preparacao.getObject("privada"))
					.orElse(JsonObject.empty());
		}
		if (recursos.isEmpty()) {
			recursosArea.setText("Aguardando visão privada do jogador.");
			return;
		}
		StringBuilder texto = new StringBuilder();
		JsonObject capitao = recursos.getObject("capitao").orElse(null);
		if (capitao != null) {
			texto.append("Capitão: ").append(capitao.getString("nome").orElse("?"))
					.append(" (").append(capitao.getString("nacionalidade").orElse("?")).append(", ")
					.append(capitao.getString("portoOrigem").orElse("?")).append(")");
			JsonObject pericias = capitao.getObject("pericias").orElse(null);
			if (pericias != null) {
				texto.append("\nPerícias: N").append(numeroInteiro(pericias, "navegacao"))
						.append(" R").append(numeroInteiro(pericias, "rastrear"))
						.append(" L").append(numeroInteiro(pericias, "lideranca"))
						.append(" I").append(numeroInteiro(pericias, "influencia"));
			}
		} else {
			texto.append("Capitão: aguardando revelação da preparação");
		}
		JsonObject navio = recursos.getObject("navio").orElse(null);
		if (navio != null) {
			texto.append("\nNavio: ").append(navio.getString("tipoRotulo")
					.or(() -> navio.getString("tipo")).orElse("?"))
					.append(" | rigidez ").append(numeroInteiro(navio, "rigidez"))
					.append(" | carga ").append(numeroInteiro(navio, "carga"))
					.append(" | tripulação ").append(numeroInteiro(navio, "tripulacao"))
					.append(" | canhões ").append(numeroInteiro(navio, "canhoes"))
					.append(" | manobrabilidade ").append(numeroInteiro(navio, "manobrabilidade"));
		} else {
			texto.append("\nNavio: aguardando escolha/revelação");
		}
		JsonObject danos = recursos.getObject("danos").orElse(JsonObject.empty());
		texto.append("\nDanos/localizações: ").append(danos.isEmpty() ? "—" : mapaValores(danos));
		texto.append("\nOuro: ").append(valorOuAusente(recursos, "ouro"));
		if (recursos.get("ouroEnterrado") != null
				&& numeroInteiro(recursos, "ouroEnterrado") > 0) {
			texto.append("\nOuro enterrado (privado): ").append(numeroInteiro(recursos, "ouroEnterrado"));
		}
		if (recursos.get("pontosSecretos") != null) {
			texto.append("\nPontos secretos (privado): ").append(numeroInteiro(recursos, "pontosSecretos"));
		}
		texto.append("\nTripulantes atuais: ").append(numeroInteiro(recursos, "tripulacaoAtual"));
		texto.append("\nModificações: ").append(listaOuValor(recursos, "modificacoes"));
		texto.append("\nArmas especiais: ").append(listaOuValor(recursos, "armasEspeciais"));
		texto.append("\nCarga: ").append(listaOuValor(recursos, "carga"));
		texto.append("\nCartas: ").append(listaOuValor(recursos, "cartas"));
		texto.append("\nMissão: ").append(valorOuAusente(recursos, "missao"));
		texto.append("\nRumor: ").append(valorOuAusente(recursos, "rumor"));
		texto.append("\nEspecialistas: ").append(listaOuValor(recursos, "especialistas"));
		if (recursos.getArray("rumoresVisiveis").isPresent()) {
			texto.append("\nRumores visíveis: ").append(listaOuValor(recursos, "rumoresVisiveis"));
		}
		JsonObject porto = privada.getObject("porto").orElse(null);
		if (porto != null) {
			texto.append("\nPorto (privado): ").append(porto.getString("porto").orElse("?"));
			if (porto.getBoolean("compraEmAndamento").orElse(false)) {
				texto.append("\nConsulta de compra (privada, interpretação ")
						.append(porto.getString("interpretacaoPreco").orElse("?"))
						.append("):");
				for (JsonValue valor : porto.getArray("oferta").orElse(JsonArray.empty()).values()) {
					if (valor instanceof JsonObject item) {
						texto.append("\n  ").append(item.getString("id").orElse("?"))
								.append(" — ").append(item.getString("mercadoria").orElse("?"));
					}
				}
			}
		}
		recursosArea.setText(texto.toString());
	}

	private void atualizarTestes(JsonObject publica) {
		JsonArray testes = publica.getArray("testesPericia").orElse(JsonArray.empty());
		List<String> linhas = new ArrayList<>();
		for (JsonValue valor : testes.values()) {
			if (valor instanceof JsonObject teste) {
				StringBuilder linha = new StringBuilder();
				linha.append(teste.getString("jogador").orElse("?")).append(" — ")
						.append(teste.getString("pericia").orElse("?")).append(": ")
						.append(numeroInteiro(teste, "quantidadeDados")).append(" dado(s)");
				JsonArray modificadores = teste.getArray("modificadores").orElse(JsonArray.empty());
				if (!modificadores.isEmpty()) {
					linha.append(" (mod. ").append(numeroInteiro(teste, "totalModificadores")).append(")");
				}
				linha.append(", sucessos: ").append(numeroInteiro(teste, "sucessos"))
						.append(", soma: ").append(numeroInteiro(teste, "somaNumerica"))
						.append(" → ").append(teste.getBoolean("sucesso").orElse(false) ? "SUCESSO" : "FALHA");
				linhas.add(linha.toString());
			}
		}
		testesArea.setText(linhas.isEmpty() ? "Sem testes de perícia registrados." : String.join("\n", linhas));
	}

	private void atualizarHistorico(JsonObject publica, JsonObject payloadCompleto) {
		JsonArray eventos = publica.getArray("eventos").orElse(null);
		if (eventos == null && payloadCompleto != null) {
			eventos = payloadCompleto.getArray("eventos").orElse(null);
		}
		if (eventos == null) {
			eventos = JsonArray.empty();
		}
		List<String> linhas = new ArrayList<>();
		for (JsonValue valor : eventos.values()) {
			if (valor instanceof JsonObject evento) {
				String linha = evento.getString("jogador").orElse("?") + ": "
						+ evento.getString("acao").orElse("?");
				String detalhe = evento.getString("detalhe").orElse("");
				if (!detalhe.isBlank()) {
					linha += " — " + detalhe;
				}
				linhas.add(linha);
			}
		}
		historicoArea.setText(linhas.isEmpty() ? "Sem ações públicas registradas." : String.join("\n", linhas));
	}

	private void atualizarMensagensPrivadas(JsonObject privada) {
		JsonArray mensagens = privada.getArray("mensagensPrivadas").orElse(JsonArray.empty());
		List<String> linhas = new ArrayList<>();
		for (JsonValue valor : mensagens.values()) {
			if (valor instanceof JsonObject mensagem) {
				linhas.add(mensagem.getString("texto").orElse(""));
			}
		}
		mensagensArea.setText(linhas.isEmpty() ? "Sem mensagens privadas." : String.join("\n", linhas));
	}

	private static List<String> textos(JsonArray array) {
		List<String> resultado = new ArrayList<>();
		for (JsonValue valor : array.values()) {
			if (valor != null && !(valor instanceof JsonNull)) {
				resultado.add(String.valueOf(valor.toJavaObject()));
			}
		}
		return resultado;
	}

	private static String mapaValores(JsonObject objeto) {
		if (objeto.isEmpty()) {
			return "—";
		}
		List<String> partes = new ArrayList<>();
		for (String chave : objeto.keys()) {
			partes.add(chave + "=" + formatarValor(objeto.get(chave)));
		}
		return String.join(", ", partes);
	}

	private static String valorOuAusente(JsonObject objeto, String chave) {
		JsonValue valor = objeto.get(chave);
		if (valor == null || valor instanceof JsonNull) {
			return "—";
		}
		String formatado = formatarValor(valor);
		return formatado.isBlank() ? "—" : formatado;
	}

	private static String listaOuValor(JsonObject objeto, String chave) {
		JsonValue valor = objeto.get(chave);
		if (valor == null || valor instanceof JsonNull) {
			return "—";
		}
		if (valor instanceof JsonArray array) {
			if (array.isEmpty()) {
				return "nenhuma";
			}
			List<String> itens = new ArrayList<>();
			for (JsonValue item : array.values()) {
				if (item instanceof JsonObject objetoItem) {
					itens.add(objetoItem.getString("id").or(() -> objetoItem.getString("texto"))
							.orElse(String.valueOf(item.toJavaObject())));
				} else {
					itens.add(formatarValor(item));
				}
			}
			return itens.size() + " (" + String.join(", ", itens) + ")";
		}
		return formatarValor(valor);
	}

	private static String formatarValor(JsonValue valor) {
		if (valor == null || valor instanceof JsonNull) {
			return "—";
		}
		if (valor instanceof JsonObject objeto) {
			return mapaValores(objeto);
		}
		if (valor instanceof JsonArray array) {
			List<String> itens = new ArrayList<>();
			for (JsonValue item : array.values()) {
				itens.add(formatarValor(item));
			}
			return "[" + String.join(", ", itens) + "]";
		}
		return String.valueOf(valor.toJavaObject());
	}

	private static int numeroInteiro(JsonObject objeto, String chave) {
		return objeto.getNumber(chave).map(BigDecimal::intValue).orElse(0);
	}
}
