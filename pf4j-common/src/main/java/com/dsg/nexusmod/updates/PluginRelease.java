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
        Instant publishedAt) {
}
