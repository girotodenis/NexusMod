package com.dsg.nexusmod.database;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fornece uma conexão JDBC SQLite gerenciada por instância.
 * <p>
 * A conexão é aberta no construtor por meio de
 * {@link DriverManager#getConnection(String)} e reutilizada em todas as
 * chamadas a {@link #connection()}. O fechamento é feito por {@link #close()},
 * que é idempotente do ponto de vista da JDBC (fechar uma conexão já fechada é
 * uma operação sem efeito); erros de fechamento são apenas registrados em log
 * em nível {@code WARN}, sem propagação.
 * <p>
 * Thread-safety: a conexão deve ser usada conforme a política do driver; esta
 * classe não adiciona sincronização.
 *
 * @see SessionFactory
 */
public class SqliteConnectionProvider implements AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(SqliteConnectionProvider.class);

	/** Conexão JDBC aberta no construtor e compartilhada pela instância. */
	private final Connection connection;

	/**
	 * Abre uma conexão SQLite com o arquivo indicado.
	 *
	 * @param dbFile arquivo do banco SQLite
	 * @throws RuntimeException se a conexão não puder ser aberta
	 */
	public SqliteConnectionProvider(Path dbFile) {
		this("jdbc:sqlite:" + dbFile.toAbsolutePath());
	}

	/**
	 * Abre uma conexão JDBC com a URL informada.
	 *
	 * @param dbUrl URL JDBC do banco de dados
	 * @throws RuntimeException se a conexão não puder ser aberta
	 */
	public SqliteConnectionProvider(String dbUrl) {
		try {
			this.connection = DriverManager.getConnection(dbUrl);
			log.trace("Conexão com o banco de dados SQLite estabelecida.");
		} catch (SQLException e) {
			throw new RuntimeException("Erro ao conectar ao banco de dados: " + e.getMessage(), e);
		}
	}

	/**
	 * Retorna a conexão JDBC gerenciada por esta instância.
	 *
	 * @return conexão JDBC aberta
	 */
	public Connection connection() {
		return connection;
	}

	/**
	 * Fecha a conexão JDBC; falhas de fechamento são registradas em log e não
	 * propagadas.
	 */
	@Override
	public void close() {
		try {
			connection.close();
			log.trace("Conexão com o banco de dados SQLite fechada.");
		} catch (SQLException e) {
			log.warn("Erro ao fechar o banco de dados: {}", e.getMessage());
		}
	}
}
