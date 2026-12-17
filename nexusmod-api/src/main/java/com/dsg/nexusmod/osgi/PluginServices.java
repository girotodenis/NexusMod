package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.telemetry.TelemetryPort;
import com.dsg.nexusmod.updates.PluginUpdateService;

/**
 * Serviços tipados injetados em cada plugin carregado. Nenhum getter retorna
 * {@code null} e não há exposição de {@code java.sql.Session}.
 *
 * <p>É o ponto de acesso do plugin aos recursos do host: persistência isolada
 * ({@link PluginSettingsRepository}), configurações globais
 * ({@link AppSettingsRepository} e {@link SettingsService}), transações
 * ({@link UnitOfWork}), instalação ({@link PluginInstallService}), caminhos
 * ({@link HostEnvironment}), eventos ({@link EventBus}), atualizações
 * ({@link PluginUpdateService}) e escopo/sessão ({@link PluginScope}).</p>
 *
 * <p>Quando algum serviço opcional ainda não está montado, o host injeta
 * implementações neutras (por exemplo,
 * {@link com.dsg.nexusmod.updates.DisabledPluginUpdateService}) para manter
 * todos os getters não nulos. Os objetos devolvidos são compartilhados entre
 * telas do mesmo plugin; a sessão do escopo é isolada por carregamento.</p>
 *
 * @see PluginScope
 * @see PluginSession
 * @see HostEnvironment
 */
public interface PluginServices {

	/**
	 * Retorna o repositório de configurações isoladas do plugin.
	 *
	 * @return repositório de configurações do plugin; nunca {@code null}
	 */
	PluginSettingsRepository pluginSettings();

	/**
	 * Retorna o repositório de configurações globais da base.
	 *
	 * @return repositório de configurações globais; nunca {@code null}
	 */
	AppSettingsRepository appSettings();

	/**
	 * Retorna a unidade de trabalho transacional para acesso a dados.
	 *
	 * @return unidade de trabalho; nunca {@code null}
	 */
	UnitOfWork unitOfWork();

	/**
	 * Retorna o serviço central de configurações e seções contribuídas.
	 *
	 * @return serviço de configurações; nunca {@code null}
	 */
	SettingsService settings();

	/**
	 * Retorna o serviço de inspeção/instalação/desinstalação de plugins.
	 *
	 * @return serviço de instalação; nunca {@code null}
	 */
	PluginInstallService install();

	/**
	 * Retorna os caminhos do ambiente do host.
	 *
	 * @return ambiente do host; nunca {@code null}
	 */
	HostEnvironment environment();

	/**
	 * Retorna o barramento de eventos tipado da aplicação.
	 *
	 * @return barramento de eventos; nunca {@code null}
	 */
	EventBus events();

	/**
	 * Retorna o serviço de atualização online de plugins.
	 *
	 * @return serviço de atualização; nunca {@code null}
	 */
	PluginUpdateService updates();

	/**
	 * Retorna o escopo de vida e a sessão do plugin atual.
	 *
	 * @return escopo do plugin; nunca {@code null}
	 */
	PluginScope scope();

	/**
	 * Retorna a porta de produção de telemetria do plugin. A implementação padrão
	 * devolve uma porta no-op, preservando compatibilidade com implementações
	 * existentes e cenários sem hub configurado.
	 *
	 * @return porta de telemetria; nunca {@code null}
	 */
	default TelemetryPort telemetry() {
		return TelemetryPort.noop();
	}
}
