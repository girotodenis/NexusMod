package com.dsg.nexusmod.osgi;

/**
 * Resultado de um self-test individual de plugin.
 */
public record PluginSelfTestResult(boolean success, String message) {

	public PluginSelfTestResult {
		message = message == null ? "" : message;
	}

	public static PluginSelfTestResult passed(String message) {
		return new PluginSelfTestResult(true, message);
	}

	public static PluginSelfTestResult failed(String message) {
		return new PluginSelfTestResult(false, message);
	}
}
