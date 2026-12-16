package com.dsg.nexusmod.updates;

import java.time.Instant;

public record PluginRelease(
        String pluginId,
        String version,
        String minAppVersion,
        String pageUrl,
        String downloadUrl,
        String sha256,
        long sizeBytes,
        String notes,
        Instant publishedAt,
        String name,
        String description) {

    public PluginRelease(
            String pluginId,
            String version,
            String minAppVersion,
            String pageUrl,
            String downloadUrl,
            String sha256,
            long sizeBytes,
            String notes,
            Instant publishedAt) {
        this(pluginId, version, minAppVersion, pageUrl, downloadUrl, sha256, sizeBytes, notes, publishedAt,
                pluginId, "");
    }

    public PluginRelease {
        name = name == null || name.isBlank() ? pluginId : name.trim();
        description = description == null ? "" : description.trim();
    }
}
