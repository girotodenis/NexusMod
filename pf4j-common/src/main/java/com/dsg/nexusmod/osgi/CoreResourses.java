package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.DisabledPluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateService;

/**
 * Service locator legado.
 *
 * @deprecated use {@link PluginServices}, injetado via
 *             {@link OsgiPlugin#configure(PluginServices)}.
 */
@Deprecated
public class CoreResourses implements PluginServices {

	private static final PluginUpdateService DISABLED_UPDATES = new DisabledPluginUpdateService();

	private final Session session;
	private final OSGiFramework osgiService;
	private final Plugin plugin;
	private final SettingsService settingsService;
	private final PluginInstallService pluginInstallService;
	private final HostEnvironment hostEnvironment;
	private final EventBus eventBus;
	private final PluginUpdateService updates;
	private PluginScope scope;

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
		this(session, osgiService, plugin, settingsService, pluginInstallService, hostEnvironment, eventBus, null, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment, EventBus eventBus,
			PluginUpdateService updates, PluginScope scope) {
		this.session = session;
		this.osgiService = osgiService;
		this.plugin = plugin;
		this.settingsService = settingsService;
		this.pluginInstallService = pluginInstallService;
		this.hostEnvironment = hostEnvironment;
		this.eventBus = eventBus;
		this.updates = updates != null ? updates : DISABLED_UPDATES;
		this.scope = scope;
	}

	public Session getSession() {
		return session;
	}

	@Override
	@Deprecated
	public Session session() {
		return session;
	}

	public OSGiFramework getOsgiService() {
		return osgiService;
	}

	public Plugin getPlugin() {
		return plugin;
	}

	public SettingsService getSettingsService() {
		return settingsService;
	}

	@Override
	public SettingsService settings() {
		return settingsService;
	}

	public PluginInstallService getPluginInstallService() {
		return pluginInstallService;
	}

	@Override
	public PluginInstallService install() {
		return pluginInstallService;
	}

	public HostEnvironment getHostEnvironment() {
		return hostEnvironment;
	}

	@Override
	public HostEnvironment environment() {
		return hostEnvironment;
	}

	public EventBus getEventBus() {
		return eventBus;
	}

	@Override
	public EventBus events() {
		return eventBus;
	}

	@Override
	public PluginUpdateService updates() {
		return updates;
	}

	@Override
	public PluginScope scope() {
		if (scope == null) {
			scope = new SimplePluginScope(plugin == null ? null : plugin.getPluginId());
		}
		return scope;
	}
}
