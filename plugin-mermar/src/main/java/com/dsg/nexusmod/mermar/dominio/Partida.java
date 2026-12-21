package com.dsg.nexusmod.mermar.dominio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonValue;

/**
 * Estado canônico mínimo de uma partida iniciada. Valida a identidade do
 * jogador, garante ordem e aplicação única das sequências recebidas, mantém
 * decisões pendentes sem avançar automaticamente e gera a visão autorizada de
 * cada participante (pública + privada apenas do próprio jogador).
 */
public final class Partida {

	public static final String ACAO_RESOLVER_DECISAO = "RESOLVER_DECISAO";

	public record Evento(long sequencia, String jogadorId, String acao) {

		public JsonObject paraJson() {
			return JsonObject.builder()
					.put("sequencia", BigDecimal.valueOf(sequencia))
					.put("jogador", jogadorId)
					.put("acao", acao)
					.build();
		}
	}

	public record DecisaoPendente(String id, String jogadorId, String descricao, List<String> opcoes) {

		public DecisaoPendente {
			Objects.requireNonNull(id, "id é obrigatório");
			Objects.requireNonNull(jogadorId, "jogador é obrigatório");
			Objects.requireNonNull(descricao, "descrição é obrigatória");
			opcoes = List.copyOf(Objects.requireNonNull(opcoes, "opções são obrigatórias"));
		}

		public JsonObject paraJson() {
			List<JsonValue> valores = new ArrayList<>(opcoes.size());
			for (String opcao : opcoes) {
				valores.add(new com.dsg.nexusmod.json.JsonString(opcao));
			}
			return JsonObject.builder()
					.put("id", id)
					.put("jogador", jogadorId)
					.put("descricao", descricao)
					.put("opcoes", JsonArray.of(valores.toArray(JsonValue[]::new)))
					.build();
		}
	}

	public record ResultadoComando(boolean aplicado, boolean duplicado, long sequencia, JsonObject resultado) {

		public JsonObject paraJson() {
			return JsonObject.builder()
					.put("sequencia", BigDecimal.valueOf(sequencia))
					.put("aplicado", aplicado)
					.put("duplicado", duplicado)
					.put("resultado", resultado == null ? JsonObject.empty() : resultado)
					.build();
		}
	}

	private final String id;
	private final List<String> jogadores;
	private final Map<String, Long> ultimaSequenciaPorJogador = new LinkedHashMap<>();
	private final Map<String, Map<Long, JsonObject>> resultadosPorJogador = new LinkedHashMap<>();
	private final List<Evento> eventos = new ArrayList<>();
	private final Map<String, JsonObject> estadosPrivados = new LinkedHashMap<>();
	private DecisaoPendente decisaoPendente;
	private long versao;
	private boolean encerrada;

