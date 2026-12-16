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

/**
 * Implementação JDBC de {@link SqlSession} e {@link UnitOfWork} baseada em uma
 * única {@link Connection}.
 * <p>
 * Traduz operações de acesso a dados para JDBC e converte {@link SQLException}
 * em {@link DataAccessException} (exceção de domínio que não expõe
 * {@code java.sql.*} aos plugins). As operações de transação explícitas
 * ({@link #begin()}, {@link #commit()}, {@link #rollback()}) usam o modo de
 * commit manual da conexão; os métodos de consulta/atualização abrem
 * {@link PreparedStatement} e {@link ResultSet} em blocos try-with-resources,
 * garantindo o fechamento dos recursos mesmo em caso de erro.
 * <p>
 * Concorrência: a classe não sincroniza o acesso à conexão. Ela é pensada para
 * uso por uma única thread ou para ser protegida externamente; a
 * {@link Connection} subjacente é compartilhada com o {@code SessionFactory} e
 * outros membros do host.
 * <p>
 * A conexão não é fechada por esta classe; o fechamento é responsabilidade de
 * {@code SessionFactory}/{@code SqliteConnectionProvider}.
 *
 * @see SqlSession
 * @see UnitOfWork
 * @see SessionFactory
 */
public class DatabaseSession implements SqlSession, UnitOfWork {

    /** Conexão JDBC compartilhada usada para todas as operações. */
    private final Connection connection;

    /**
     * Cria a sessão sobre a conexão JDBC informada.
     *
     * @param connection conexão JDBC ativa; não pode ser {@code null}
     * @throws NullPointerException se {@code connection} for {@code null}
     */
    public DatabaseSession(Connection connection) {
        this.connection = java.util.Objects.requireNonNull(connection, "connection");
    }


    /**
     * Inicia uma transação, traduzindo falhas de JDBC em
     * {@link DataAccessException}.
     *
     * @throws DataAccessException se não for possível desativar o commit
     *                             automático da conexão
     */
    @Override
    public void begin() {
        try {
            beginTransaction();
        } catch (SQLException e) {
            throw new DataAccessException("Erro ao iniciar transação", e);
        }
    }

    /**
     * Confirma a transação atual, traduzindo falhas de JDBC em
     * {@link DataAccessException}.
     *
     * @throws DataAccessException se ocorrer erro ao confirmar a transação
     */
    @Override
    public void commit() {
        try {
            commitTransaction();
        } catch (SQLException e) {
            throw new DataAccessException("Erro ao confirmar transação", e);
        }
    }

    /**
     * Cancela a transação atual, traduzindo falhas de JDBC em
     * {@link DataAccessException}.
     *
     * @throws DataAccessException se ocorrer erro ao cancelar a transação
     */
    @Override
    public void rollback() {
        try {
            rollbackTransaction();
        } catch (SQLException e) {
            throw new DataAccessException("Erro ao cancelar transação", e);
        }
    }

    /**
     * Inicia uma transação no banco de dados desativando o commit automático
     * da conexão JDBC subjacente.
     *
     * @throws SQLException Se ocorrer um erro ao iniciar a transação.
     */
    @Override
	public void beginTransaction() throws SQLException {
        connection.setAutoCommit(false);
    }

    /**
     * Confirma a transação atual e restaura o commit automático da conexão.
     *
     * @throws SQLException Se ocorrer um erro ao confirmar a transação.
     */
    @Override
	public void commitTransaction() throws SQLException {
        connection.commit();
        connection.setAutoCommit(true);
    }

    /**
     * Cancela a transação atual e restaura o commit automático da conexão.
     *
     * @throws SQLException Se ocorrer um erro ao cancelar a transação.
     */
    @Override
	public void rollbackTransaction() throws SQLException {
        connection.rollback();
        connection.setAutoCommit(true);
    }

