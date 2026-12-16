package com.dsg.nexusmod.settings;

import java.util.LinkedHashMap;
import java.util.Map;

import com.dsg.nexusmod.osgi.DataAccessException;
import com.dsg.nexusmod.osgi.PluginSettingsRepository;
import com.dsg.nexusmod.osgi.SqlSession;

/**
 * Repositório de configurações por plugin implementado sobre o banco SQLite do
 * host. Plugins recebem apenas o contrato de domínio, sem {@code java.sql.*}.
 * <p>
 * Responsabilidades e SQL:
 * <ul>
 * <li>no construtor, cria a tabela {@code app_settings} com as colunas
 * {@code plugin_id}, {@code key} e {@code value}, chave primária composta por
 * {@code (plugin_id, key)};</li>
 * <li>{@link #get(String, String, String)} executa um {@code SELECT} filtrado
 * pela dupla plugin/chave dentro da função de callback, que fecha o
 * {@code ResultSet} automaticamente;</li>
 * <li>{@link #set(String, String, String)} usa {@code INSERT ... ON CONFLICT DO
 * UPDATE} (upsert) para inserir ou sobrescrever o valor;</li>
 * <li>{@link #getAll(String)} devolve um {@link LinkedHashMap} preservando a
 * ordem retornada pela consulta.</li>
 * </ul>
 * <p>
 * Transações: cada operação é executada em autocommit sobre o {@link SqlSession}
 * compartilhado; não há controle transacional explícito nem sincronização
 * interna entre chamadas concorrentes ou múltiplas instâncias. Erros de JDBC
 * são convertidos em {@link DataAccessException} com a chave afetada na
 * mensagem.
 *
 * @see PluginSettingsRepository
 * @see SqlSession
 * @see SqliteSettingsService
 */
public class SqlitePluginSettingsRepository implements PluginSettingsRepository {

	/** Nome da tabela SQLite que armazena as configurações por plugin. */
	private static final String TABLE = "app_settings";

	/** Sessão JDBC compartilhada usada para todas as operações. */
	private final SqlSession session;

	/**
	 * Cria o repositório sobre a sessão informada e garante a existência da
	 * tabela {@code app_settings}.
	 *
	 * @param session sessão JDBC do host
	 * @throws DataAccessException se a tabela não puder ser criada
	 */
	public SqlitePluginSettingsRepository(SqlSession session) {
		this.session = session;
		try {
			session.executeUpdate("CREATE TABLE IF NOT EXISTS " + TABLE
					+ " (plugin_id TEXT NOT NULL, key TEXT NOT NULL, value TEXT, "
					+ "PRIMARY KEY (plugin_id, key))");
		} catch (java.sql.SQLException e) {
			throw new DataAccessException("Erro ao criar a tabela de configurações", e);
		}
	}

	/**
	 * Lê o valor de uma chave do plugin informado, retornando o padrão quando
	 * ausente.
	 *
	 * @param pluginId     identificador do plugin (namespace)
	 * @param key          chave da configuração
	 * @param defaultValue valor retornado se a chave não existir
	 * @return valor persistido ou {@code defaultValue}
	 * @throws DataAccessException se a consulta falhar
	 */
	@Override
	public String get(String pluginId, String key, String defaultValue) {
		try {
			return session.query("SELECT value FROM " + TABLE + " WHERE plugin_id = ? AND key = ?",
					rs -> rs.next() ? rs.getString(1) : defaultValue, pluginId, key);
		} catch (java.sql.SQLException e) {
			throw new DataAccessException("Erro ao ler configuração " + pluginId + "/" + key, e);
		}
	}

	/**
	 * Insere ou atualiza o valor de uma chave do plugin informado usando upsert
	 * ({@code ON CONFLICT DO UPDATE}).
	 *
	 * @param pluginId identificador do plugin (namespace)
	 * @param key      chave da configuração
	 * @param value    valor a gravar
	 * @throws DataAccessException se a gravação falhar
	 */
	@Override
	public void set(String pluginId, String key, String value) {
		try {
			session.executeUpdate(
					"INSERT INTO " + TABLE + " (plugin_id, key, value) VALUES (?, ?, ?) "
							+ "ON CONFLICT(plugin_id, key) DO UPDATE SET value = excluded.value",
					pluginId, key, value);
		} catch (java.sql.SQLException e) {
			throw new DataAccessException("Erro ao gravar configuração " + pluginId + "/" + key, e);
		}
	}

	/**
	 * Lê todas as chaves e valores do plugin informado, preservando a ordem
	 * retornada pela consulta.
	 *
	 * @param pluginId identificador do plugin (namespace)
	 * @return mapa de chave para valor; vazio se o plugin não tiver configurações
	 * @throws DataAccessException se a consulta falhar
	 */
	@Override
	public Map<String, String> getAll(String pluginId) {
		try {
			Map<String, String> values = new LinkedHashMap<>();
			session.query("SELECT key, value FROM " + TABLE + " WHERE plugin_id = ?", rs -> {
				while (rs.next()) {
					values.put(rs.getString(1), rs.getString(2));
				}
				return values;
			}, pluginId);
			return values;
		} catch (java.sql.SQLException e) {
			throw new DataAccessException("Erro ao ler configurações do plugin " + pluginId, e);
		}
	}
}
