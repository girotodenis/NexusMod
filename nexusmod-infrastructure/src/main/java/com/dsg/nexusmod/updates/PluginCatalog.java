package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.List;

public record PluginCatalog(
        int schemaVersion,
        Instant updatedAt,
        List<PluginRelease> releases) {

    public PluginCatalog {
        releases = releases == null ? List.of() : List.copyOf(releases);
    }
}
