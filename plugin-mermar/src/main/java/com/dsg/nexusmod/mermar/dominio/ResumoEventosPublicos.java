package com.dsg.nexusmod.mermar.dominio;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonValue;

/**
 * Traduz eventos públicos em texto seguro para o resumo de início de turno
 * (RN02): nunca expõe ids/nomes de cartas de rumor, mão ou detalhes privados.
 * Usado pelo servidor ao montar {@code resumoTurno}.
 */
public final class ResumoEventosPublicos {

	public static final String TIPO_EVENTO_ATIVO = "EVENTO_ATIVO";
	public static final String TIPO_DEMANDA = "DEMANDA";
	public static final String TIPO_NPC = "NPC";
	public static final String TIPO_MISSAO = "MISSAO";
	public static final String TIPO_EVENTO = "EVENTO";

	private static final Pattern ID_PORTO = Pattern.compile("\\b[Pp]\\d+\\b");
	private static final Pattern ID_ZONA = Pattern.compile("\\b[Zz]\\d+\\b");

	private ResumoEventosPublicos() {
	}

	/** Resolve ids públicos de porto/zona para nomes exibíveis. */
	public interface Nomes {

		Nomes IDENTIDADE = new Nomes() {
			@Override
			public String porto(String id) {
				return id == null ? "" : id;
			}

			@Override
			public String zona(String id) {
				return id == null ? "" : id;
			}
		};

		String porto(String id);

		String zona(String id);
	}

	public record ItemMesa(String tipo, String texto) {

		public JsonObject paraJson() {
			return JsonObject.builder()
					.put("tipo", tipo)
					.put("texto", texto)
					.build();
		}
	}

	public static JsonArray montarMesa(List<Partida.Evento> eventos, String eventoAtivoId,
			String eventoAtivoNome, String eventoAtivoTexto, String detalheResolvido, Nomes nomes) {
		List<JsonValue> itens = new ArrayList<>();
		if (eventoAtivoId != null && !eventoAtivoId.isBlank()) {
			StringBuilder texto = new StringBuilder();
			if (eventoAtivoNome != null && !eventoAtivoNome.isBlank()) {
				texto.append(eventoAtivoNome);
				if (eventoAtivoTexto != null && !eventoAtivoTexto.isBlank()) {
					texto.append(": ");
				}
			}
			if (eventoAtivoTexto != null && !eventoAtivoTexto.isBlank()) {
				texto.append(eventoAtivoTexto);
			}
			if (detalheResolvido != null && !detalheResolvido.isBlank()) {
				if (texto.length() > 0) {
					texto.append(" — ");
				}
				texto.append(detalheResolvido);
			}
			if (texto.length() == 0) {
				texto.append("Evento ativo da rodada");
			}
			itens.add(new ItemMesa(TIPO_EVENTO_ATIVO, texto.toString()).paraJson());
		}
		if (eventos != null) {
			for (Partida.Evento evento : eventos) {
				if (evento == null) {
					continue;
				}
				String tipo = tipoMesa(evento.acao());
				if (tipo == null) {
					continue;
				}
				String texto = textoMesa(evento.acao(), evento.detalhePublico(), nomes);
				if (texto == null || texto.isBlank()) {
					continue;
				}
				itens.add(new ItemMesa(tipo, texto).paraJson());
			}
		}
		return JsonArray.of(itens.toArray(JsonValue[]::new));
	}

	public static JsonArray agruparOutrosJogadores(List<Partida.Evento> eventos, String destinatario,
			Function<String, String> nomeCapitao, Function<String, String> nacaoCapitao, Nomes nomes) {
		Map<String, List<JsonValue>> acoesPorJogador = new LinkedHashMap<>();
		if (eventos != null) {
			for (Partida.Evento evento : eventos) {
				if (evento == null) {
					continue;
				}
				String jogador = evento.jogadorId();
				if (jogador == null || jogador.isBlank() || jogador.equals(destinatario)) {
					continue;
				}
				if (tipoMesa(evento.acao()) != null) {
					continue;
				}
				String frase = fraseAcaoJogador(evento.acao(), evento.detalhePublico(), nomes);
				JsonObject acao = JsonObject.builder()
						.put("acao", normalizarCodigo(evento.acao()))
						.put("texto", frase)
						.build();
				acoesPorJogador.computeIfAbsent(jogador, chave -> new ArrayList<>()).add(acao);
			}
		}
		List<JsonValue> grupos = new ArrayList<>();
		for (Map.Entry<String, List<JsonValue>> entrada : acoesPorJogador.entrySet()) {
			String jogador = entrada.getKey();
			String capitao = nomeCapitao == null ? null : nomeCapitao.apply(jogador);
			if (capitao == null || capitao.isBlank()) {
				capitao = jogador;
			}
			String nacao = nacaoCapitao == null ? "" : nacaoCapitao.apply(jogador);
			grupos.add(JsonObject.builder()
					.put("jogador", jogador)
					.put("capitao", capitao)
					.put("nacao", nacao == null ? "" : nacao)
					.put("acoes", JsonArray.of(entrada.getValue().toArray(JsonValue[]::new)))
					.build());
		}
		return JsonArray.of(grupos.toArray(JsonValue[]::new));
	}

