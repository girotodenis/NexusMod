package com.dsg.nexusmod.osgi;

import java.util.List;

/**
 * Unidade de trabalho transacional sem exposição de {@code java.sql.*}.
 *
 * <p>Permite que plugins executem operações transacionais (iniciar, confirmar,
 * reverter) e comandos SQL parametrizados sem acessar diretamente classes
 * JDBC. O acesso às linhas de resultado é feito por um leitor puro
 * ({@link RowReader}) mapeado via {@link RowMapper}.</p>
 *
 * <p>A implementação concreta (por exemplo, {@code SqlSession} na
 * infraestrutura) envolve a sessão JDBC do host e traduz erros para
 * {@link DataAccessException}. Instâncias de {@code UnitOfWork} são fornecidas
 * por {@link PluginServices#unitOfWork()}. O uso simultâneo de uma mesma
 * unidade de trabalho por várias threads não é recomendado; cada fluxo de
 * trabalho deve abrir/confirmar sua própria transação.</p>
 *
 * @see PluginServices#unitOfWork()
 * @see DataAccessException
 */
public interface UnitOfWork {

	/**
	 * Abre uma transação.
	 *
	 * @throws DataAccessException em falha de acesso a dados
	 */
	void begin();

	/**
	 * Confirma a transação atual, persistindo as alterações.
	 *
	 * @throws DataAccessException em falha de acesso a dados
	 */
	void commit();

	/**
	 * Reverte a transação atual, descartando as alterações não confirmadas.
	 *
	 * @throws DataAccessException em falha de acesso a dados
	 */
	void rollback();

	/**
	 * Executa um comando INSERT, UPDATE ou DELETE.
	 *
	 * <p>A implementação padrão lança
	 * {@link UnsupportedOperationException}; implementações reais executam o
	 * SQL com parâmetros posicionais ({@code ?}) e retornam o número de linhas
	 * afetadas.</p>
	 *
	 * @param sql    instrução SQL parametrizada
	 * @param params valores dos parâmetros posicionais, em ordem
	 * @return número de linhas afetadas
	 * @throws UnsupportedOperationException se não suportado pela implementação
	 * @throws DataAccessException se a execução falhar
	 */
	default int update(String sql, Object... params) {
		throw new UnsupportedOperationException("update não suportado");
	}

	/**
	 * Executa SELECT mapeando cada linha por um leitor puro.
	 *
	 * <p>A implementação padrão lança
	 * {@link UnsupportedOperationException}; implementações reais executam o
	 * SQL e aplicam {@code mapper} a cada linha, devolvendo a lista de
	 * resultados. O leitor de linhas só é válido durante a execução do
	 * callback.</p>
	 *
	 * @param <T>    tipo de cada linha mapeada
	 * @param sql    instrução SELECT parametrizada
	 * @param mapper função que converte uma linha em objeto de domínio
	 * @param params valores dos parâmetros posicionais, em ordem
	 * @return lista de objetos mapeados; normalmente vazia se não houver linhas
	 * @throws UnsupportedOperationException se não suportado pela implementação
	 * @throws DataAccessException se a consulta falhar
	 */
	default <T> List<T> queryRows(String sql, RowMapper<T> mapper, Object... params) {
		throw new UnsupportedOperationException("query não suportado");
	}

	/**
	 * Função de mapeamento de uma linha de resultado para um objeto de domínio.
	 *
	 * @param <T> tipo do objeto produzido
	 */
	@FunctionalInterface
	interface RowMapper<T> {
		/**
		 * Converte a linha atual em um objeto.
		 *
		 * @param row leitor dos valores da linha atual
		 * @return objeto mapeado
		 */
		T map(RowReader row);
	}

	/**
	 * Leitor puro de colunas de uma linha de resultado, indexado pelo nome da
	 * coluna.
	 */
	interface RowReader {
		/**
		 * Lê uma coluna como {@code String}.
		 *
		 * @param column nome da coluna
		 * @return valor textual ou {@code null} se a coluna for nula
		 */
		String string(String column);

		/**
		 * Lê uma coluna como {@code Long}.
		 *
		 * @param column nome da coluna
		 * @return valor numérico ou {@code null} se a coluna for nula
		 */
		Long longValue(String column);

		/**
		 * Indica se a coluna informada contém {@code NULL}.
		 *
		 * @param column nome da coluna
		 * @return {@code true} se o valor for nulo
		 */
		boolean isNull(String column);
	}
}
