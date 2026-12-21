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
	public static final String ATIVIDADE_REPETIDA = "ATIVIDADE_REPETIDA";
	public static final String ATIVIDADE_EM_ANDAMENTO = "ATIVIDADE_EM_ANDAMENTO";
	public static final String VENDA_NAO_PRIMEIRA = "VENDA_NAO_PRIMEIRA";
	public static final String VENDAS_BLOQUEADAS = "VENDAS_BLOQUEADAS";
	public static final String VENDA_INVALIDA = "VENDA_INVALIDA";
	public static final String COMPRA_INVALIDA = "COMPRA_INVALIDA";
	public static final String OURO_INSUFICIENTE = "OURO_INSUFICIENTE";
	public static final String NAVIO_NAO_COMPRAVEL = "NAVIO_NAO_COMPRAVEL";
	public static final String VENDA_AVULSA_PROIBIDA = "VENDA_AVULSA_PROIBIDA";
	public static final String REPARO_INVALIDO = "REPARO_INVALIDO";
	public static final String MODIFICACAO_INDISPONIVEL = "MODIFICACAO_INDISPONIVEL";
	public static final String MODIFICACAO_PENDENTE = "MODIFICACAO_PENDENTE";
	public static final String MODIFICACAO_DUPLICADA = "MODIFICACAO_DUPLICADA";
	public static final String LIMITE_MODIFICACOES = "LIMITE_MODIFICACOES";
	public static final String ARMA_INVALIDA = "ARMA_INVALIDA";
	public static final String ARMA_DUPLICADA = "ARMA_DUPLICADA";
	public static final String ARMA_NAO_POSSIDA = "ARMA_NAO_POSSIDA";
	public static final String LIMITE_TRIPULACAO = "LIMITE_TRIPULACAO";

	private final String codigo;

	public RegraJogoException(String codigo, String mensagem) {
		super(mensagem);
		this.codigo = Objects.requireNonNull(codigo, "código é obrigatório");
	}

	public String codigo() {
		return codigo;
	}
}
