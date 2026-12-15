package com.dsg.nexusmod.updates;

/**
 * Metadados extraídos do descritor {@code plugin.properties} de um JAR.
 */
public record PluginArtifactMetadata(
        String pluginId,
        String version,
        String className,
        String homepage) {
}
