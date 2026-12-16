package com.dsg.nexusmod.osgi;

import java.nio.file.Path;

/**
 * Resultado observável de uma tentativa de build de um plugin no workspace.
 */
public record PluginBuildResult(
		boolean success,
		Path jarPath,
		int exitCode,
		String output,
		PluginBuildErrorCode errorCode,
		String message) {

	public PluginBuildResult {
		output = output == null ? "" : output;
		message = message == null ? "" : message;
	}

	public static PluginBuildResult success(Path jarPath, int exitCode, String output) {
		return new PluginBuildResult(true, jarPath, exitCode, output, null, "");
	}

	public static PluginBuildResult failure(PluginBuildErrorCode errorCode, int exitCode, String output,
			String message) {
		return new PluginBuildResult(false, null, exitCode, output,
				errorCode == null ? PluginBuildErrorCode.UNKNOWN : errorCode,
				message);
	}
}
