package com.dsg.nexusmod.workspace;

/**
 * Resultado bruto da execução de um comando de build.
 */
public record PluginBuildExecution(int exitCode, String output, boolean timedOut, boolean unavailable,
		String message) {

	public PluginBuildExecution {
		output = output == null ? "" : output;
		message = message == null ? "" : message;
	}

	public static PluginBuildExecution completed(int exitCode, String output) {
		return new PluginBuildExecution(exitCode, output, false, false, "");
	}

	public static PluginBuildExecution timedOut(String output, String message) {
		return new PluginBuildExecution(-1, output, true, false, message);
	}

	public static PluginBuildExecution unavailable(String output, String message) {
		return new PluginBuildExecution(-1, output, false, true, message);
	}
}
