package com.dsg.nexusmod.mermar.dominio;

import java.util.Objects;

/**
 * Identificação do efeito individual de uma carta. Só é considerado
 * confirmado quando o catálogo o marca explicitamente; qualquer efeito ausente
 * ou não confirmado permanece como placeholder bloqueado.
 */
public record EfeitoCarta(String codigo, boolean confirmado) {

	public static final String MISSAO_PADRAO = "MISSAO_PADRAO";
	public static final String RUMOR_PADRAO = "RUMOR_PADRAO";
	public static final String NAVEGAR_PERFEITAMENTE = "NAVEGAR_PERFEITAMENTE";

	public EfeitoCarta {
		codigo = codigo == null ? "" : codigo.trim();
		if (confirmado && codigo.isEmpty()) {
			throw new IllegalArgumentException("Efeito confirmado exige código");
		}
	}

	public static EfeitoCarta pendente() {
		return new EfeitoCarta("", false);
	}

	public static EfeitoCarta naoConfirmado(String codigo) {
		return new EfeitoCarta(codigo, false);
	}

	public static EfeitoCarta confirmado(String codigo) {
		return new EfeitoCarta(Objects.requireNonNull(codigo, "código é obrigatório"), true);
	}

	public boolean estaPendente() {
		return codigo.isEmpty() && !confirmado;
	}
}
