package com.dsg.nexusmod.osgi;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Sessão de acesso a dados JDBC de baixo nível.
 * <p>
 * Abstrai operações de transação e execução de SQL sobre uma conexão, usada
 * pelos repositórios e serviços de infraestrutura (por exemplo
 * {@code SqliteSettingsService} e {@code SqlitePluginSettingsRepository}). A
 * implementação padrão é {@link com.dsg.nexusmod.database.DatabaseSession},
 * que gerencia {@link java.sql.PreparedStatement} e {@link ResultSet}.
 * <p>
 * Os métodos declaram {@link SQLException} para permitir que os chamadores da
 * infraestrutura tratem ou convertam a falha em
 * {@link DataAccessException}. Plugins não dependem diretamente de
 * {@code java.sql.*}; eles usam {@link UnitOfWork} e os repositórios da API.
 *
 * @see UnitOfWork
 * @see com.dsg.nexusmod.database.DatabaseSession
 */
public interface SqlSession {

	/**
	 * Inicia uma transação no banco de dados, normalmente desativando o
	 * commit automático da conexão.
	 *
	 * @throws SQLException Se ocorrer um erro ao iniciar a transação.
	 */
	void beginTransaction() throws SQLException;

	/**
	 * Confirma a transação atual e retorna a conexão ao modo de commit
	 * automático.
	 *
	 * @throws SQLException Se ocorrer um erro ao confirmar a transação.
	 */
	void commitTransaction() throws SQLException;

	/**
	 * Cancela a transação atual e retorna a conexão ao modo de commit
	 * automático.
	 *
	 * @throws SQLException Se ocorrer um erro ao cancelar a transação.
	 */
	void rollbackTransaction() throws SQLException;

	/**
	 * Executa um comando SQL que não retorna resultados (INSERT, UPDATE, DELETE).
	 *
	 * @param sql    Comando SQL.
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
		/**
		 * Processa o {@link ResultSet} posicionado antes da primeira linha,
		 * podendo percorrê-lo livremente enquanto o recurso estiver aberto.
		 *
		 * @param rs conjunto de resultados da consulta, fechado pelo chamador
		 *           após este método retornar
		 * @return resultado produzido pelo processamento
		 * @throws SQLException se ocorrer erro ao percorrer ou ler o
		 *                      {@link ResultSet}
		 */
		T handle(ResultSet rs) throws SQLException;
	}

	/**
	 * Executa um comando SQL que retorna resultados (SELECT) e fecha o
	 * {@link ResultSet} automaticamente ao final do processamento.
	 *
	 * @param <T>     tipo do resultado produzido pelo handler
	 * @param sql     Comando SQL.
	 * @param handler Processador do ResultSet.
	 * @param params  Parâmetros para o comando SQL.
	 * @return O resultado produzido pelo handler.
	 * @throws SQLException Se ocorrer um erro na execução do comando.
	 */
	<T> T query(String sql, ResultSetHandler<T> handler, Object... params) throws SQLException;

	/**
	 * Executa um comando SQL que retorna resultados (SELECT).
	 *
	 * @deprecated Use {@link #query(String, ResultSetHandler, Object...)} para
	 *             garantir que o {@link ResultSet} seja fechado.
	 * @param sql    Comando SQL.
	 * @param params Parâmetros para o comando SQL.
	 * @return Um ResultSet com os resultados da consulta.
	 * @throws SQLException Se ocorrer um erro na execução do comando.
	 */
	@Deprecated
	ResultSet executeQuery(String sql, Object... params) throws SQLException;

}