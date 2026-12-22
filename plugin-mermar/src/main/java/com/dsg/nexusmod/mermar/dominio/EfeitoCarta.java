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

	public static final String RUMOR_TESTE = "RUMOR_TESTE";
	public static final String O_COVARDE = "O_COVARDE";
	public static final String ILHA_DO_TESOURO = "ILHA_DO_TESOURO";
	public static final String MUITAS_BRUXAS = "MUITAS_BRUXAS";
	public static final String O_NAVIO_DE_ESCRAVOS = "O_NAVIO_DE_ESCRAVOS";
	public static final String POSTO_COMERCIAL_HOLANDES = "POSTO_COMERCIAL_HOLANDES";
	public static final String LAS_TRES_TORRES = "LAS_TRES_TORRES";
	public static final String CAVERNAS_COSTEIRAS = "CAVERNAS_COSTEIRAS";
	public static final String PERDIDO_NO_MAR = "PERDIDO_NO_MAR";
	public static final String NOBRES_ESPANHOIS = "NOBRES_ESPANHOIS";
	public static final String CORES_FALSAS = "CORES_FALSAS";
	public static final String CASAMENTO = "CASAMENTO";
	public static final String NAVIOS_BARATOS_E_REPAROS = "NAVIOS_BARATOS_E_REPAROS";
	public static final String ALAN_MACCALL = "ALAN_MACCALL";
	public static final String ABANDONADO = "ABANDONADO";
	public static final String VISITA_AO_MARQUES = "VISITA_AO_MARQUES";
	public static final String GRANDE_SUPRIMENTO = "GRANDE_SUPRIMENTO";
	public static final String MILHARES_DE_PRODUTOS = "MILHARES_DE_PRODUTOS";
	public static final String UM_EMPREGADOR_DESESPERADO = "UM_EMPREGADOR_DESESPERADO";
	public static final String TESOURO_INDIANO = "TESOURO_INDIANO";
	public static final String A_DAMA_DE_BRANCO = "A_DAMA_DE_BRANCO";
	public static final String O_ESTOQUE_PIRATA = "O_ESTOQUE_PIRATA";
	public static final String FILHA_TAGARELA = "FILHA_TAGARELA";
	public static final String DONALDO_DOZE_BOLSOS = "DONALDO_DOZE_BOLSOS";
	public static final String NAVIO_FANTASMA = "NAVIO_FANTASMA";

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
