package com.dsg.nexusmod.osgi;

import java.nio.file.Path;

/**
 * Resultado observável de uma tentativa de instalação de plugin.
 */
public record PluginInstallResult(
		boolean success,
		String pluginId,
		String version,
		String state,
		Path jarPath,
		PluginInstallErrorCode errorCode,
		String message,
		Throwable cause,
		boolean rollbackAttempted,
		boolean rollbackSucceeded) {

	public static PluginInstallResult success(String pluginId, String version, String state, Path jarPath) {
		return new PluginInstallResult(true, pluginId, version, state, jarPath, null, null, null, false, false);
	}

	public static PluginInstallResult failure(Path jarPath, String pluginId, String version, String state,
			PluginInstallErrorCode errorCode, String message, Throwable cause) {
		return new PluginInstallResult(false, pluginId, version, state, jarPath,
				errorCode == null ? PluginInstallErrorCode.UNKNOWN : errorCode,
				message == null ? "" : message, cause, false, false);
	}

	public PluginInstallResult withRollback(boolean attempted, boolean succeeded) {
		return new PluginInstallResult(success, pluginId, version, state, jarPath, errorCode, message, cause,
				attempted, succeeded);
	}
}
