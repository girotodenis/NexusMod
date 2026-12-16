package com.dsg.nexusmod.database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;

import com.dsg.nexusmod.osgi.SqlSession;

/**
 * Monta o banco SQLite e cria sessões ligadas à conexão da instância.
 * <p>
 * Responsabilidades:
 * <ul>
 * <li>garantir a existência do diretório do banco (criando-o se necessário);</li>
 * <li>montar a URL JDBC do arquivo {@code app.db} dentro desse diretório;</li>
 * <li>manter uma única {@link Connection} SQLite por meio do
 * {@link SqliteConnectionProvider};</li>
 * <li>entregar novas {@link SqlSession} ({@link DatabaseSession}) que
 * compartilham essa conexão;</li>
 * <li>fechar a conexão no método {@link #close()}.</li>
 * </ul>
 * <p>
 * Recursos: a conexão é aberta no construtor e liberada apenas em
 * {@link #close()}; a classe é {@link AutoCloseable} e deve ser fechada no
 * encerramento da aplicação. As sessões devolvidas por {@link #openSession()}
 * não fecham a conexão compartilhada. Não há sincronização interna: a
 * conexão SQLite única é compartilhada pelas sessões.
 *
 * @see SqliteConnectionProvider
 * @see DatabaseSession
 */
public class SessionFactory implements AutoCloseable {

	/** Provedor da conexão SQLite única da instância. */
	private final SqliteConnectionProvider connectionProvider;

	/**
	 * Cria o diretório do banco, se necessário, e abre a conexão com o arquivo
	 * {@code app.db} dentro dele.
	 *
	 * @param dbDir diretório onde o arquivo do banco será armazenado
	 * @throws RuntimeException se não for possível criar o diretório ou abrir a
	 *                          conexão JDBC
	 */
	public SessionFactory(Path dbDir) {
		try {
			Files.createDirectories(dbDir);
			String dbUrl = String.format("jdbc:sqlite:%s/%s", dbDir.toFile().getCanonicalPath(), "app.db");
			this.connectionProvider = new SqliteConnectionProvider(dbUrl);
		} catch (IOException e) {
			throw new RuntimeException("Erro ao inicializar o banco de dados", e);
		}
	}

	/**
	 * Cria uma nova sessão de acesso a dados sobre a conexão compartilhada.
	 *
	 * @return nova {@link SqlSession} apoiada na conexão da instância
	 */
	public SqlSession openSession() {
		return new DatabaseSession(connectionProvider.connection());
	}

	/**
	 * Retorna a conexão JDBC subjacente à instância.
	 *
	 * @return conexão JDBC compartilhada
	 */
	public Connection connection() {
		return connectionProvider.connection();
	}

	/**
	 * Fecha a conexão JDBC compartilhada da instância.
	 */
	@Override
	public void close() {
		connectionProvider.close();
	}
}
