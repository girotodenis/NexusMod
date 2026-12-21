package com.dsg.nexusmod.mermar.dominio;

import java.util.Objects;

/**
 * Violação de regra de sala ou de partida. O código identifica o motivo para
 * que a camada de rede o converta em resposta de erro sem depender de texto.
 */
public final class RegraJogoException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public static final String SALA_CHEIA = "SALA_CHEIA";
	public static final String PARTIDA_JA_INICIADA = "PARTIDA_JA_INICIADA";
	public static final String NAO_ANFITRIAO = "NAO_ANFITRIAO";
	public static final String INICIO_INVALIDO = "INICIO_INVALIDO";
	public static final String JOGADOR_DESCONHECIDO = "JOGADOR_DESCONHECIDO";
	public static final String IDENTIDADE_INVALIDA = "IDENTIDADE_INVALIDA";
	public static final String NOME_INVALIDO = "NOME_INVALIDO";
	public static final String JOGADOR_DUPLICADO = "JOGADOR_DUPLICADO";
	public static final String FORA_DE_ORDEM = "FORA_DE_ORDEM";
	public static final String COMANDO_INVALIDO = "COMANDO_INVALIDO";
	public static final String AGUARDANDO_DECISAO = "AGUARDANDO_DECISAO";
	public static final String DECISAO_INVALIDA = "DECISAO_INVALIDA";
	public static final String PARTIDA_ENCERRADA = "PARTIDA_ENCERRADA";
	public static final String CONTEUDO_INSUFICIENTE = "CONTEUDO_INSUFICIENTE";
	public static final String FORA_DO_TURNO = "FORA_DO_TURNO";
	public static final String SEM_ACOES = "SEM_ACOES";
	public static final String MOVIMENTO_INVALIDO = "MOVIMENTO_INVALIDO";
	public static final String PORTO_PROIBIDO = "PORTO_PROIBIDO";
	public static final String ACAO_PORTO_INVALIDA = "ACAO_PORTO_INVALIDA";
	public static final String ACAO_PORTO_LIMITE = "ACAO_PORTO_LIMITE";
	public static final String ALVO_REPETIDO = "ALVO_REPETIDO";

	private final String codigo;

	public RegraJogoException(String codigo, String mensagem) {
		super(mensagem);
		this.codigo = Objects.requireNonNull(codigo, "código é obrigatório");
	}

	public String codigo() {
		return codigo;
	}
}
