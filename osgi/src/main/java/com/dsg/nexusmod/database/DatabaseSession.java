package com.dsg.nexusmod.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import com.dsg.nexusmod.osgi.DataAccessException;
import com.dsg.nexusmod.osgi.Session;
import com.dsg.nexusmod.osgi.UnitOfWork;

public class DatabaseSession implements Session, UnitOfWork {

    private final Connection connection;

    public DatabaseSession(Connection connection) {
        this.connection = java.util.Objects.requireNonNull(connection, "connection");
    }

    /**
     * @deprecated use {@link #DatabaseSession(Connection)}.
     */
    @Deprecated
    public DatabaseSession() {
        this(DatabaseManager.getConnection());
    }


    @Override
    public void begin() {
        try {
            beginTransaction();
        } catch (SQLException e) {
            throw new DataAccessException("Erro ao iniciar transação", e);
        }
    }

    @Override
    public void commit() {
        try {
            commitTransaction();
        } catch (SQLException e) {
            throw new DataAccessException("Erro ao confirmar transação", e);
        }
    }

    @Override
    public void rollback() {
        try {
            rollbackTransaction();
        } catch (SQLException e) {
            throw new DataAccessException("Erro ao cancelar transação", e);
        }
    }

    /**
     * Inicia uma transação no banco de dados.
     * @throws SQLException Se ocorrer um erro ao iniciar a transação.
     */
    @Override
	public void beginTransaction() throws SQLException {
        connection.setAutoCommit(false);
    }

    /**
     * Confirma a transação atual.
     * @throws SQLException Se ocorrer um erro ao confirmar a transação.
     */
    @Override
	public void commitTransaction() throws SQLException {
        connection.commit();
        connection.setAutoCommit(true);
    }

    /**
     * Cancela a transação atual.
     * @throws SQLException Se ocorrer um erro ao cancelar a transação.
     */
    @Override
	public void rollbackTransaction() throws SQLException {
        connection.rollback();
        connection.setAutoCommit(true);
    }

    /**
     * Executa um comando SQL que não retorna resultados (INSERT, UPDATE, DELETE).
     * @param sql Comando SQL.
     * @param params Parâmetros para o comando SQL.
     * @return O número de linhas afetadas.
     * @throws SQLException Se ocorrer um erro na execução do comando.
     */
    @Override
	public int executeUpdate(String sql, Object... params) throws SQLException {
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            setParameters(stmt, params);
            return stmt.executeUpdate();
        }
    }

    /**
     * Executa um comando SQL que retorna resultados (SELECT), fechando o
     * {@link ResultSet} ao final do processamento.
     * @param sql Comando SQL.
     * @param handler Processador do ResultSet.
     * @param params Parâmetros para o comando SQL.
     * @return O resultado produzido pelo handler.
     * @throws SQLException Se ocorrer um erro na execução do comando.
     */
    @Override
	public <T> T query(String sql, Session.ResultSetHandler<T> handler, Object... params) throws SQLException {
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            setParameters(stmt, params);
            try (ResultSet rs = stmt.executeQuery()) {
                return handler.handle(rs);
            }
        }
    }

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
    @Override
	public ResultSet executeQuery(String sql, Object... params) throws SQLException {
        PreparedStatement stmt = connection.prepareStatement(sql);
        setParameters(stmt, params);
        return stmt.executeQuery();
    }

    /**
     * Define os parâmetros do PreparedStatement.
     * @param stmt PreparedStatement.
     * @param params Parâmetros a serem definidos.
     * @throws SQLException Se ocorrer um erro ao definir os parâmetros.
     */
    private void setParameters(PreparedStatement stmt, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            stmt.setObject(i + 1, params[i]);
        }
    }
}