package com.dsg.nexusmod.mermar.dominio;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Janela de suspensão de uma resolução: efeitos que exigem escolha param a
 * resolução neste ponto e só continuam quando o participante responsável
 * responde. A continuação recebe a opção escolhida e deve apenas concluir o
 * efeito já calculado (sem repetir rolagens). Infraestrutura para as fases
 * 09–11.
 */
public final class JanelaSuspensao {

	private final String id;
	private final String jogadorId;
	private final String descricao;
	private final List<String> opcoes;
	private final Consumer<String> continuacao;
	private final Consumer<String> validador;

	public JanelaSuspensao(String id, String jogadorId, String descricao, List<String> opcoes,
			Consumer<String> continuacao) {
		this(id, jogadorId, descricao, opcoes, continuacao, null);
	}

	public JanelaSuspensao(String id, String jogadorId, String descricao, List<String> opcoes,
			Consumer<String> continuacao, Consumer<String> validador) {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("id da janela de suspensão é obrigatório");
		}
		if (jogadorId == null || jogadorId.isBlank()) {
			throw new IllegalArgumentException("jogador da janela de suspensão é obrigatório");
		}
		if (descricao == null || descricao.isBlank()) {
			throw new IllegalArgumentException("descrição da janela de suspensão é obrigatória");
		}
		this.id = id.trim();
		this.jogadorId = jogadorId.trim();
		this.descricao = descricao.trim();
		this.opcoes = opcoes == null ? List.of() : List.copyOf(opcoes);
		this.continuacao = Objects.requireNonNullElse(continuacao, opcao -> {
		});
		this.validador = validador;
	}

	public static JanelaSuspensao de(String id, String jogadorId, String descricao, List<String> opcoes) {
		return new JanelaSuspensao(id, jogadorId, descricao, opcoes, null);
	}

	public String id() {
		return id;
	}

	public String jogadorId() {
		return jogadorId;
	}

	public String descricao() {
		return descricao;
	}

	public List<String> opcoes() {
		return opcoes;
	}

	Consumer<String> continuacao() {
		return continuacao;
	}

	Consumer<String> validador() {
		return validador;
	}

	Partida.DecisaoPendente decisaoPendente() {
		return new Partida.DecisaoPendente(id, jogadorId, descricao, opcoes);
	}
}
