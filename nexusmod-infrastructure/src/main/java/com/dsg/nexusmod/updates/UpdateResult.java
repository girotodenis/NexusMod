package com.dsg.nexusmod.updates;

import java.util.List;

/**
 * Resultado de uma troca transacional de versão de plugin.
 */
public record UpdateResult(
        String pluginId,
        String previousVersion,
        String newVersion,
        boolean wasStarted,
        List<String> rollbackVersions) {

    public UpdateResult {
        rollbackVersions = rollbackVersions == null ? List.of() : List.copyOf(rollbackVersions);
    }
}
