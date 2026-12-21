package com.dsg.nexusmod.mermar.dominio;

import java.util.Objects;

/**
 * Carta do jogo base. O efeito permanece não resolvido até a conferência do
 * conteúdo individual; registros placeholder não podem declarar efeito resolvido.
 */
public record Carta(String id, TipoCarta tipo, String texto, boolean efeitoResolvido, boolean placeholder) {

	public static final String TEXTO_PENDENTE = "[placeholder] Texto/efeito da carta não resolvido";

	public Carta {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("id da carta é obrigatório");
		}
		Objects.requireNonNull(tipo, "tipo da carta é obrigatório");
		if (texto == null || texto.isBlank()) {
			throw new IllegalArgumentException("texto da carta é obrigatório");
		}
		if (placeholder && efeitoResolvido) {
			throw new IllegalArgumentException("Carta placeholder não pode ter efeito resolvido");
		}
	}

	public static Carta placeholder(String id, TipoCarta tipo) {
		return new Carta(id, tipo, TEXTO_PENDENTE, false, true);
	}
}
