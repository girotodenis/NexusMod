package com.dsg.nexusmod.settings;

import java.util.Optional;

import com.dsg.nexusmod.osgi.AppSettingsRepository;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Chaves globais da base persistidas no namespace {@code system}.
 * <p>
 * Adapta o {@link SettingsService} do host ao contrato puro
 * {@link AppSettingsRepository} exposto aos plugins, mapeando todas as chaves
 * para o namespace fixo {@value #SYSTEM_NS}. Não abre conexões nem SQL
 * diretamente: a persistência efetiva (tabela {@code app_settings} em SQLite) é
 * responsabilidade do {@code SettingsService} injetado.
 * <p>
 * O namespace fixo isola as configurações globais da aplicação das
 * configurações de cada plugin, que usam o próprio {@code pluginId} como
 * namespace.
 *
 * @see SettingsService
 * @see AppSettingsRepository
 * @see SqliteSettingsService
 */
public class SqliteAppSettingsRepository implements AppSettingsRepository {

	/** Namespace usado para armazenar as configurações globais da aplicação. */
	static final String SYSTEM_NS = "system";

	/** Serviço de configurações que realiza a persistência. */
	private final SettingsService settingsService;

	/**
	 * Cria o repositório sobre o serviço de configurações informado.
	 *
	 * @param settingsService serviço de configurações do host; não deve ser
	 *                        {@code null}
	 */
	public SqliteAppSettingsRepository(SettingsService settingsService) {
		this.settingsService = settingsService;
	}

	/**
	 * Lê uma chave global, retornando o valor padrão se ela não existir.
	 *
	 * @param key          chave da configuração global
	 * @param defaultValue valor retornado quando a chave não está definida
	 * @return valor persistido ou {@code defaultValue}
	 */
	@Override
	public String get(String key, String defaultValue) {
		return settingsService.get(SYSTEM_NS, key, defaultValue);
	}

	/**
	 * Procura uma chave global, distinguindo ausência de valor.
	 *
	 * @param key chave da configuração global
	 * @return valor encontrado, ou {@link Optional#empty()} se a chave não
	 *         existir ou estiver gravada como {@code null}
	 */
	@Override
	public Optional<String> find(String key) {
		String value = settingsService.get(SYSTEM_NS, key, null);
		return value == null ? Optional.empty() : Optional.of(value);
	}

	/**
	 * Grava uma chave global no namespace {@code system}.
	 *
	 * @param key   chave da configuração global
	 * @param value valor a persistir
	 */
	@Override
	public void set(String key, String value) {
		settingsService.set(SYSTEM_NS, key, value);
	}
}
