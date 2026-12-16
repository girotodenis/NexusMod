package com.dsg.nexusmod.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import com.dsg.nexusmod.osgi.DataAccessException;
import com.dsg.nexusmod.osgi.SqlSession;
import com.dsg.nexusmod.osgi.UnitOfWork;
import com.dsg.nexusmod.osgi.UnitOfWork.RowMapper;
import com.dsg.nexusmod.osgi.UnitOfWork.RowReader;

public class DatabaseSession implements SqlSession, UnitOfWork {

    private final Connection connection;

    public DatabaseSession(Connection connection) {
        this.connection = java.util.Objects.requireNonNull(connection, "connection");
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
	public <T> T query(String sql, SqlSession.ResultSetHandler<T> handler, Object... params) throws SQLException {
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


    @Override
    public int update(String sql, Object... params) {
        try {
            return executeUpdate(sql, params);
        } catch (SQLException e) {
            throw new DataAccessException("Erro ao executar update", e);
        }
    }

    @Override
    public <T> List<T> queryRows(String sql, RowMapper<T> mapper, Object... params) {
        try {
            return query(sql, rs -> {
                List<T> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(mapper.map(new JdbcRowReader(rs)));
                }
                return result;
            }, params);
        } catch (SQLException e) {
            throw new DataAccessException("Erro ao executar query", e);
        }
    }

    private static final class JdbcRowReader implements RowReader {
        private final ResultSet rs;

        private JdbcRowReader(ResultSet rs) {
            this.rs = rs;
        }

        @Override
        public String string(String column) {
            try {
                return rs.getString(column);
            } catch (SQLException e) {
                throw new DataAccessException("Erro ao ler coluna " + column, e);
            }
        }

        @Override
        public Long longValue(String column) {
            try {
                long value = rs.getLong(column);
                return rs.wasNull() ? null : value;
            } catch (SQLException e) {
                throw new DataAccessException("Erro ao ler coluna " + column, e);
            }
        }

        @Override
        public boolean isNull(String column) {
            try {
                rs.getObject(column);
                return rs.wasNull();
            } catch (SQLException e) {
                throw new DataAccessException("Erro ao ler coluna " + column, e);
            }
        }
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