    /**
     * Executa um comando SQL que não retorna resultados (INSERT, UPDATE, DELETE),
     * vinculando os parâmetros posicionalmente e fechando o
     * {@link PreparedStatement} ao final.
     *
     * @param sql    Comando SQL.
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
     *
     * @param <T>     tipo do resultado produzido pelo handler
     * @param sql     Comando SQL.
     * @param handler Processador do ResultSet.
     * @param params  Parâmetros para o comando SQL.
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
     * Executa um comando SQL que retorna resultados (SELECT) sem fechar o
     * {@link PreparedStatement}, deixando o {@link ResultSet} aberto para o
     * chamador.
     *
     * @deprecated Use {@link #query(String, SqlSession.ResultSetHandler, Object...)}
     *             para garantir que o {@link ResultSet} seja fechado.
     * @param sql    Comando SQL.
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
     * Executa INSERT/UPDATE/DELETE traduzindo falhas de JDBC em
     * {@link DataAccessException}.
     *
     * @param sql    comando SQL de atualização
     * @param params parâmetros posicionais do comando
     * @return número de linhas afetadas
     * @throws DataAccessException se a execução do comando falhar
     */
    @Override
    public int update(String sql, Object... params) {
        try {
            return executeUpdate(sql, params);
        } catch (SQLException e) {
            throw new DataAccessException("Erro ao executar update", e);
        }
    }

    /**
     * Executa um SELECT e mapeia cada linha para um objeto de domínio por meio
     * de {@link RowMapper}, sem expor {@code java.sql.*} ao mapeador.
     *
     * @param <T>     tipo dos objetos mapeados
     * @param sql     comando SQL de consulta
     * @param mapper  mapeador de cada linha
     * @param params  parâmetros posicionais do comando
     * @return lista com os objetos mapeados, na ordem das linhas retornadas
     * @throws DataAccessException se a consulta ou a leitura das colunas falhar
     */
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

    /**
     * Adaptador que expõe as colunas da linha corrente do {@link ResultSet}
     * como um {@link RowReader} puro, convertendo falhas de JDBC em
     * {@link DataAccessException}.
     */
    private static final class JdbcRowReader implements RowReader {
        /** ResultSet posicionado na linha atualmente mapeada. */
        private final ResultSet rs;

        /**
         * Cria o leitor sobre o {@link ResultSet} corrente.
         *
         * @param rs conjunto de resultados posicionado na linha a ler
         */
        private JdbcRowReader(ResultSet rs) {
            this.rs = rs;
        }

        /**
         * Lê uma coluna como texto.
         *
         * @param column nome da coluna
         * @return valor textual da coluna, ou {@code null} se for SQL NULL
         * @throws DataAccessException se a leitura falhar
         */
        @Override
        public String string(String column) {
            try {
                return rs.getString(column);
            } catch (SQLException e) {
                throw new DataAccessException("Erro ao ler coluna " + column, e);
            }
        }

        /**
         * Lê uma coluna numérica como {@link Long}, preservando SQL NULL como
         * {@code null} em vez de zero.
         *
         * @param column nome da coluna
         * @return valor da coluna ou {@code null} se for SQL NULL
         * @throws DataAccessException se a leitura falhar
         */
        @Override
        public Long longValue(String column) {
            try {
                long value = rs.getLong(column);
                return rs.wasNull() ? null : value;
            } catch (SQLException e) {
                throw new DataAccessException("Erro ao ler coluna " + column, e);
            }
        }

        /**
         * Verifica se a coluna informada contém SQL NULL.
         *
         * @param column nome da coluna
         * @return {@code true} se o valor da coluna for SQL NULL
         * @throws DataAccessException se a leitura falhar
         */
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
     * Define os parâmetros do PreparedStatement na ordem posicional, iniciando
     * no índice JDBC 1.
     *
     * @param stmt   PreparedStatement.
     * @param params Parâmetros a serem definidos.
     * @throws SQLException Se ocorrer um erro ao definir os parâmetros.
     */
    private void setParameters(PreparedStatement stmt, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            stmt.setObject(i + 1, params[i]);
        }
    }
}