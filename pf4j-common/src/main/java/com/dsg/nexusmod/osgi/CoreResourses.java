package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.ui.SettingsService;

public class CoreResourses {
	
	private Session session;
	private OSGiFramework osgiService;
	private Plugin plugin;
	private SettingsService settingsService;
	
	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin) {
		this(session, osgiService, plugin, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService) {
		super();
		this.session = session;
		this.osgiService = osgiService;
		this.plugin = plugin;
		this.settingsService = settingsService;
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
	
}
