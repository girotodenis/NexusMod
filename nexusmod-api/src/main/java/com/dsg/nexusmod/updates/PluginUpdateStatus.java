package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.List;

public record PluginUpdateStatus(
        String pluginId,
        String installedVersion,
        String latestVersion,
        boolean updateAvailable,
        boolean canRollback,
        List<String> rollbackVersions,
        PluginRelease release,
        Instant lastCheckedAt,
        String error) {

    public PluginUpdateStatus {
        rollbackVersions = rollbackVersions == null ? List.of() : List.copyOf(rollbackVersions);
    }
}
