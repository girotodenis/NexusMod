package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.updates.PluginVersion;

/**
 * Metadados estáticos do aplicativo host.
 */
public final class AppInfo {

    public static final String DEFAULT_VERSION = "0.0.1";
    public static final String VERSION = resolveVersion();

    private AppInfo() {
    }

    private static String resolveVersion() {
        String configured = System.getProperty("app.version");
        if (configured == null || configured.isBlank()) {
            return DEFAULT_VERSION;
        }
        String trimmed = configured.trim();
        return PluginVersion.tryParse(trimmed).isPresent() ? trimmed : DEFAULT_VERSION;
    }
}
