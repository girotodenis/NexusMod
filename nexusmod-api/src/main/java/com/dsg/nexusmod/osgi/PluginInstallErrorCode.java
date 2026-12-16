package com.dsg.nexusmod.osgi;

/**
 * Códigos de erro produzidos pela inspeção, instalação e desinstalação de
 * plugins.
 */
public enum PluginInstallErrorCode {
	INVALID_PATH,
	INVALID_DESCRIPTOR,
	IO_ERROR,
	HOST_INCOMPATIBLE,
	DEPENDENCY_MISSING,
	DEPENDENCY_VERSION_MISMATCH,
	DUPLICATE_VERSION,
	PLUGIN_ALREADY_INSTALLED,
	LOAD_FAILED,
	START_FAILED,
	TIMEOUT,
	UNLOAD_FAILED,
	NOT_INSTALLED,
	UNINSTALL_FAILED,
	UNKNOWN
}
