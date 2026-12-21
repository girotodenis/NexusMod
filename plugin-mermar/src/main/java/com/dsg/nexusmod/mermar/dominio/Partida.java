package com.dsg.nexusmod.mermar.dominio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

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
	public static final String ACAO_MOVER = "MOVER";
	public static final String ACAO_RASTREAR = "RASTREAR";
	public static final String ACAO_PORTO = "ACAO_PORTO";
	public static final String ACAO_PASSAR = "PASSAR";
	public static final String MOTIVO_SEM_EVENTO = "SEM_CARTA_EVENTO";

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
	private final Dado dado;
	private final List<TestePericia> testesPericia = new ArrayList<>();
	private GanchosPartida ganchos = GanchosPartida.NENHUM;
	private DecisaoPendente decisaoPendente;
	private Consumer<String> continuacaoDecisao;
	private Rodada rodadaAtual;
	private Turno turnoAtual;
	private String motivoEncerramento = "";
	private long proximoTesteId = 1;
	private long versao;
	private boolean encerrada;

	public Partida(String id, Collection<String> jogadores) {
		this(id, jogadores, null, Dado.aleatorio());
	}

	public Partida(String id, Collection<String> jogadores, Preparacao preparacao) {
		this(id, jogadores, preparacao, Dado.aleatorio());
	}

	public Partida(String id, Collection<String> jogadores, Preparacao preparacao, Dado dado) {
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
		this.dado = Objects.requireNonNull(dado, "dado de rolagem é obrigatório");
	}

	public synchronized void definirGanchos(GanchosPartida ganchos) {
		this.ganchos = ganchos == null ? GanchosPartida.NENHUM : ganchos;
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
		boolean jogoEmTurnos = preparacao != null && preparacao.revelada();
		if (jogoEmTurnos) {
			sincronizarAndamentoComPreparacao();
		}
		String opcaoEscolhida = null;
		Consumer<String> continuacaoARetomar = null;
		boolean decisaoResolvida = false;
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
			continuacaoARetomar = continuacaoDecisao;
			decisaoPendente = null;
			continuacaoDecisao = null;
			decisaoResolvida = true;
		}
		String detalhePublico = "";
		JsonObject extra = null;
		boolean encerrarTurno = false;
		boolean acaoDeTurnoExecutada = false;
		if (jogoEmTurnos && !decisaoResolvida) {
			if (ACAO_RESOLVER_DECISAO.equals(acao)) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.DECISAO_INVALIDA,
						"Não existe decisão pendente para resolver");
			}
			exigirTurnoDe(jogadorId, sequencia);
			ResultadoAcao resultadoAcao = switch (acao) {
				case ACAO_MOVER -> executarMovimento(jogadorId, sequencia, comando);
				case ACAO_RASTREAR -> executarRastreio(jogadorId, sequencia, comando);
				case ACAO_PORTO -> executarAcaoPorto(jogadorId, sequencia);
				case ACAO_PASSAR -> executarPassar(jogadorId);
				default -> throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.COMANDO_INVALIDO,
						"Ação desconhecida no turno: " + acao);
			};
			detalhePublico = resultadoAcao.detalhePublico();
			extra = resultadoAcao.extra();
			encerrarTurno = resultadoAcao.encerrarTurno();
			acaoDeTurnoExecutada = true;
		}
		eventos.add(new Evento(sequencia, jogadorId, acao, detalhePublico));
		JsonObject.Builder resultadoBuilder = JsonObject.builder()
				.put("sequencia", BigDecimal.valueOf(sequencia))
				.put("jogador", jogadorId)
				.put("acao", acao);
		if (opcaoEscolhida != null) {
			resultadoBuilder.put("opcao", opcaoEscolhida);
		}
		if (!detalhePublico.isBlank()) {
			resultadoBuilder.put("detalhe", detalhePublico);
		}
		if (extra != null) {
			for (String chave : extra.keys()) {
				resultadoBuilder.put(chave, extra.get(chave));
			}
		}
		if (acaoDeTurnoExecutada && decisaoPendente == null
				&& (encerrarTurno || (turnoAtual != null && turnoAtual.acoesRestantes() == 0))) {
			encerrarTurnoAtual();
		}
		if (decisaoResolvida && continuacaoARetomar != null) {
			continuacaoARetomar.accept(opcaoEscolhida == null ? "" : opcaoEscolhida);
		}
		resultadoBuilder.put("rodada", BigDecimal.valueOf(rodadaAtual == null ? 0 : rodadaAtual.numero()))
				.put("jogadorAtivo", turnoAtual == null ? "" : turnoAtual.jogadorId())
				.put("acoesRestantes", BigDecimal.valueOf(turnoAtual == null ? 0 : turnoAtual.acoesRestantes()));
		JsonObject resultado = resultadoBuilder.build();
		resultadosPorJogador.computeIfAbsent(jogadorId, chave -> new LinkedHashMap<>()).put(sequencia, resultado);
		ultimaSequenciaPorJogador.put(jogadorId, sequencia);
		versao++;
		return new ResultadoComando(true, false, sequencia, resultado);
	}

	private record ResultadoAcao(String detalhePublico, JsonObject extra, boolean encerrarTurno) {
	}

	private void exigirTurnoDe(String jogadorId, long sequencia) {
		if (turnoAtual == null) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.FORA_DO_TURNO,
					"Não há turno ativo para " + jogadorId);
		}
		if (!turnoAtual.jogadorId().equals(jogadorId)) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.FORA_DO_TURNO,
					"Não é o turno de " + jogadorId + " (jogador ativo: " + turnoAtual.jogadorId() + ")");
		}
		if (!turnoAtual.possuiAcoes()) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.SEM_ACOES,
					"Sem ações restantes no turno de " + jogadorId);
		}
	}

	private ResultadoAcao executarMovimento(String jogadorId, long sequencia, JsonObject comando) {
		String zonaId = textoObrigatorio(comando, "zona");
		if (zonaId == null) {
			JsonObject destino = comando.getObject("destino").orElse(null);
			if (destino != null) {
				zonaId = textoObrigatorio(destino, "zona");
			}
		}
		String portoId = comando.getString("porto").map(String::trim).orElse("");
		if (!comando.contains("porto")) {
			JsonObject destino = comando.getObject("destino").orElse(null);
			if (destino != null) {
				portoId = destino.getString("porto").map(String::trim).orElse("");
			}
		}
		if (zonaId == null || zonaId.isBlank()) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
					"Movimento deve informar a zona de destino");
		}
		PosicaoNavio origem = posicoesNavios.get(jogadorId);
		if (origem == null) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
					"Posição do navio indisponível para " + jogadorId);
		}
		PosicaoNavio destino = portoId.isBlank() ? PosicaoNavio.noMar(zonaId) : PosicaoNavio.emPorto(zonaId, portoId);
		validarMovimento(jogadorId, sequencia, origem, destino);
		int cargaDescartada = 0;
		if (origem.emPorto() && !destino.emPorto()) {
			cargaDescartada = descartarExcedenteDeCarga(jogadorId);
		}
		posicoesNavios.put(jogadorId, destino);
		turnoAtual.consumirAcao();
		String detalhe = destino.emPorto()
				? "Zona " + destino.zonaId() + ", porto " + destino.portoId()
				: "Zona " + destino.zonaId() + ", no mar";
		if (cargaDescartada > 0) {
			detalhe += " (carga excedente descartada: " + cargaDescartada + ")";
		}
		JsonObject extra = JsonObject.builder()
				.put("origem", origem.paraJson())
				.put("destino", destino.paraJson())
				.put("cargaDescartada", BigDecimal.valueOf(cargaDescartada))
				.build();
		if (!destino.emPorto()) {
			Optional<JanelaSuspensao> suspensao = ganchos.aoEntrarNoMar(this, jogadorId, origem, destino);
			if (suspensao.isPresent()) {
				abrirJanelaSuspensao(suspensao.get(), this::avancarTurnoSeSemAcoes);
			}
		}
		return new ResultadoAcao(detalhe, extra, false);
	}

	private void validarMovimento(String jogadorId, long sequencia, PosicaoNavio origem, PosicaoNavio destino) {
		if (tabuleiro == null) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
					"A partida não possui tabuleiro");
		}
		if (destino.zonaId().isBlank() || tabuleiro.zona(destino.zonaId()) == null) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
					"Zona desconhecida no tabuleiro: " + destino.zonaId());
		}
		if (origem.emPorto()) {
			if (tabuleiro.porto(origem.portoId()) == null) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
						"Posição inicial pendente de confirmação do mapa; movimento indisponível");
			}
			if (destino.emPorto()) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
						"Saída de porto só pode ir para o mar da própria zona");
			}
			if (!destino.zonaId().equals(origem.zonaId())) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
						"Saída de porto só pode ir para o mar da própria zona " + origem.zonaId());
			}
			return;
		}
		ZonaMaritima zonaOrigem = tabuleiro.zona(origem.zonaId());
		if (zonaOrigem == null) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
					"Zona de origem desconhecida no tabuleiro: " + origem.zonaId());
		}
		if (destino.emPorto()) {
			Porto porto = tabuleiro.porto(destino.portoId());
			if (porto == null || !porto.zonaId().equals(origem.zonaId())) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
						"Porto " + destino.portoId() + " não pertence à zona atual " + origem.zonaId());
			}
			if (!destino.zonaId().equals(origem.zonaId())) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
						"Entrada em porto só é permitida na própria zona " + origem.zonaId());
			}
			if (tabuleiro.recompensa(jogadorId, porto.nacao()) > 0 && !portoPermitido(jogadorId, porto)) {
				throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.PORTO_PROIBIDO,
						"Entrada proibida no porto " + porto.nome() + " (" + porto.nacao() + "): recompensa ativa");
			}
			return;
		}
		if (zonaOrigem.id().equals(destino.zonaId())) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
					"Destino no mar deve ser uma zona adjacente; a zona atual não é um movimento");
		}
		if (!zonaOrigem.adjacenteA(destino.zonaId())) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.MOVIMENTO_INVALIDO,
					"Zona " + destino.zonaId() + " não é adjacente à zona atual " + zonaOrigem.id());
		}
	}

	private boolean portoPermitido(String jogadorId, Porto porto) {
		Capitao capitao = preparacao == null ? null : preparacao.capitao(jogadorId);
		if (capitao != null && porto.id().equals(capitao.portoOrigem())) {
			return true;
		}
		return ganchos.excecaoPortoProibido(this, jogadorId, porto);
	}

	private int descartarExcedenteDeCarga(String jogadorId) {
		JsonObject estado = estadosPrivados.get(jogadorId);
		if (estado == null) {
			return 0;
		}
		JsonArray carga = estado.getArray("carga").orElse(null);
		int capacidade = capacidadeDeCarga(jogadorId);
		if (carga == null || carga.size() <= capacidade) {
			return 0;
		}
		List<JsonValue> mantidos = new ArrayList<>(capacidade);
		for (int i = 0; i < capacidade; i++) {
			mantidos.add(carga.get(i));
		}
		int descartados = carga.size() - mantidos.size();
		JsonObject.Builder copia = JsonObject.builder();
		for (String chave : estado.keys()) {
			if (!"carga".equals(chave)) {
				copia.put(chave, estado.get(chave));
			}
		}
		copia.put("carga", JsonArray.of(mantidos.toArray(JsonValue[]::new)));
		estadosPrivados.put(jogadorId, copia.build());
		return descartados;
	}

	private int capacidadeDeCarga(String jogadorId) {
		if (preparacao == null) {
			return Integer.MAX_VALUE;
		}
		Navio navio = preparacao.navio(jogadorId);
		return navio == null ? Integer.MAX_VALUE : navio.carga();
	}

	private ResultadoAcao executarRastreio(String jogadorId, long sequencia, JsonObject comando) {
		String alvo = comando.getString("alvo").map(String::trim).filter(texto -> !texto.isEmpty()).orElse(null);
		if (alvo != null && turnoAtual.alvoRastreado(alvo)) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.ALVO_REPETIDO,
					"Alvo " + alvo + " já foi rastreado neste turno");
		}
		Capitao capitao = preparacao == null ? null : preparacao.capitao(jogadorId);
		int valorPericia = capitao == null ? 0 : capitao.valor(Pericia.RASTREAR);
		List<TestePericia.Modificador> modificadores = ganchos.modificadoresTeste(this, jogadorId,
				Pericia.RASTREAR, ACAO_RASTREAR);
		String idTeste = "T" + (proximoTesteId++);
		TestePericia teste = TestePericia.executar(idTeste, jogadorId, Pericia.RASTREAR, valorPericia, modificadores,
				TestePericia.Criterio.SUCESSO, ACAO_RASTREAR, dado);
		testesPericia.add(teste);
		turnoAtual.consumirAcao();
		turnoAtual.registrarAlvoRastreado(alvo);
		String detalhe = "Perícia RASTREAR: " + teste.quantidadeDados() + " dado(s), "
				+ teste.sucessos() + " sucesso(s), resultado " + (teste.sucesso() ? "SUCESSO" : "FALHA");
		if (alvo != null) {
			detalhe += "; alvo " + alvo;
		}
		JsonObject.Builder extraBuilder = JsonObject.builder()
				.put("teste", teste.paraJson())
				.put("sucesso", teste.sucesso())
				.put("sucessos", BigDecimal.valueOf(teste.sucessos()))
				.put("somaNumerica", BigDecimal.valueOf(teste.somaNumerica()));
		if (alvo != null) {
			extraBuilder.put("alvo", alvo);
		}
		JsonObject extra = extraBuilder.build();
		Optional<JanelaSuspensao> suspensao = ganchos.aoRastrear(this, jogadorId, teste);
		if (suspensao.isPresent()) {
			abrirJanelaSuspensao(suspensao.get(), this::avancarTurnoSeSemAcoes);
		}
		return new ResultadoAcao(detalhe, extra, false);
	}

	private ResultadoAcao executarAcaoPorto(String jogadorId, long sequencia) {
		PosicaoNavio posicao = posicoesNavios.get(jogadorId);
		if (posicao == null || !posicao.emPorto() || tabuleiro == null
				|| tabuleiro.porto(posicao.portoId()) == null) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.ACAO_PORTO_INVALIDA,
					"Ação de porto exige estar em um porto confirmado do mapa");
		}
		if (turnoAtual.acaoPortoUtilizada()) {
			throw registrarRejeicao(jogadorId, sequencia, RegraJogoException.ACAO_PORTO_LIMITE,
					"Já foi realizada uma ação de porto neste turno");
		}
		turnoAtual.registrarAcaoPorto();
		turnoAtual.consumirAcao();
		String detalhe = "Ação de porto em " + posicao.portoId();
		JsonObject extra = JsonObject.builder()
				.put("porto", posicao.portoId())
				.put("zona", posicao.zonaId())
				.build();
		return new ResultadoAcao(detalhe, extra, false);
	}

	private ResultadoAcao executarPassar(String jogadorId) {
		turnoAtual.encerrar();
		return new ResultadoAcao("Passou o turno (ações restantes encerradas)", JsonObject.empty(), true);
	}

	private void avancarTurnoSeSemAcoes() {
		if (!encerrada && turnoAtual != null && turnoAtual.acoesRestantes() == 0) {
			encerrarTurnoAtual();
		}
	}

	private void encerrarTurnoAtual() {
		if (turnoAtual != null) {
			turnoAtual.encerrar();
		}
		if (encerrada || rodadaAtual == null) {
			turnoAtual = null;
			return;
		}
		if (rodadaAtual.avancarJogador()) {
			iniciarTurno(rodadaAtual.jogadorAtual());
		} else {
			iniciarNovaRodada();
		}
	}

	private void iniciarTurno(String jogadorId) {
		turnoAtual = new Turno(jogadorId);
		versao++;
	}

	private static String textoObrigatorio(JsonObject objeto, String chave) {
		if (objeto == null) {
			return null;
		}
		return objeto.getString(chave).map(String::trim).filter(texto -> !texto.isEmpty()).orElse(null);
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
		continuacaoDecisao = null;
		versao++;
	}

	/**
	 * Abre uma janela de suspensão: a resolução para neste ponto e só retoma
	 * quando o responsável resolver a decisão. A continuação do gancho e o
	 * avanço pendente não repetem efeitos já calculados.
	 */
	private void abrirJanelaSuspensao(JanelaSuspensao janela, Runnable aposResolver) {
		Objects.requireNonNull(janela, "janela de suspensão é obrigatória");
		validarJogador(janela.jogadorId());
		if (decisaoPendente != null) {
			throw new RegraJogoException(RegraJogoException.DECISAO_INVALIDA,
					"Já existe decisão pendente " + decisaoPendente.id());
		}
		decisaoPendente = janela.decisaoPendente();
		Consumer<String> continuacao = janela.continuacao();
		continuacaoDecisao = opcao -> {
			continuacao.accept(opcao);
			if (aposResolver != null && !encerrada && decisaoPendente == null) {
				aposResolver.run();
			}
		};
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
		Consumer<String> continuacao = continuacaoDecisao;
		decisaoPendente = null;
		continuacaoDecisao = null;
		versao++;
		if (continuacao != null) {
			continuacao.accept("");
		}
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
				.put("rodada", BigDecimal.valueOf(rodadaAtual == null ? 0 : rodadaAtual.numero()))
				.put("jogadorAtivo", turnoAtual == null ? "" : turnoAtual.jogadorId())
				.put("acoesRestantes", BigDecimal.valueOf(turnoAtual == null ? 0 : turnoAtual.acoesRestantes()))
				.put("acaoPortoUtilizada", turnoAtual != null && turnoAtual.acaoPortoUtilizada())
				.put("aguardandoDecisaoDe", decisaoPendente == null ? "" : decisaoPendente.jogadorId())
				.put("aguardandoJogador", decisaoPendente == null ? "" : decisaoPendente.jogadorId())
				.put("motivoEncerramento", motivoEncerramento)
				.putStrings("ordemTurnos", rodadaAtual == null ? List.of() : rodadaAtual.ordem())
				.put("etapasRodada", rodadaAtual == null ? JsonArray.empty() : rodadaAtual.etapasJson())
				.put("eventoAtual", rodadaAtual == null ? null : rodadaAtual.eventoJson())
				.put("turno", turnoAtual == null ? JsonNull.INSTANCE : turnoAtual.paraJson())
				.put("testesPericia", testesPericiaJson())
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

	private JsonArray testesPericiaJson() {
		List<JsonValue> testes = new ArrayList<>(testesPericia.size());
		for (TestePericia teste : testesPericia) {
			testes.add(teste.paraJson());
		}
		return JsonArray.of(testes.toArray(JsonValue[]::new));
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
		for (String jogador : jogadores) {
			posicoesNavios.computeIfAbsent(jogador, this::posicaoInicialDe);
		}
		if (rodadaAtual == null) {
			iniciarNovaRodada();
		}
	}

	private List<String> ordemDeTurnos() {
		String primeiro = preparacao == null ? null : preparacao.primeiroJogador();
		int inicio = primeiro == null ? 0 : Math.max(0, jogadores.indexOf(primeiro));
		List<String> ordem = new ArrayList<>(jogadores.size());
		for (int i = 0; i < jogadores.size(); i++) {
			ordem.add(jogadores.get((inicio + i) % jogadores.size()));
		}
		return ordem;
	}

	private void iniciarNovaRodada() {
		int numero = rodadaAtual == null ? 1 : rodadaAtual.numero() + 1;
		Rodada nova = new Rodada(numero, ordemDeTurnos());
		rodadaAtual = nova;
		turnoAtual = null;
		versao++;
		boolean reposicao = ganchos.verificarTrilhaMercadores(this, numero);
		nova.registrarEtapa(Rodada.Etapa.VERIFICAR_TRILHA_MERCADORES,
				reposicao ? "reposicao_solicitada" : "");
		Optional<Carta> evento = preparacao.comprarCarta(TipoCarta.EVENTO);
		if (evento.isEmpty()) {
			nova.registrarEtapa(Rodada.Etapa.COMPRAR_EVENTO, "sem_carta");
			motivoEncerramento = MOTIVO_SEM_EVENTO;
			encerrada = true;
			versao++;
			return;
		}
		Carta cartaEvento = evento.get();
		nova.definirEvento(cartaEvento);
		nova.registrarEtapa(Rodada.Etapa.COMPRAR_EVENTO, cartaEvento.id());
		ganchos.ativarNpcs(this, numero, cartaEvento);
		nova.registrarEtapa(Rodada.Etapa.ATIVAR_NPCS, "");
		Optional<JanelaSuspensao> suspensao = ganchos.resolverEvento(this, numero, cartaEvento);
		if (suspensao.isPresent()) {
			abrirJanelaSuspensao(suspensao.get(), () -> concluirRodadaEIniciarTurnos(nova, cartaEvento));
			return;
		}
		concluirRodadaEIniciarTurnos(nova, cartaEvento);
	}

	private void concluirRodadaEIniciarTurnos(Rodada rodada, Carta evento) {
		if (encerrada || rodada != rodadaAtual || turnoAtual != null) {
			return;
		}
		rodada.registrarEtapa(Rodada.Etapa.RESOLVER_EVENTO, evento.id());
		rodada.registrarEtapa(Rodada.Etapa.TURNOS, "");
		rodada.iniciarTurnos();
		iniciarTurno(rodada.jogadorAtual());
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
		return rodadaAtual == null ? 0 : rodadaAtual.numero();
	}

	public synchronized String jogadorAtivo() {
		sincronizarAndamentoComPreparacao();
		return turnoAtual == null ? "" : turnoAtual.jogadorId();
	}

	public synchronized int acoesRestantes() {
		sincronizarAndamentoComPreparacao();
		return turnoAtual == null ? 0 : turnoAtual.acoesRestantes();
	}

	public synchronized Rodada rodadaAtual() {
		sincronizarAndamentoComPreparacao();
		return rodadaAtual;
	}

	public synchronized Turno turnoAtual() {
		sincronizarAndamentoComPreparacao();
		return turnoAtual;
	}

	public synchronized List<TestePericia> testesPericia() {
		return List.copyOf(testesPericia);
	}

	public synchronized String motivoEncerramento() {
		return motivoEncerramento;
	}

	public synchronized boolean encerrada() {
		return encerrada;
	}

	public synchronized void definirRecompensa(String jogadorId, Nacao nacao, int nivel) {
		validarJogador(jogadorId);
		if (tabuleiro == null) {
			throw new RegraJogoException(RegraJogoException.COMANDO_INVALIDO, "A partida não possui tabuleiro");
		}
		tabuleiro.definirRecompensa(jogadorId, nacao, nivel);
		versao++;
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
