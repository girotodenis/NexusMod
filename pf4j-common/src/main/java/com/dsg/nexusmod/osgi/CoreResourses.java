package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.ui.SettingsService;

public class CoreResourses {
	
	private Session session;
	private OSGiFramework osgiService;
	private Plugin plugin;
	private SettingsService settingsService;
	private PluginInstallService pluginInstallService;
	private HostEnvironment hostEnvironment;
	private EventBus eventBus;
	
	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin) {
		this(session, osgiService, plugin, null, null, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService) {
		this(session, osgiService, plugin, settingsService, null, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment) {
		this(session, osgiService, plugin, settingsService, pluginInstallService, hostEnvironment, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment, EventBus eventBus) {
		super();
		this.session = session;
		this.osgiService = osgiService;
		this.plugin = plugin;
		this.settingsService = settingsService;
		this.pluginInstallService = pluginInstallService;
		this.hostEnvironment = hostEnvironment;
		this.eventBus = eventBus;
	}

	public Session getSession() {
		return session;
	}

	public OSGiFramework getOsgiService() {
		return osgiService;
	}

	public Plugin getPlugin() {
		return plugin;
	}

	/**
	 * Serviço de configurações globais (pode ser {@code null} em contextos onde
	 * o serviço ainda não foi inicializado).
	 */
	public SettingsService getSettingsService() {
		return settingsService;
	}

	/**
	 * Serviço de inspeção/instalação/desinstalação de plugins (pode ser
	 * {@code null} em contextos onde o serviço ainda não foi inicializado).
	 */
	public PluginInstallService getPluginInstallService() {
		return pluginInstallService;
	}

	/**
	 * Caminhos do ambiente do host (pode ser {@code null} em contextos onde o
	 * ambiente ainda não foi inicializado).
	 */
	public HostEnvironment getHostEnvironment() {
		return hostEnvironment;
	}

	/**
	 * Barramento de eventos do host (pode ser {@code null} em contextos onde o
	 * ambiente ainda não foi inicializado).
	 */
	public EventBus getEventBus() {
		return eventBus;
	}
	
}