	static String tipoMesa(String acao) {
		String codigo = normalizarCodigo(acao);
		return switch (codigo) {
			case "DEMANDA_TROCADA" -> TIPO_DEMANDA;
			case "MISSAO_REVELADA", "MISSAO" -> TIPO_MISSAO;
			case "NPC_ENTRADA", "NPC_RETORNO", "NPC_MOVIMENTO", "NPC_RASTREIO", "NPC_CONTROLE" -> TIPO_NPC;
			case "EVENTO", "TEMPESTADE", "HABILIDADE_CAPITAO", "GUERRA", "PREMIO", "RECOMPENSA",
					"PERDAO", "MORTE", "SUCESSAO", "APOSENTADORIA", "FIM_DE_JOGO" -> TIPO_EVENTO;
			default -> null;
		};
	}

	static String textoMesa(String acao, String detalhePublico, Nomes nomes) {
		String codigo = normalizarCodigo(acao);
		String texto = detalhePublico == null ? "" : detalhePublico.trim();
		return switch (codigo) {
			case "DEMANDA_TROCADA" -> texto.isBlank() ? "Demanda trocada em um porto" : texto;
			case "MISSAO_REVELADA" -> texto.isBlank() ? "Nova missão revelada" : texto;
			case "MISSAO" -> fraseMissaoMesa(texto);
			default -> texto;
		};
	}

	/** Allowlist de frases públicas para ações de jogadores (RN02). */
	static String fraseAcaoJogador(String acao, String detalhePublico, Nomes nomes) {
		String codigo = normalizarCodigo(acao);
		String detalhe = detalhePublico == null ? "" : detalhePublico.trim();
		return switch (codigo) {
			case "MOVER" -> fraseMovimento(detalhe, nomes);
			case "ACAO_PORTO" -> frasePorto(detalhe, nomes);
			case "RASTREAR" -> fraseRastrear(detalhe, nomes);
			case "ATACAR_MERCANTE", "MERCANTE" -> "Atacou um mercador";
			case "SAQUE", "APLICAR_SAQUE" -> "Aplicou um saque";
			case "PASSAR" -> "Passou a vez";
			case "USAR_CARTA_GLORIA" -> "Usou uma carta de glória";
			case "APOSENTAR" -> "Aposentou o capitão";
			case "DECLARAR_VITORIA" -> "Declarou vitória";
			case "ENTERRAR_OURO" -> "Enterrou ouro em um porto";
			case "ESPECIALISTA" -> "Contratou um especialista";
			case "MALANDRAGEM" -> "Realizou uma malandragem";
			case "ATIVIDADE_NAVAL" -> "Realizou atividade naval";
			default -> "Realizou uma ação pública";
		};
	}

	private static String fraseMissaoMesa(String detalhe) {
		String minusculo = detalhe.toLowerCase(Locale.ROOT);
		if (minusculo.contains("conclu")) {
			return "Uma missão foi concluída";
		}
		if (minusculo.contains("fracass") || minusculo.contains("falh")) {
			return "Uma missão fracassou";
		}
		if (minusculo.contains("reivindic")) {
			return "Uma missão foi reivindicada";
		}
		return "Movimento de missão na mesa";
	}

	private static String fraseMovimento(String detalhe, Nomes nomes) {
		String portoId = idPorto(detalhe);
		if (!portoId.isBlank()) {
			return "Aportou em " + nomePorto(portoId, nomes);
		}
		String zonaId = idZona(detalhe);
		if (!zonaId.isBlank()) {
			return "Navegou para " + nomeZona(zonaId, nomes);
		}
		return "Navegou";
	}

	private static String fraseRastrear(String detalhe, Nomes nomes) {
		String zonaId = idZona(detalhe);
		if (zonaId.isBlank()) {
			return "Rastreou";
		}
		return "Rastreou na zona " + nomeZona(zonaId, nomes);
	}

