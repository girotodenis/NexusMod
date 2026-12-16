package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Extension;

import com.dsg.nexusmod.osgi.CoreResourses;
import com.dsg.nexusmod.osgi.OsgiPlugin;

@Extension
public class LegacyOsgiPluginFixture implements OsgiPlugin {

	@Override
	@SuppressWarnings("deprecation")
	public void load(CoreResourses resourses) {
		System.setProperty("nexusmod.legacy.load", "true");
		if (resourses != null && resourses.events() != null) {
			System.setProperty("nexusmod.legacy.events", "true");
		}
	}

	@Override
	public void stop() {
		increment("nexusmod.legacy.stop");
	}

	@Override
	public void dispose() {
		increment("nexusmod.legacy.dispose");
	}

	private static void increment(String key) {
		int current = Integer.getInteger(key, 0);
		System.setProperty(key, String.valueOf(current + 1));
	}
}
