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
 * <p>
 * Responsabilidades:
 * <ul>
 * <li>criar a tabela {@code app_settings} no construtor, com chave primária
 * composta {@code (plugin_id, key)};</li>
 * <li>ler e gravar valores simples (chave/valor) por namespace, usando
 * {@code SELECT} parametrizado e upsert ({@code INSERT ... ON CONFLICT DO
 * UPDATE});</li>
 * <li>manter a lista de {@link SettingsContributor} registradas por plugins para
 * exibir seções na tela de configurações.</li>
 * </ul>
 * <p>
 * Tratamento de erros: diferentemente do repositório de plugins, esta classe é
 * usada pela UI e pelos serviços do host e <b>não propaga</b> falhas de SQL nas
 * operações de leitura/gravação — registra em log e retorna o valor padrão
 * ({@code defaultValue} ou mapa vazio). A criação da tabela, porém, lança
 * {@link RuntimeException} se falhar, pois a aplicação não pode operar sem
 * persistência.
 * <p>
 * Concorrência: a lista de contribuintes usa
 * {@link CopyOnWriteArrayList}, permitindo registro/remoção concorrentes com
 * iteração segura. As operações de banco não são sincronizadas e compartilham
 * a {@link SqlSession} do host; cada operação é executada em autocommit.
 *
 * @see SettingsService
 * @see SettingsContributor
 * @see SqlitePluginSettingsRepository
 */
public class SqliteSettingsService implements SettingsService {

	private static final Logger log = LoggerFactory.getLogger(SqliteSettingsService.class);

	/** Nome da tabela SQLite que armazena as configurações. */
	private static final String TABLE = "app_settings";

	/** Sessão JDBC compartilhada usada para todas as operações. */
	private final SqlSession session;
	/** Contribuintes de seções de configuração, seguros para iteração concorrente. */
	private final List<SettingsContributor> contributors = new CopyOnWriteArrayList<>();
	/** Listeners notificados quando a lista de contribuintes muda. */
	private final List<Runnable> contributorsListeners = new CopyOnWriteArrayList<>();

	/**
	 * Cria o serviço sobre a sessão informada e garante a existência da tabela
	 * {@code app_settings}.
	 *
	 * @param session sessão JDBC do host
	 * @throws RuntimeException se a tabela não puder ser criada
	 */
	public SqliteSettingsService(SqlSession session) {
		this.session = session;
		createTable();
	}

	/**
	 * Cria a tabela {@code app_settings} caso ainda não exista, convertendo
	 * falhas de JDBC em {@link RuntimeException}.
	 *
	 * @throws RuntimeException se o comando DDL falhar
	 */
	private void createTable() {
		try {
			session.executeUpdate("CREATE TABLE IF NOT EXISTS " + TABLE
					+ " (plugin_id TEXT NOT NULL, key TEXT NOT NULL, value TEXT, "
					+ "PRIMARY KEY (plugin_id, key))");
		} catch (SQLException e) {
			throw new RuntimeException("Erro ao criar a tabela de configurações", e);
		}
	}

	/**
	 * Lê uma configuração do namespace informado. Em caso de falha de banco,
	 * registra em log erro e devolve o valor padrão.
	 *
	 * @param pluginId     namespace (identificador do plugin, ou {@code system}
	 *                     para chaves globais)
	 * @param key          chave da configuração
	 * @param defaultValue valor retornado quando a chave não existe ou ocorre
	 *                     falha
	 * @return valor persistido ou {@code defaultValue}
	 */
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

	/**
	 * Grava uma configuração no namespace informado usando upsert. Em caso de
	 * falha de banco, registra em log erro sem propagar exceção.
	 *
	 * @param pluginId namespace (identificador do plugin, ou {@code system} para
	 *                 chaves globais)
	 * @param key      chave da configuração
	 * @param value    valor a gravar
	 */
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

	/**
	 * Lê todas as configurações do namespace informado. Em caso de falha de
	 * banco, registra em log erro e devolve um mapa vazio.
	 *
	 * @param pluginId namespace (identificador do plugin, ou {@code system} para
	 *                 chaves globais)
	 * @return mapa de chave para valor, preservando a ordem da consulta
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
		} catch (SQLException e) {
			log.error("Erro ao ler configurações do plugin {}", pluginId, e);
			return new LinkedHashMap<>();
		}
	}

	/**
	 * Registra um contribuinte de seção de configurações; valores {@code null}
	 * são ignorados.
	 *
	 * @param contributor contribuinte a adicionar
	 */
	@Override
	public void register(SettingsContributor contributor) {
		if (contributor != null) {
			contributors.add(contributor);
			notifyContributorsChanged();
		}
	}

	/**
	 * Remove um contribuinte de seção de configurações, comparando por
	 * identidade ou por identificador ({@link SettingsContributor#id()}).
	 * Valores {@code null} são ignorados.
	 *
	 * @param contributor contribuinte a remover
	 */
	@Override
	public void unregister(SettingsContributor contributor) {
		if (contributor != null
				&& contributors.removeIf(current -> current == contributor || current.id().equals(contributor.id()))) {
			notifyContributorsChanged();
		}
	}

	/**
	 * Retorna uma cópia da lista de contribuintes registrados, permitindo
	 * iteração segura pelo chamador.
	 *
	 * @return nova lista com os contribuintes ativos
	 */
	@Override
	public List<SettingsContributor> getContributors() {
		return new ArrayList<>(contributors);
	}

	/**
	 * Registra um listener de mudanças na lista de contribuintes, ignorando
	 * valores nulos.
	 *
	 * @param listener callback a registrar
	 */
	@Override
	public void addContributorsListener(Runnable listener) {
		if (listener != null) {
			contributorsListeners.add(listener);
		}
	}

	/**
	 * Remove um listener previamente registrado.
	 *
	 * @param listener callback a remover
	 */
	@Override
	public void removeContributorsListener(Runnable listener) {
		if (listener != null) {
			contributorsListeners.remove(listener);
		}
	}

	/**
	 * Notifica todos os listeners de mudanças na lista de contribuintes,
	 * isolando falhas individuais para não interromper o registro do plugin.
	 */
	private void notifyContributorsChanged() {
		for (Runnable listener : contributorsListeners) {
			try {
				listener.run();
			} catch (RuntimeException e) {
				log.warn("Listener de contribuintes de configuração lançou exceção", e);
			}
		}
	}
}
