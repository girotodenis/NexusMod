package com.dsg.nexusmod.updates;

import java.util.Objects;

public record CatalogFetchResult(PluginCatalog catalog, boolean notModified) {

    public CatalogFetchResult {
        Objects.requireNonNull(catalog, "catalog");
    }
}
