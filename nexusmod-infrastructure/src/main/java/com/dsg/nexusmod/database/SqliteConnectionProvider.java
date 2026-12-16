package com.dsg.nexusmod.database;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fornece uma conexão JDBC SQLite gerenciada por instância.
 */
public class SqliteConnectionProvider implements AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(SqliteConnectionProvider.class);

	private final Connection connection;

	public SqliteConnectionProvider(Path dbFile) {
		this("jdbc:sqlite:" + dbFile.toAbsolutePath());
	}

	public SqliteConnectionProvider(String dbUrl) {
		try {
			this.connection = DriverManager.getConnection(dbUrl);
			log.trace("Conexão com o banco de dados SQLite estabelecida.");
		} catch (SQLException e) {
			throw new RuntimeException("Erro ao conectar ao banco de dados: " + e.getMessage(), e);
		}
	}

	public Connection connection() {
		return connection;
	}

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
