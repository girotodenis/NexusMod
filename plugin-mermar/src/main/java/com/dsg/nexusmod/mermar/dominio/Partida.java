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
import com.dsg.nexusmod.json.JsonNull;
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

	public record Evento(long sequencia, String jogadorId, String acao, String detalhePublico) {

		public Evento {
			detalhePublico = detalhePublico == null ? "" : detalhePublico;
		}

		public Evento(long sequencia, String jogadorId, String acao) {
			this(sequencia, jogadorId, acao, "");
		}

		public JsonObject paraJson() {
			JsonObject.Builder builder = JsonObject.builder()
					.put("sequencia", BigDecimal.valueOf(sequencia))
					.put("jogador", jogadorId)
					.put("acao", acao)
					.put("publico", true);
			if (!detalhePublico.isBlank()) {
				builder.put("detalhe", detalhePublico);
			}
			return builder.build();
		}
	}

	public record MensagemPrivada(long ordem, String destinatarioId, String texto) {

		public JsonObject paraJson() {
			return JsonObject.builder()
					.put("ordem", BigDecimal.valueOf(ordem))
					.put("destinatario", destinatarioId)
					.put("texto", texto)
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
	private final Preparacao preparacao;
	private final Map<String, Long> ultimaSequenciaPorJogador = new LinkedHashMap<>();
	private final Map<String, Map<Long, JsonObject>> resultadosPorJogador = new LinkedHashMap<>();
	private final List<Evento> eventos = new ArrayList<>();
	private final List<MensagemPrivada> mensagensPrivadas = new ArrayList<>();
	private final Map<String, JsonObject> estadosPrivados = new LinkedHashMap<>();
	private final Map<String, PosicaoNavio> posicoesNavios = new LinkedHashMap<>();
	private final Map<String, Integer> ouroEnterrado = new LinkedHashMap<>();
	private final Tabuleiro tabuleiro;
	private DecisaoPendente decisaoPendente;
	private int rodada;
	private String jogadorAtivo;
	private int acoesRestantes;
	private long versao;
	private boolean encerrada;

	public Partida(String id, Collection<String> jogadores) {
		this(id, jogadores, null);
	}

	public Partida(String id, Collection<String> jogadores, Preparacao preparacao) {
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
		if (preparacao != null && !preparacao.jogadores().equals(this.jogadores)) {
			throw new IllegalArgumentException("Jogadores da preparação não correspondem aos da partida");
		}
		this.preparacao = preparacao;
		this.tabuleiro = preparacao == null ? null : new Tabuleiro(preparacao);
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
		if (preparacao != null && Preparacao.ACAO_ESCOLHER_NAVIO.equals(acao)) {
			if (!preparacao.revelada()) {
				return aplicarComandoPreparacao(jogadorId, sequencia, acao, comando);
			}
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.DECISAO_INVALIDA,
					"A escolha secreta de embarcação já foi revelada");
		}
		String opcaoEscolhida = null;
		if (decisaoPendente != null) {
			boolean resolve = ACAO_RESOLVER_DECISAO.equals(acao)
					&& decisaoPendente.jogadorId().equals(jogadorId)
					&& decisaoPendente.id().equals(comando.getString("decisaoId").orElse(""));
			if (!resolve) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.AGUARDANDO_DECISAO,
						"Partida aguarda decisão pendente de " + decisaoPendente.jogadorId());
			}
			opcaoEscolhida = comando.getString("opcao").map(String::trim)
					.filter(texto -> !texto.isEmpty()).orElse(null);
			if (opcaoEscolhida != null && !decisaoPendente.opcoes().isEmpty()
					&& !decisaoPendente.opcoes().contains(opcaoEscolhida)) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.DECISAO_INVALIDA,
						"Opção ilegal para a decisão " + decisaoPendente.id() + ": " + opcaoEscolhida);
			}
			decisaoPendente = null;
		}
		Evento evento = new Evento(sequencia, jogadorId, acao);
		eventos.add(evento);
		JsonObject.Builder resultadoBuilder = JsonObject.builder()
				.put("sequencia", BigDecimal.valueOf(sequencia))
				.put("jogador", jogadorId)
				.put("acao", acao);
		if (opcaoEscolhida != null) {
			resultadoBuilder.put("opcao", opcaoEscolhida);
		}
		JsonObject resultado = resultadoBuilder.build();
		resultadosPorJogador.computeIfAbsent(jogadorId, chave -> new LinkedHashMap<>()).put(sequencia, resultado);
		ultimaSequenciaPorJogador.put(jogadorId, sequencia);
		versao++;
		return new ResultadoComando(true, false, sequencia, resultado);
	}

	private ResultadoComando aplicarComandoPreparacao(String jogadorId, long sequencia, String acao,
			JsonObject comando) {
		String tipoTexto = comando.getString("navio")
				.or(() -> comando.getString("tipoNavio"))
				.map(String::trim)
				.orElse("");
		TipoNavio tipo;
		try {
			tipo = TipoNavio.valueOf(tipoTexto);
		} catch (IllegalArgumentException e) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.DECISAO_INVALIDA,
					"Escolha inicial inválida: informe ESCUNA ou CARAVELA");
		}
		Preparacao.ResultadoEscolha escolha;
		try {
			escolha = preparacao.escolherNavio(jogadorId, tipo);
		} catch (RegraJogoException e) {
			throw registrarRejeicao(jogadorId, sequencia, e.codigo(), e.getMessage());
		}
		JsonObject resultado = JsonObject.builder()
				.put("sequencia", BigDecimal.valueOf(sequencia))
				.put("jogador", jogadorId)
				.put("acao", acao)
				.put("navio", tipo.name())
				.put("aplicado", escolha.aplicado())
				.put("duplicado", escolha.duplicado())
				.put("revelada", preparacao.revelada())
				.build();
		resultadosPorJogador.computeIfAbsent(jogadorId, chave -> new LinkedHashMap<>()).put(sequencia, resultado);
		ultimaSequenciaPorJogador.put(jogadorId, sequencia);
		if (escolha.duplicado()) {
			return new ResultadoComando(false, true, sequencia, resultado);
		}
		eventos.add(new Evento(sequencia, jogadorId, acao));
		versao++;
		if (escolha.revelou()) {
			versao++;
		}
		sincronizarAndamentoComPreparacao();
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
		VisaoPublica publica = visaoPublicaPara(jogadorId);
		VisaoPrivada privada = visaoPrivadaPara(jogadorId);
		JsonObject.Builder builder = JsonObject.builder()
				.put("partida", id)
				.put("versao", BigDecimal.valueOf(versao))
				.put("estado", encerrada ? "ENCERRADA" : "EM_ANDAMENTO")
				.putStrings("jogadores", jogadores)
				.put("eventos", eventosJsonArray())
				.put("privado", estadosPrivados.getOrDefault(jogadorId, JsonObject.empty()))
				.put("visaoPublica", publica.paraJson())
				.put("visaoPrivada", privada.paraJson());
		if (preparacao != null) {
			builder.put("preparacao", preparacao.visaoPara(jogadorId).paraJson());
		}
		if (decisaoPendente != null) {
			if (decisaoPendente.jogadorId().equals(jogadorId)) {
				builder.put("decisaoPendente", decisaoPendente.paraJson());
			} else {
				builder.put("aguardandoJogador", decisaoPendente.jogadorId());
			}
		}
		return builder.build();
	}

	/**
	 * Visão pública calculada no servidor: idêntica para todos os participantes
	 * e sem dados privados de qualquer jogador.
	 */
	public synchronized VisaoPublica visaoPublicaPara(String jogadorId) {
		validarJogador(jogadorId);
		sincronizarAndamentoComPreparacao();
		JsonObject.Builder builder = JsonObject.builder()
				.put("partida", id)
				.put("versao", BigDecimal.valueOf(versao))
				.put("estado", encerrada ? "ENCERRADA" : "EM_ANDAMENTO")
				.put("fase", fasePublica())
				.putStrings("jogadores", jogadores)
				.put("rodada", BigDecimal.valueOf(rodada))
				.put("jogadorAtivo", jogadorAtivo == null ? "" : jogadorAtivo)
				.put("acoesRestantes", BigDecimal.valueOf(acoesRestantes))
				.put("aguardandoDecisaoDe", decisaoPendente == null ? "" : decisaoPendente.jogadorId())
				.put("aguardandoJogador", decisaoPendente == null ? "" : decisaoPendente.jogadorId())
				.put("eventos", eventosJsonArray());
		if (tabuleiro != null) {
			JsonObject mesa = tabuleiro.visaoPublicaJson();
			builder.put("tabuleiro", mesa);
			for (String chave : mesa.keys()) {
				builder.put(chave, mesa.get(chave));
			}
		} else {
			builder.put("mapaPlaceholder", false).put("avisoMapa", "");
		}
		builder.put("navios", naviosPublicosJson());
		builder.put("posicoes", posicoesPublicasJson());
		return new VisaoPublica(builder.build());
	}

	/**
	 * Visão privada calculada exclusivamente para o destinatário.
	 */
	public synchronized VisaoPrivada visaoPrivadaPara(String jogadorId) {
		validarJogador(jogadorId);
		sincronizarAndamentoComPreparacao();
		JsonObject estadoPrivado = estadosPrivados.getOrDefault(jogadorId, JsonObject.empty());
		JsonObject preparacaoPrivada = preparacao == null ? JsonObject.empty()
				: preparacao.visaoPara(jogadorId).privada();
		JsonObject recursos = montarRecursos(jogadorId, preparacaoPrivada, estadoPrivado);
		JsonObject.Builder builder = JsonObject.builder()
				.put("jogador", jogadorId)
				.put("recursos", recursos)
				.put("dados", estadoPrivado)
				.put("mensagensPrivadas", mensagensPrivadasJson(jogadorId));
		if (decisaoPendente != null && decisaoPendente.jogadorId().equals(jogadorId)) {
			builder.put("decisaoPendente", decisaoPendente.paraJson());
		}
		if (!preparacaoPrivada.isEmpty()) {
			builder.put("preparacao", preparacaoPrivada);
		}
		return new VisaoPrivada(jogadorId, builder.build());
	}

	private JsonArray eventosJsonArray() {
		List<JsonValue> eventosJson = new ArrayList<>(eventos.size());
		for (Evento evento : eventos) {
			eventosJson.add(evento.paraJson());
		}
		return JsonArray.of(eventosJson.toArray(JsonValue[]::new));
	}

	private JsonArray mensagensPrivadasJson(String jogadorId) {
		List<JsonValue> mensagens = new ArrayList<>();
		for (MensagemPrivada mensagem : mensagensPrivadas) {
			if (mensagem.destinatarioId().equals(jogadorId)) {
				mensagens.add(mensagem.paraJson());
			}
		}
		return JsonArray.of(mensagens.toArray(JsonValue[]::new));
	}

	private JsonObject montarRecursos(String jogadorId, JsonObject preparacaoPrivada, JsonObject estadoPrivado) {
		Map<String, JsonValue> valores = new LinkedHashMap<>();
		for (String chave : List.of("capitao", "navio", "posicao", "locaisImpacto", "tripulacao", "ouro",
				"cartasGloria")) {
			JsonValue valor = preparacaoPrivada.get(chave);
			if (valor != null) {
				valores.put(chave, valor);
			}
		}
		for (String chave : estadoPrivado.keys()) {
			valores.put(chave, estadoPrivado.get(chave));
		}
		valores.putIfAbsent("carga", JsonArray.empty());
		if (!valores.containsKey("cartas")) {
			JsonValue cartasGloria = valores.get("cartasGloria");
			valores.put("cartas", cartasGloria == null ? JsonArray.empty() : cartasGloria);
		}
		valores.putIfAbsent("missao", JsonNull.INSTANCE);
		valores.putIfAbsent("rumor", JsonNull.INSTANCE);
		if (!valores.containsKey("danos")) {
			JsonValue locaisImpacto = valores.get("locaisImpacto");
			valores.put("danos", locaisImpacto == null ? JsonObject.empty() : locaisImpacto);
		}
		JsonObject.Builder builder = JsonObject.builder();
		for (Map.Entry<String, JsonValue> entrada : valores.entrySet()) {
			builder.put(entrada.getKey(), entrada.getValue());
		}
		builder.put("ouroEnterrado", BigDecimal.valueOf(ouroEnterrado.getOrDefault(jogadorId, 0)));
		return builder.build();
	}

	private JsonObject posicoesPublicasJson() {
		JsonObject.Builder builder = JsonObject.builder();
		if (preparacao == null || !preparacao.revelada()) {
			return builder.build();
		}
		for (String jogador : jogadores) {
			PosicaoNavio posicao = posicoesNavios.get(jogador);
			if (posicao != null) {
				builder.put(jogador, posicao.paraJson());
			}
		}
		return builder.build();
	}

	private JsonArray naviosPublicosJson() {
		List<JsonValue> naviosJson = new ArrayList<>();
		if (preparacao == null || !preparacao.revelada()) {
			return JsonArray.of(naviosJson.toArray(JsonValue[]::new));
		}
		for (String jogador : jogadores) {
			PosicaoNavio posicao = posicoesNavios.get(jogador);
			if (posicao == null) {
				continue;
			}
			Capitao capitao = preparacao.capitao(jogador);
			Navio navio = preparacao.navio(jogador);
			naviosJson.add(JsonObject.builder()
					.put("jogador", jogador)
					.put("posicao", posicao.paraJson())
					.put("capitao", capitaoPublicoJson(capitao))
					.put("navio", navioPublicoJson(navio))
					.put("gloriaPublica", BigDecimal.valueOf(tabuleiro == null ? 0
							: tabuleiro.gloriaPorJogador().getOrDefault(jogador, 0)))
					.put("recompensas", JsonArray.empty())
					.build());
		}
		return JsonArray.of(naviosJson.toArray(JsonValue[]::new));
	}

	private static JsonObject capitaoPublicoJson(Capitao capitao) {
		return JsonObject.builder()
				.put("id", capitao.id())
				.put("nome", capitao.nome())
				.put("nacionalidade", capitao.nacionalidade().name())
				.put("portoOrigem", capitao.portoOrigem())
				.put("pericias", JsonObject.builder()
						.put("navegacao", BigDecimal.valueOf(capitao.pericias().navegacao()))
						.put("rastrear", BigDecimal.valueOf(capitao.pericias().rastrear()))
						.put("lideranca", BigDecimal.valueOf(capitao.pericias().lideranca()))
						.put("influencia", BigDecimal.valueOf(capitao.pericias().influencia()))
						.build())
				.put("habilidadeEspecial", capitao.habilidadeEspecial())
				.put("placeholder", capitao.placeholder())
				.build();
	}

	private static JsonObject navioPublicoJson(Navio navio) {
		return JsonObject.builder()
				.put("id", navio.id())
				.put("tipo", navio.tipo().name())
				.put("tipoRotulo", navio.tipo().rotulo())
				.put("rigidez", BigDecimal.valueOf(navio.rigidez()))
				.put("carga", BigDecimal.valueOf(navio.carga()))
				.put("tripulacao", BigDecimal.valueOf(navio.tripulacao()))
				.put("canhoes", BigDecimal.valueOf(navio.canhoes()))
				.put("manobrabilidade", BigDecimal.valueOf(navio.manobrabilidade()))
				.put("placeholder", navio.placeholder())
				.build();
	}

	private String fasePublica() {
		if (encerrada) {
			return "ENCERRADA";
		}
		return preparacao == null ? "EM_ANDAMENTO" : preparacao.fase().name();
	}

	private void sincronizarAndamentoComPreparacao() {
		if (preparacao == null || !preparacao.revelada()) {
			return;
		}
		if (rodada == 0) {
			rodada = 1;
			jogadorAtivo = preparacao.primeiroJogador();
			acoesRestantes = 3;
		}
		for (String jogador : jogadores) {
			posicoesNavios.computeIfAbsent(jogador, this::posicaoInicialDe);
		}
	}

	private PosicaoNavio posicaoInicialDe(String jogador) {
		Preparacao.PosicaoInicial posicao = preparacao.posicao(jogador);
		String porto = posicao.porto() == null ? "" : posicao.porto().trim();
		String zona = posicao.zona() == null ? "" : posicao.zona().trim();
		if (!porto.isEmpty()) {
			return PosicaoNavio.emPorto(zona, porto);
		}
		if (!zona.isEmpty()) {
			return PosicaoNavio.noMar(zona);
		}
		return PosicaoNavio.emPorto(zona, "POSICAO_PENDENTE");
	}

	/**
	 * Atualiza a posição pública de um navio (porto ou mar). As regras de
	 * custo de ação e adjacência pertencem à fase 06; aqui o servidor valida a
	 * coerência entre zona e porto e publica apenas a posição.
	 */
	public synchronized void registrarMovimento(String jogadorId, String zonaId, String portoId) {
		validarJogador(jogadorId);
		sincronizarAndamentoComPreparacao();
		if (tabuleiro == null) {
			throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO,
					"A partida não possui tabuleiro");
		}
		ZonaMaritima zona = tabuleiro.zona(zonaId);
		if (zona == null) {
			throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO,
					"Zona desconhecida no tabuleiro: " + zonaId);
		}
		String portoLimpo = portoId == null ? "" : portoId.trim();
		PosicaoNavio nova;
		if (portoLimpo.isEmpty()) {
			nova = PosicaoNavio.noMar(zona.id());
		} else {
			Porto porto = tabuleiro.porto(portoLimpo);
			if (porto == null || !porto.zonaId().equals(zona.id())) {
				throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO,
						"Porto " + portoLimpo + " não pertence à zona " + zona.id());
			}
			nova = PosicaoNavio.emPorto(zona.id(), porto.id());
		}
		posicoesNavios.put(jogadorId, nova);
		String detalhe = nova.emPorto()
				? "Posição pública: zona " + nova.zonaId() + ", porto " + nova.portoId()
				: "Posição pública: zona " + nova.zonaId() + ", no mar";
		eventos.add(new Evento(0, jogadorId, "MOVER", detalhe));
		versao++;
	}

	public synchronized void registrarEventoPublico(String jogadorId, String acao, String detalhePublico) {
		validarJogador(jogadorId);
		if (acao == null || acao.isBlank()) {
			throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO,
					"Ação do evento público é obrigatória");
		}
		eventos.add(new Evento(0, jogadorId, acao.trim(), detalhePublico));
		versao++;
	}

	public synchronized void registrarMensagemPrivada(String destinatarioId, String texto) {
		validarJogador(destinatarioId);
		if (texto == null || texto.isBlank()) {
			throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO,
					"Mensagem privada não pode ser vazia");
		}
		mensagensPrivadas.add(new MensagemPrivada(mensagensPrivadas.size() + 1L, destinatarioId, texto.trim()));
		versao++;
	}

	/**
	 * Anuncia publicamente um enterro de ouro sem revelar a quantia; o total
	 * enterrado permanece somente na visão privada do dono.
	 */
	public synchronized void anunciarEnterroOuro(String jogadorId, int quantidade) {
		validarJogador(jogadorId);
		if (quantidade <= 0) {
			throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO,
					"Quantidade enterrada deve ser maior que zero");
		}
		ouroEnterrado.merge(jogadorId, quantidade, Integer::sum);
		eventos.add(new Evento(0, jogadorId, "ENTERRO_OURO",
				"Anúncio público: enterro de ouro (quantia não revelada)"));
		versao++;
	}

	public synchronized void revelarDemanda(String portoId) {
		if (tabuleiro == null) {
			throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO,
					"A partida não possui tabuleiro");
		}
		tabuleiro.revelarDemanda(portoId);
		versao++;
	}

	public synchronized void revelarModificacao(String portoId) {
		if (tabuleiro == null) {
			throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO,
					"A partida não possui tabuleiro");
		}
		tabuleiro.revelarModificacao(portoId);
		versao++;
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

	public Preparacao preparacao() {
		return preparacao;
	}

	public synchronized JsonObject estadoPrivado(String jogadorId) {
		return estadosPrivados.get(jogadorId);
	}

	public synchronized Tabuleiro tabuleiro() {
		return tabuleiro;
	}

	public synchronized PosicaoNavio posicaoNavio(String jogadorId) {
		validarJogador(jogadorId);
		sincronizarAndamentoComPreparacao();
		return posicoesNavios.get(jogadorId);
	}

	public synchronized int ouroEnterrado(String jogadorId) {
		validarJogador(jogadorId);
		return ouroEnterrado.getOrDefault(jogadorId, 0);
	}

	public synchronized int rodada() {
		sincronizarAndamentoComPreparacao();
		return rodada;
	}

	public synchronized String jogadorAtivo() {
		sincronizarAndamentoComPreparacao();
		return jogadorAtivo;
	}

	public synchronized int acoesRestantes() {
		sincronizarAndamentoComPreparacao();
		return acoesRestantes;
	}

	public synchronized List<MensagemPrivada> mensagensPrivadas() {
		return List.copyOf(mensagensPrivadas);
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
