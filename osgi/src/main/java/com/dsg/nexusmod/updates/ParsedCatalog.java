package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.List;

record ParsedCatalog(
        int schemaVersion,
        Instant updatedAt,
        List<CatalogEntry> entries) {

    ParsedCatalog {
        entries = entries == null ? List.of() : List.copyOf(entries);
    }
}
