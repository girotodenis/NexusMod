package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.PluginUpdateService;

/**
 * Serviços tipados injetados no host em cada plugin carregado. Substitui o
 * antigo service locator {@code CoreResourses}.
 */
public interface PluginServices {

	SettingsService settings();

	PluginInstallService install();

	HostEnvironment environment();

	EventBus events();

	PluginUpdateService updates();

	PluginScope scope();

	/**
	 * @deprecated use {@link PluginSettingsRepository} ou {@link UnitOfWork}.
	 */
	@Deprecated
	Session session();
}
