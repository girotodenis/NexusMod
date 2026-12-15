package com.dsg.nexusmod.updates;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public interface PluginUpdateService extends AutoCloseable {

    String defaultCatalogUrl();

    String getCatalogUrl();

    void setCatalogUrl(String url);

    void start();

    CompletableFuture<Void> checkForUpdates(boolean manual);

    PluginUpdateStatus statusOf(String pluginId);

    Map<String, PluginUpdateStatus> statuses();

    void addListener(Consumer<PluginUpdateStatus> listener);

    void removeListener(Consumer<PluginUpdateStatus> listener);

    CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress);

    CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress);

    CompletableFuture<Void> rollback(String pluginId, String targetVersion);

    List<String> rollbackVersions(String pluginId);

    @Override
    void close();
}
