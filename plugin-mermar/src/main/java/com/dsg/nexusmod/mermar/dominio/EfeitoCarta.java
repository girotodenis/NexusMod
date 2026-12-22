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
	public static final String GUERRA_E_PAZ = "GUERRA_E_PAZ";
	public static final String CLEMENCIA = "CLEMENCIA";
	public static final String ATAQUE_SAN_JUAN = "ATAQUE_SAN_JUAN";
	public static final String MUITO_QUIETO = "MUITO_QUIETO";
	public static final String FORTE_NO_CRIME = "FORTE_NO_CRIME";
	public static final String PRAGA = "PRAGA";
	public static final String TEMPESTADE = "TEMPESTADE";
	public static final String NPC_ENTRADA = "NPC_ENTRADA";
	public static final String DATA_PROIBIDA = "DATA_PROIBIDA";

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
