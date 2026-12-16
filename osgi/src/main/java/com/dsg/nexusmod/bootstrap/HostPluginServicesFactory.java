package com.dsg.nexusmod.bootstrap;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.osgi.CoreResourses;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginScope;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginServicesProvider;
import com.dsg.nexusmod.osgi.Session;
import com.dsg.nexusmod.osgi.SimplePluginScope;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.updates.DisabledPluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateService;

/**
 * Monta e injeta os serviços do host por plugin, mantendo o escopo
 * {@link PluginScope} até o unload.
 */
public class HostPluginServicesFactory implements PluginServicesProvider {

	private final Map<String, SimplePluginScope> scopes = new ConcurrentHashMap<>();

	private Session session;
	private OSGiFramework osgiFramework;
	private SettingsService settingsService;
	private PluginInstallService pluginInstallService;
	private HostEnvironment hostEnvironment = HostEnvironment.resolve();
	private EventBus eventBus;
	private volatile PluginUpdateService pluginUpdateService = new DisabledPluginUpdateService();

	public void configure(Session session, OSGiFramework osgiFramework, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment, EventBus eventBus) {
		this.session = session;
		this.osgiFramework = osgiFramework;
		this.settingsService = settingsService;
		this.pluginInstallService = pluginInstallService;
		this.hostEnvironment = hostEnvironment;
		this.eventBus = eventBus;
	}

	public void setPluginUpdateService(PluginUpdateService pluginUpdateService) {
		this.pluginUpdateService = pluginUpdateService != null ? pluginUpdateService : new DisabledPluginUpdateService();
	}

	@Override
	public PluginServices servicesFor(Plugin plugin) {
		String pluginId = plugin == null || plugin.getPluginId() == null ? "" : plugin.getPluginId();
		SimplePluginScope scope = scopes.compute(pluginId, (id, existing) -> {
			if (existing != null && !existing.session().isClosed()) {
				return existing;
			}
			return new SimplePluginScope(id);
		});
		return new ServicesView(scope);
	}

	@Override
	public CoreResourses legacyFor(Plugin plugin) {
		PluginServices services = servicesFor(plugin);
		return new CoreResourses(services.session(), osgiFramework, plugin, services.settings(), services.install(),
				services.environment(), services.events(), services.updates(), services.scope());
	}

	@Override
	public void release(String pluginId) {
		if (pluginId == null) {
			return;
		}
		SimplePluginScope scope = scopes.remove(pluginId);
		if (scope != null) {
			scope.close();
		}
	}

	private final class ServicesView implements PluginServices {

		private final PluginScope scope;

		private ServicesView(PluginScope scope) {
			this.scope = scope;
		}

		@Override
		public SettingsService settings() {
			return settingsService;
		}

		@Override
		public PluginInstallService install() {
			return pluginInstallService;
		}

		@Override
		public HostEnvironment environment() {
			return hostEnvironment;
		}

		@Override
		public EventBus events() {
			return eventBus;
		}

		@Override
		public PluginUpdateService updates() {
			return pluginUpdateService;
		}

		@Override
		public PluginScope scope() {
			return scope;
		}

		@Override
		@Deprecated
		public Session session() {
			return session;
		}
	}
}