	private static String frasePorto(String detalhe, Nomes nomes) {
		if (detalhe == null || detalhe.isBlank()) {
			return "Realizou uma ação de porto";
		}
		String texto = detalhe.trim();
		if (texto.startsWith("Vendeu ")) {
			int quantidade = quantidadeCargas(texto, "Vendeu ");
			String porto = nomePortoDetalhe(texto, nomes);
			return "Vendeu " + Math.max(1, quantidade) + " carga(s)"
					+ (porto.isBlank() ? "" : " em " + porto);
		}
		if (texto.startsWith("Comprou ")) {
			if (texto.contains(" carga(s)")) {
				int quantidade = quantidadeCargas(texto, "Comprou ");
				String porto = nomePortoDetalhe(texto, nomes);
				return "Comprou " + Math.max(1, quantidade) + " carga(s)"
						+ (porto.isBlank() ? "" : " em " + porto);
			}
			String porto = nomePortoDetalhe(texto, nomes);
			return "Comprou uma embarcação" + (porto.isBlank() ? "" : " em " + porto);
		}
		if (texto.startsWith("Consulta de compra") || texto.startsWith("Oferta de compra")) {
			String porto = nomePortoDetalhe(texto, nomes);
			return "Consultou ofertas" + (porto.isBlank() ? "" : " em " + porto);
		}
		if (texto.startsWith("Reparou ") || texto.startsWith("Comprou a modificação")
				|| texto.startsWith("Reativou a modificação") || texto.startsWith("Comprou a arma especial")
				|| texto.startsWith("Vendeu a arma especial")) {
			String porto = nomePortoDetalhe(texto, nomes);
			return "Visitou o estaleiro" + (porto.isBlank() ? "" : " em " + porto);
		}
		if (texto.startsWith("Recrutar ") || texto.startsWith("Teste de recrutamento")
				|| texto.startsWith("Recrutamento")) {
			String porto = nomePortoDetalhe(texto, nomes);
			return "Recrutou tripulação" + (porto.isBlank() ? "" : " em " + porto);
		}
		if (texto.startsWith("Atividade de porto: rumor")) {
			return "Obteve 1 rumor";
		}
		if (texto.startsWith("Rumor ")) {
			return "Resolveu um rumor";
		}
		if (texto.startsWith("Missão ") || texto.startsWith("Tentativa de reivindicar a missão")) {
			return "Cuidou de uma missão";
		}
		if (texto.startsWith("Especialista ")) {
			return "Contratou um especialista";
		}
		if (texto.startsWith("Falha no teste de Liderança")) {
			return "Tentou contratar um especialista";
		}
		if (texto.startsWith("Ação de porto")) {
			String porto = nomePortoDetalhe(texto, nomes);
			return "Realizou uma ação de porto" + (porto.isBlank() ? "" : " em " + porto);
		}
		if (texto.startsWith("Enterrou ouro")) {
			return "Enterrou ouro em um porto";
		}
		return "Realizou uma ação de porto";
	}

	private static int quantidadeCargas(String texto, String prefixo) {
		String resto = texto.substring(Math.min(prefixo.length(), texto.length())).trim();
		int fim = 0;
		while (fim < resto.length() && Character.isDigit(resto.charAt(fim))) {
			fim++;
		}
		if (fim == 0) {
			return 1;
		}
		try {
			return Integer.parseInt(resto.substring(0, fim));
		} catch (NumberFormatException e) {
			return 1;
		}
	}

	private static String nomePortoDetalhe(String texto, Nomes nomes) {
		String portoId = idPorto(texto);
		if (portoId.isBlank()) {
			return "";
		}
		return nomePorto(portoId, nomes);
	}

	private static String nomePorto(String portoId, Nomes nomes) {
		String nome = nomes == null ? null : nomes.porto(portoId);
		return nome == null || nome.isBlank() ? portoId : nome;
	}

	private static String nomeZona(String zonaId, Nomes nomes) {
		String nome = nomes == null ? null : nomes.zona(zonaId);
		return nome == null || nome.isBlank() ? zonaId : nome;
	}

	private static String idPorto(String texto) {
		return primeiroId(ID_PORTO, texto);
	}

	private static String idZona(String texto) {
		return primeiroId(ID_ZONA, texto);
	}

	private static String primeiroId(Pattern padrao, String texto) {
		if (texto == null || texto.isBlank()) {
			return "";
		}
		Matcher matcher = padrao.matcher(texto);
		return matcher.find() ? matcher.group().toUpperCase(Locale.ROOT) : "";
	}

	private static String normalizarCodigo(String acao) {
		return acao == null ? "" : acao.trim().toUpperCase(Locale.ROOT);
	}
}
