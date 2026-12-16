package com.dsg.nexusmod.osgi;

/**
 * Resultado observável de uma tentativa de desinstalação de plugin.
 */
public record PluginUninstallResult(
		boolean success,
		String pluginId,
		PluginInstallErrorCode errorCode,
		String message,
		Throwable cause) {

	public static PluginUninstallResult success(String pluginId) {
		return new PluginUninstallResult(true, pluginId, null, null, null);
	}

	public static PluginUninstallResult failure(String pluginId, PluginInstallErrorCode errorCode, String message,
			Throwable cause) {
		return new PluginUninstallResult(false, pluginId,
				errorCode == null ? PluginInstallErrorCode.UNKNOWN : errorCode,
				message == null ? "" : message, cause);
	}
}
