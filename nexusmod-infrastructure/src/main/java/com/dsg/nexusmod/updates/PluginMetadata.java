package com.dsg.nexusmod.updates;

import java.time.Instant;

record PluginMetadata(
        String pluginId,
        String version,
        String minAppVersion,
        String downloadUrl,
        String sha256,
        long sizeBytes,
        String notes,
        Instant publishedAt) {

    PluginRelease toRelease(CatalogEntry entry) {
        return new PluginRelease(
                entry.pluginId(),
                version,
                minAppVersion,
                entry.pageUrl(),
                downloadUrl,
                sha256,
                sizeBytes,
                notes,
                publishedAt,
                entry.name(),
                entry.description());
    }
}
