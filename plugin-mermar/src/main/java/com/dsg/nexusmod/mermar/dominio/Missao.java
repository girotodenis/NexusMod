package com.dsg.nexusmod.mermar.dominio;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.dsg.nexusmod.json.JsonObject;

/**
 * Missão exposta no tabuleiro: carta, porto/requisitos confirmados e estado de
 * reivindicação. O conteúdo sem classificação no catálogo permanece placeholder
 * e bloqueia a resolução em jogo.
 */
public final class Missao {

	public enum Status {
		DISPONIVEL, REIVINDICADA, CONCLUIDA, DESCARTADA
	}

	private final Carta carta;
	private final DetalhesCarta detalhes;
	private final Map<String, Integer> falhaNoTurno = new LinkedHashMap<>();
	private Status status = Status.DISPONIVEL;
	private String jogadorId = "";

	public Missao(Carta carta) {
		this.carta = Objects.requireNonNull(carta, "carta da missão é obrigatória");
		this.detalhes = carta.detalhes();
	}

	public Carta carta() {
		return carta;
	}

	public String id() {
		return carta.id();
	}

	public DetalhesCarta detalhes() {
		return detalhes;
	}

	public Status status() {
		return status;
	}

	public String jogadorId() {
		return jogadorId;
	}

	public boolean disponivel() {
		return status == Status.DISPONIVEL;
	}

	public boolean reivindicadaPor(String jogador) {
		return status == Status.REIVINDICADA && jogadorId.equals(jogador);
	}

	public boolean placeholder() {
		return carta.placeholder() || detalhes.placeholder();
	}

	public String portoReivindicacao() {
		return detalhes.local();
	}

	public Pericia requisito() {
		return detalhes.pericia();
	}

	public boolean podeTentar(String jogador, int turnoAtual) {
		Integer falha = falhaNoTurno.get(jogador);
		return falha == null || falha != turnoAtual;
	}

	public void registrarFalha(String jogador, int turnoAtual) {
		if (jogador == null || jogador.isBlank()) {
			throw new IllegalArgumentException("jogador da tentativa é obrigatório");
		}
		falhaNoTurno.put(jogador, turnoAtual);
	}

	public void reivindicar(String jogador) {
		if (!disponivel()) {
			throw new IllegalStateException("Missão não está disponível: " + id());
		}
		status = Status.REIVINDICADA;
		jogadorId = jogador == null ? "" : jogador;
	}

	public void liberar() {
		status = Status.DISPONIVEL;
		jogadorId = "";
	}

	public void concluir() {
		status = Status.CONCLUIDA;
		jogadorId = "";
	}

	public void descartar() {
		status = Status.DESCARTADA;
		jogadorId = "";
	}

	public Optional<String> localConclusao() {
		if (!detalhes.localConclusao().isEmpty()) {
			return Optional.of(detalhes.localConclusao());
		}
		return detalhes.local().isEmpty() ? Optional.empty() : Optional.of(detalhes.local());
	}

	public JsonObject paraJson() {
		JsonObject.Builder builder = JsonObject.builder()
				.put("id", id())
				.put("tipo", carta.tipo().name())
				.put("texto", carta.texto())
				.put("status", status.name())
				.put("jogador", jogadorId)
				.put("placeholder", placeholder())
				.put("efeitoResolvido", carta.efeitoResolvido() && detalhes.possuiEfeitoConfirmado())
				.put("efeitoConfirmado", detalhes.possuiEfeitoConfirmado())
				.put("recompensaOuro", BigDecimal.valueOf(detalhes.recompensaOuro()));
		if (!detalhes.nome().isEmpty()) {
			builder.put("nome", detalhes.nome());
		}
		if (!detalhes.local().isEmpty()) {
			builder.put("porto", detalhes.local());
		}
		if (detalhes.pericia() != null) {
			builder.put("requisitoPericia", detalhes.pericia().name());
		}
		if (detalhes.conclusaoMissao() != null) {
			builder.put("conclusao", detalhes.conclusaoMissao().name());
		}
		Optional<String> conclusaoLocal = localConclusao();
		conclusaoLocal.ifPresent(local -> builder.put("localConclusao", local));
		return builder.build();
	}
}
