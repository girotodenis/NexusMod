package com.dsg.nexusmod.mermar.dominio;

import java.util.Objects;

/**
 * Porto do tabuleiro com nacionalidade, ficha de demanda e carta de
 * modificação associadas. Os dados de origem permanecem em placeholder até o
 * catálogo oficial do mapa ser disponibilizado (seção 19 das regras).
 */
public record Porto(String id, String nome, String zonaId, Nacao nacao, Ficha demanda, Carta modificacao,
		boolean placeholder) {

	public Porto {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("id do porto é obrigatório");
		}
		if (nome == null || nome.isBlank()) {
			throw new IllegalArgumentException("nome do porto é obrigatório");
		}
		if (zonaId == null || zonaId.isBlank()) {
			throw new IllegalArgumentException("zona do porto é obrigatória");
		}
		Objects.requireNonNull(nacao, "nação do porto é obrigatória");
	}

	public Porto(String id, String nome, String zonaId, Nacao nacao, boolean placeholder) {
		this(id, nome, zonaId, nacao, null, null, placeholder);
	}

	public boolean possuiDemanda() {
		return demanda != null;
	}

	public boolean possuiModificacao() {
		return modificacao != null;
	}
}
