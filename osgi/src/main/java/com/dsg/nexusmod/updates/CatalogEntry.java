package com.dsg.nexusmod.updates;

import java.net.URI;

record CatalogEntry(
        String pluginId,
        String name,
        String description,
        String pageUrl,
        PluginRelease legacyRelease) {

    static CatalogEntry fromLegacyRelease(PluginRelease release) {
        return new CatalogEntry(
                release.pluginId(),
                release.name(),
                release.description(),
                release.pageUrl(),
                release);
    }

    boolean isLegacy() {
        return legacyRelease != null;
    }

    String metadataUrl() {
        return URI.create(pageUrl).resolve(PluginCatalogClient.METADATA_FILE_NAME).toString();
    }
}
