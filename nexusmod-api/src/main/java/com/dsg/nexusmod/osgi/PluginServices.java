package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.PluginUpdateService;

/**
 * Serviços tipados injetados em cada plugin carregado. Nenhum getter retorna
 * {@code null} e não há exposição de {@code java.sql.Session}.
 */
public interface PluginServices {

	PluginSettingsRepository pluginSettings();

	AppSettingsRepository appSettings();

	UnitOfWork unitOfWork();

	SettingsService settings();

	PluginInstallService install();

	HostEnvironment environment();

	EventBus events();

	PluginUpdateService updates();

	PluginScope scope();
}
