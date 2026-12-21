package com.dsg.nexusmod.mermar.dominio;

import java.util.Objects;

/** Ficha do jogo base, com descrição ainda não conferida quando placeholder. */
public record Ficha(String id, TipoFicha tipo, String descricao, boolean placeholder, Nacao nacionalidade) {

	public static final String DESCRICAO_PENDENTE = "[placeholder] Ficha pendente de confirmação";

	public Ficha {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("id da ficha é obrigatório");
		}
		Objects.requireNonNull(tipo, "tipo da ficha é obrigatório");
		if (descricao == null || descricao.isBlank()) {
			throw new IllegalArgumentException("descrição da ficha é obrigatória");
		}
		nacionalidade = nacionalidade == null ? Nacao.DESCONHECIDA : nacionalidade;
	}

	public Ficha(String id, TipoFicha tipo, String descricao, boolean placeholder) {
		this(id, tipo, descricao, placeholder, Nacao.DESCONHECIDA);
	}

	public static Ficha placeholder(String id, TipoFicha tipo) {
		return new Ficha(id, tipo, DESCRICAO_PENDENTE, true, Nacao.DESCONHECIDA);
	}

	public boolean nacionalidadeConhecida() {
		return nacionalidade != Nacao.DESCONHECIDA;
	}
}
