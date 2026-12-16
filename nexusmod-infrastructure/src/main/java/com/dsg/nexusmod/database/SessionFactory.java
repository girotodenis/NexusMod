package com.dsg.nexusmod.database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;

import com.dsg.nexusmod.osgi.SqlSession;

/**
 * Monta o banco SQLite e cria sessões ligadas à conexão da instância.
 */
public class SessionFactory implements AutoCloseable {

	private final SqliteConnectionProvider connectionProvider;

	public SessionFactory(Path dbDir) {
		try {
			Files.createDirectories(dbDir);
			String dbUrl = String.format("jdbc:sqlite:%s/%s", dbDir.toFile().getCanonicalPath(), "app.db");
			this.connectionProvider = new SqliteConnectionProvider(dbUrl);
		} catch (IOException e) {
			throw new RuntimeException("Erro ao inicializar o banco de dados", e);
		}
	}

	public SqlSession openSession() {
		return new DatabaseSession(connectionProvider.connection());
	}

	public Connection connection() {
		return connectionProvider.connection();
	}

	@Override
	public void close() {
		connectionProvider.close();
	}
}
