package com.dsg.nexusmod.updates;

import java.util.List;

/**
 * Metadados extraídos do descritor {@code plugin.properties} de um JAR.
 */
public record PluginArtifactMetadata(
        String pluginId,
        String version,
        String className,
        String homepage,
        List<Dependency> dependencies) {

    public PluginArtifactMetadata {
        dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
    }

    public PluginArtifactMetadata(String pluginId, String version, String className, String homepage) {
        this(pluginId, version, className, homepage, List.of());
    }

    public record Dependency(String pluginId, String versionSupport, boolean optional) {
    }
}
