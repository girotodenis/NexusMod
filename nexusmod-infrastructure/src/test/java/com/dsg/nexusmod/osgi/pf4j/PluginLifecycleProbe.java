package com.dsg.nexusmod.osgi.pf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Helper de teste que contabiliza fases de ciclo de vida de um plugin fictício
 * em {@link System#getProperties()} para atravessar o classloader isolado do
 * PF4J.
 */
public final class PluginLifecycleProbe {

	public static final String LOAD = "load";
	public static final String START = "start";
	public static final String STOP = "stop";
	public static final String DISPOSE = "dispose";

	private static final String PREFIX = "nexusmod.lifecycle.probe.";

	private PluginLifecycleProbe() {
	}

	public record Counts(int load, int start, int stop, int dispose) {
	}

	public static void record(String pluginId, String phase) {
		Properties props = System.getProperties();
		synchronized (props) {
			String key = key(pluginId, phase);
			int current = parse(props.getProperty(key));
			props.setProperty(key, String.valueOf(current + 1));
		}
	}

	public static int count(String pluginId, String phase) {
		Properties props = System.getProperties();
		synchronized (props) {
			return parse(props.getProperty(key(pluginId, phase)));
		}
	}

	public static Counts counts(String pluginId) {
		return new Counts(count(pluginId, LOAD), count(pluginId, START),
				count(pluginId, STOP), count(pluginId, DISPOSE));
	}

	public static void reset(String pluginId) {
		Properties props = System.getProperties();
		synchronized (props) {
			String prefix = key(pluginId, "");
			List<String> keys = new ArrayList<>();
			for (String name : props.stringPropertyNames()) {
				if (name.startsWith(prefix)) {
					keys.add(name);
				}
			}
			for (String name : keys) {
				props.remove(name);
			}
		}
	}

	public static void resetAll() {
		Properties props = System.getProperties();
		synchronized (props) {
			List<String> keys = new ArrayList<>();
			for (String name : props.stringPropertyNames()) {
				if (name.startsWith(PREFIX)) {
					keys.add(name);
				}
			}
			for (String name : keys) {
				props.remove(name);
			}
		}
	}

	private static String key(String pluginId, String phase) {
		return PREFIX + (pluginId == null ? "" : pluginId) + "." + phase;
	}

	private static int parse(String value) {
		if (value == null || value.isBlank()) {
			return 0;
		}
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			return 0;
		}
	}
}
