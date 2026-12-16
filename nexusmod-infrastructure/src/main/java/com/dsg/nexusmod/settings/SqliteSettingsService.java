package com.dsg.nexusmod.settings;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.SqlSession;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Implementação de {@link SettingsService} persistida em SQLite. Cada plugin
 * possui um namespace próprio (coluna {@code plugin_id}) e os valores são
 * armazenados como texto.
 */
public class SqliteSettingsService implements SettingsService {

	private static final Logger log = LoggerFactory.getLogger(SqliteSettingsService.class);

	private static final String TABLE = "app_settings";

	private final SqlSession session;
	private final List<SettingsContributor> contributors = new CopyOnWriteArrayList<>();

	public SqliteSettingsService(SqlSession session) {
		this.session = session;
		createTable();
	}

	private void createTable() {
		try {
			session.executeUpdate("CREATE TABLE IF NOT EXISTS " + TABLE
					+ " (plugin_id TEXT NOT NULL, key TEXT NOT NULL, value TEXT, "
					+ "PRIMARY KEY (plugin_id, key))");
		} catch (SQLException e) {
			throw new RuntimeException("Erro ao criar a tabela de configurações", e);
		}
	}

	@Override
	public String get(String pluginId, String key, String defaultValue) {
		try {
			return session.query("SELECT value FROM " + TABLE + " WHERE plugin_id = ? AND key = ?",
					rs -> rs.next() ? rs.getString(1) : defaultValue, pluginId, key);
		} catch (SQLException e) {
			log.error("Erro ao ler configuração {}/{}", pluginId, key, e);
			return defaultValue;
		}
	}

	@Override
	public void set(String pluginId, String key, String value) {
		try {
			session.executeUpdate(
					"INSERT INTO " + TABLE + " (plugin_id, key, value) VALUES (?, ?, ?) "
							+ "ON CONFLICT(plugin_id, key) DO UPDATE SET value = excluded.value",
					pluginId, key, value);
		} catch (SQLException e) {
			log.error("Erro ao gravar configuração {}/{}", pluginId, key, e);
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
		} catch (SQLException e) {
			log.error("Erro ao ler configurações do plugin {}", pluginId, e);
			return new LinkedHashMap<>();
		}
	}

	@Override
	public void register(SettingsContributor contributor) {
		if (contributor != null) {
			contributors.add(contributor);
		}
	}

	@Override
	public void unregister(SettingsContributor contributor) {
		if (contributor != null) {
			contributors.removeIf(current -> current == contributor || current.id().equals(contributor.id()));
		}
	}

	@Override
	public List<SettingsContributor> getContributors() {
		return new ArrayList<>(contributors);
	}
}
