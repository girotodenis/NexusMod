package com.dsg.nexusmod;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.Session;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.ThemeRegistry;

/**
 * Serviços da aplicação montados e injetados pelo bootstrap do host.
 */
public final class AppServices {

	private final Session session;
	private final SettingsService settingsService;
	private final ThemeRegistry themeRegistry;
	private final OSGiFramework osgiCore;
	private final PluginInstallService pluginInstallService;
	private final HostEnvironment hostEnvironment;

	public AppServices(Session session, SettingsService settingsService, ThemeRegistry themeRegistry,
			OSGiFramework osgiCore, PluginInstallService pluginInstallService, HostEnvironment hostEnvironment) {
		this.session = session;
		this.settingsService = settingsService;
		this.themeRegistry = themeRegistry;
		this.osgiCore = osgiCore;
		this.pluginInstallService = pluginInstallService;
		this.hostEnvironment = hostEnvironment;
	}

	public Session session() {
		return session;
	}

	public SettingsService settingsService() {
		return settingsService;
	}

	public ThemeRegistry themeRegistry() {
		return themeRegistry;
	}

	public OSGiFramework osgiCore() {
		return osgiCore;
	}

	public PluginInstallService pluginInstallService() {
		return pluginInstallService;
	}

	public HostEnvironment hostEnvironment() {
		return hostEnvironment;
	}
}
