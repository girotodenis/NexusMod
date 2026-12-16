package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Plugin;
import org.pf4j.PluginWrapper;

public class LifecycleFixturePlugin extends Plugin {

	public static final String PLUGIN_ID = "lifecycle-demo";

	public LifecycleFixturePlugin(PluginWrapper wrapper) {
		super(wrapper);
		PluginLifecycleProbe.record(pluginId(wrapper), PluginLifecycleProbe.LOAD);
	}

	@Override
	public void start() {
		PluginLifecycleProbe.record(pluginId(getWrapper()), PluginLifecycleProbe.START);
	}

	@Override
	public void stop() {
		PluginLifecycleProbe.record(pluginId(getWrapper()), PluginLifecycleProbe.STOP);
	}

	private static String pluginId(PluginWrapper wrapper) {
		if (wrapper != null && wrapper.getPluginId() != null) {
			return wrapper.getPluginId();
		}
		return PLUGIN_ID;
	}
}
