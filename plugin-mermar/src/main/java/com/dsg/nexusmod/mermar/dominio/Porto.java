package com.dsg.nexusmod.mermar.dominio;

import java.util.Objects;

/** Esqueleto de porto para o catálogo do tabuleiro da fase 05. */
public record Porto(String id, String nome, String zonaId, Nacao nacao, boolean placeholder) {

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
}