	public Partida(String id, Collection<String> jogadores) {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("id da partida é obrigatório");
		}
		if (jogadores == null || jogadores.isEmpty()) {
			throw new IllegalArgumentException("partida exige ao menos um jogador");
		}
		LinkedHashSet<String> unicos = new LinkedHashSet<>();
		for (String jogador : jogadores) {
			if (jogador == null || jogador.isBlank()) {
				throw new IllegalArgumentException("identificação de jogador inválida");
			}
			if (!unicos.add(jogador)) {
				throw new IllegalArgumentException("jogador duplicado na partida: " + jogador);
			}
		}
		this.id = id;
		this.jogadores = List.copyOf(unicos);
	}

	public synchronized ResultadoComando aplicarComando(String jogadorId, long sequencia, JsonObject comando) {
		validarJogador(jogadorId);
		if (encerrada) {
			throw new RegraJogoException(RegraJogoException.PARTIDA_ENCERRADA, "A partida já foi encerrada");
		}
		if (sequencia < 1) {
			throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO,
					"Sequência de comando deve ser maior que zero");
		}
		long ultima = ultimaSequenciaPorJogador.getOrDefault(jogadorId, 0L);
		if (sequencia <= ultima) {
			Map<Long, JsonObject> resultados = resultadosPorJogador.get(jogadorId);
			JsonObject anterior = resultados == null ? null : resultados.get(sequencia);
			return new ResultadoComando(false, true, sequencia,
					anterior == null ? JsonObject.empty() : anterior);
		}
		if (sequencia != ultima + 1) {
			throw new RegraJogoException(RegraJogoException.FORA_DE_ORDEM,
					"Sequência fora de ordem para " + jogadorId + ": esperada " + (ultima + 1)
							+ ", recebida " + sequencia);
		}
		if (comando == null) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.COMANDO_INVALIDO, "Comando ausente");
		}
		String acao = comando.getString("acao").map(String::trim).filter(texto -> !texto.isEmpty()).orElse(null);
		if (acao == null) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.COMANDO_INVALIDO,
					"Comando deve informar 'acao'");
		}
		if (decisaoPendente != null) {
			boolean resolve = ACAO_RESOLVER_DECISAO.equals(acao)
					&& decisaoPendente.jogadorId().equals(jogadorId)
					&& decisaoPendente.id().equals(comando.getString("decisaoId").orElse(""));
			if (!resolve) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.AGUARDANDO_DECISAO,
						"Partida aguarda decisão pendente de " + decisaoPendente.jogadorId());
			}
			decisaoPendente = null;
		}
		Evento evento = new Evento(sequencia, jogadorId, acao);
		eventos.add(evento);
		JsonObject resultado = JsonObject.builder()
				.put("sequencia", BigDecimal.valueOf(sequencia))
				.put("jogador", jogadorId)
				.put("acao", acao)
				.build();
		resultadosPorJogador.computeIfAbsent(jogadorId, chave -> new LinkedHashMap<>()).put(sequencia, resultado);
		ultimaSequenciaPorJogador.put(jogadorId, sequencia);
		versao++;
		return new ResultadoComando(true, false, sequencia, resultado);
	}

	public synchronized void definirDecisaoPendente(String idDecisao, String jogadorId, String descricao,
			List<String> opcoes) {
		validarJogador(jogadorId);
		if (idDecisao == null || idDecisao.isBlank() || descricao == null || descricao.isBlank()) {
			throw new RegraJogoException(RegraJogoException.DECISAO_INVALIDA,
					"Decisão pendente exige identificação e descrição");
		}
		if (decisaoPendente != null && !decisaoPendente.id().equals(idDecisao)) {
			throw new RegraJogoException(RegraJogoException.DECISAO_INVALIDA,
					"Já existe decisão pendente " + decisaoPendente.id());
		}
		decisaoPendente = new DecisaoPendente(idDecisao, jogadorId, descricao, opcoes == null ? List.of() : opcoes);
		versao++;
	}

	public synchronized void resolverDecisao(String idDecisao, String jogadorId) {
		validarJogador(jogadorId);
		if (decisaoPendente == null || !decisaoPendente.id().equals(idDecisao)) {
			throw new RegraJogoException(RegraJogoException.DECISAO_INVALIDA,
					"Não existe decisão pendente com identificação " + idDecisao);
		}
		if (!decisaoPendente.jogadorId().equals(jogadorId)) {
			throw new RegraJogoException(RegraJogoException.DECISAO_INVALIDA,
					"Somente " + decisaoPendente.jogadorId() + " pode resolver esta decisão");
		}
		decisaoPendente = null;
		versao++;
	}

	public synchronized void definirEstadoPrivado(String jogadorId, JsonObject privado) {
		validarJogador(jogadorId);
		estadosPrivados.put(jogadorId, privado == null ? JsonObject.empty() : privado);
		versao++;
	}

	public synchronized JsonObject visaoPara(String jogadorId) {
		validarJogador(jogadorId);
		List<JsonValue> eventosJson = new ArrayList<>(eventos.size());
		for (Evento evento : eventos) {
			eventosJson.add(evento.paraJson());
		}
		JsonObject.Builder builder = JsonObject.builder()
				.put("partida", id)
				.put("versao", BigDecimal.valueOf(versao))
				.put("estado", encerrada ? "ENCERRADA" : "EM_ANDAMENTO")
				.putStrings("jogadores", jogadores)
				.put("eventos", JsonArray.of(eventosJson.toArray(JsonValue[]::new)))
				.put("privado", estadosPrivados.getOrDefault(jogadorId, JsonObject.empty()));
		if (decisaoPendente != null) {
			if (decisaoPendente.jogadorId().equals(jogadorId)) {
				builder.put("decisaoPendente", decisaoPendente.paraJson());
			} else {
				builder.put("aguardandoJogador", decisaoPendente.jogadorId());
			}
		}
		return builder.build();
	}

	public synchronized void encerrar() {
		if (!encerrada) {
			encerrada = true;
			versao++;
		}
	}

	public String id() {
		return id;
	}

	public synchronized List<String> jogadores() {
		return jogadores;
	}

	public synchronized long versao() {
		return versao;
	}

	public synchronized long ultimaSequencia(String jogadorId) {
		return ultimaSequenciaPorJogador.getOrDefault(jogadorId, 0L);
	}

	public synchronized List<Evento> eventos() {
		return List.copyOf(eventos);
	}

	public synchronized int totalEventos() {
		return eventos.size();
	}

	public synchronized DecisaoPendente decisaoPendente() {
		return decisaoPendente;
	}

	public synchronized JsonObject estadoPrivado(String jogadorId) {
		return estadosPrivados.get(jogadorId);
	}

	private void validarJogador(String jogadorId) {
		if (jogadorId == null || !jogadores.contains(jogadorId)) {
			throw new RegraJogoException(RegraJogoException.JOGADOR_DESCONHECIDO,
					"Jogador não pertence à partida: " + jogadorId);
		}
	}

	/**
	 * Consome a sequência de um comando recusado por regra de negócio, para
	 * que o cliente continue na sequência seguinte sem repetir a tentativa.
	 */
	private RegraJogoException registrarRejeicao(String jogadorId, long sequencia, String codigo, String mensagem) {
		JsonObject rejeicao = JsonObject.builder()
				.put("rejeitado", true)
				.put("codigo", codigo)
				.put("mensagem", mensagem)
				.build();
		resultadosPorJogador.computeIfAbsent(jogadorId, chave -> new LinkedHashMap<>()).put(sequencia, rejeicao);
		ultimaSequenciaPorJogador.put(jogadorId, sequencia);
		return new RegraJogoException(codigo, mensagem);
	}
}
