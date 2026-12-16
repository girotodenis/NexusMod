package com.dsg.nexusmod.osgi;

import java.sql.ResultSet;
import java.sql.SQLException;

public interface SqlSession {

	/**
	 * Inicia uma transação no banco de dados.
	 * @throws SQLException Se ocorrer um erro ao iniciar a transação.
	 */
	void beginTransaction() throws SQLException;

	/**
	 * Confirma a transação atual.
	 * @throws SQLException Se ocorrer um erro ao confirmar a transação.
	 */
	void commitTransaction() throws SQLException;

	/**
	 * Cancela a transação atual.
	 * @throws SQLException Se ocorrer um erro ao cancelar a transação.
	 */
	void rollbackTransaction() throws SQLException;

	/**
	 * Executa um comando SQL que não retorna resultados (INSERT, UPDATE, DELETE).
	 * @param sql Comando SQL.
	 * @param params Parâmetros para o comando SQL.
	 * @return O número de linhas afetadas.
	 * @throws SQLException Se ocorrer um erro na execução do comando.
	 */
	int executeUpdate(String sql, Object... params) throws SQLException;

	/**
	 * Manipulador de resultados de uma consulta. Permite fechar o
	 * {@link ResultSet} automaticamente após o processamento.
	 *
	 * @param <T> tipo de retorno do processamento
	 */
	@FunctionalInterface
	interface ResultSetHandler<T> {
		T handle(ResultSet rs) throws SQLException;
	}

	/**
	 * Executa um comando SQL que retorna resultados (SELECT) e fecha o
	 * {@link ResultSet} automaticamente ao final do processamento.
	 * @param sql Comando SQL.
	 * @param handler Processador do ResultSet.
	 * @param params Parâmetros para o comando SQL.
	 * @return O resultado produzido pelo handler.
	 * @throws SQLException Se ocorrer um erro na execução do comando.
	 */
	<T> T query(String sql, ResultSetHandler<T> handler, Object... params) throws SQLException;

	/**
	 * Executa um comando SQL que retorna resultados (SELECT).
	 * @deprecated Use {@link #query(String, ResultSetHandler, Object...)} para
	 *             garantir que o {@link ResultSet} seja fechado.
	 * @param sql Comando SQL.
	 * @param params Parâmetros para o comando SQL.
	 * @return Um ResultSet com os resultados da consulta.
	 * @throws SQLException Se ocorrer um erro na execução do comando.
	 */
	@Deprecated
	ResultSet executeQuery(String sql, Object... params) throws SQLException;

}