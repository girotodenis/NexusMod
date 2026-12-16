package com.dsg.nexusmod.settings;

import java.util.LinkedHashMap;
import java.util.Map;

import com.dsg.nexusmod.osgi.DataAccessException;
import com.dsg.nexusmod.osgi.PluginSettingsRepository;
import com.dsg.nexusmod.osgi.SqlSession;

/**
 * Repositório de configurações por plugin implementado sobre o banco SQLite do
 * host. Plugins recebem apenas o contrato de domínio, sem {@code java.sql.*}.
 */
public class SqlitePluginSettingsRepository implements PluginSettingsRepository {

	private static final String TABLE = "app_settings";

	private final SqlSession session;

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

	@Override
	public String get(String pluginId, String key, String defaultValue) {
		try {
			return session.query("SELECT value FROM " + TABLE + " WHERE plugin_id = ? AND key = ?",
					rs -> rs.next() ? rs.getString(1) : defaultValue, pluginId, key);
		} catch (java.sql.SQLException e) {
			throw new DataAccessException("Erro ao ler configuração " + pluginId + "/" + key, e);
		}
	}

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
