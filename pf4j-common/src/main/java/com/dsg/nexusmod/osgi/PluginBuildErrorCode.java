package com.dsg.nexusmod.osgi;

/**
 * Códigos de erro produzidos pelo build de um workspace de plugin.
 */
public enum PluginBuildErrorCode {
	INVALID_PLUGIN_ID,
	INVALID_PATH,
	WORKSPACE_NOT_FOUND,
	IO_ERROR,
	BUILD_TOOL_UNAVAILABLE,
	BUILD_TIMEOUT,
	BUILD_FAILED,
	JAR_NOT_FOUND,
	INVALID_ARTIFACT,
	INSPECTION_FAILED,
	COMMAND_NOT_ALLOWED,
	UNKNOWN
}
