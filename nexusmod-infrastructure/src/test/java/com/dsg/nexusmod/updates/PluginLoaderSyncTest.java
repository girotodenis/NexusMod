package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginLoader;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;

class PluginLoaderSyncTest {

    private static final String PLUGIN_ID = PluginJarFixture.DEFAULT_PLUGIN_ID;
    private static final String HOMEPAGE = PluginJarFixture.DEFAULT_HOMEPAGE;

    @TempDir
    Path tempDir;

    private Path appHome;
    private Pf4jOSGiAdapter adapter;
    private PluginUpdatePaths paths;
    private PluginBackupStore backupStore;
    private PluginOperationLock lock;
    private RecordingListener listener;
    private PluginLoader loader;
    private PluginInstaller installer;

    @BeforeEach
    void setUp() throws IOException {
        appHome = tempDir.resolve("app");
        Files.createDirectories(appHome.resolve("plugins"));
        Files.createDirectories(appHome.resolve("staging"));
        HostEnvironment hostEnvironment = new HostEnvironment(appHome, appHome.resolve("plugins"),
                appHome.resolve("staging"));
        adapter = new Pf4jOSGiAdapter(new InMemorySettingsService(), hostEnvironment);
        paths = new PluginUpdatePaths(appHome);
        backupStore = new PluginBackupStore(paths);
        lock = new PluginOperationLock();
        listener = new RecordingListener();
        loader = new PluginLoader(adapter, listener, lock);
        installer = new PluginInstaller(adapter, backupStore, lock, paths,
                new PluginArtifactValidator(), PluginUiHooks.NOOP, loader);
    }

    @AfterEach
    void tearDown() {
        if (loader != null) {
            loader.stop();
        }
    }

    @Test
    void updateWithDifferentJarNameIsNotUninstalledByWatcher() throws Exception {
        PluginJarFixture.writeInstallableJar(paths.pluginsDir(), "plugin-teste-1.0.0.jar",
                PLUGIN_ID, "1.0.0", HOMEPAGE);
        loader.startMonitoring(paths.pluginsDir().toString());
        waitUntil(() -> {
            Plugin plugin = findBundle(PLUGIN_ID);
            return plugin != null && "1.0.0".equals(plugin.getVersao())
                    && "STARTED".equals(plugin.getState());
        }, Duration.ofSeconds(4));
        assertEquals(List.of(PLUGIN_ID), listener.installed);

        Path newJar = PluginJarFixture.writeInstallableJar(paths.cacheDir(), "plugin-teste-2.0.0.jar",
                PLUGIN_ID, "2.0.0", HOMEPAGE);
        UpdateResult result = installer.installUpdate(PLUGIN_ID, "2.0.0", newJar);
        assertEquals("2.0.0", result.newVersion());

        Thread.sleep(3500);

        Plugin installed = findBundle(PLUGIN_ID);
        assertNotNull(installed);
        assertEquals("2.0.0", installed.getVersao());
        assertEquals("STARTED", installed.getState());
        assertTrue(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar")));
        assertEquals(List.of(PLUGIN_ID), listener.installed);
        assertTrue(listener.removed.isEmpty(), "watcher não deveria remover a versão nova: " + listener.removed);
    }

    private Plugin findBundle(String pluginId) {
        return adapter.bundles().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    private static void waitUntil(Check check, Duration timeout) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (check.ok()) {
                return;
            }
            Thread.sleep(50);
        }
        assertTrue(check.ok(), "Condição não satisfeita dentro do timeout");
    }

    private interface Check {
        boolean ok();
    }

    private static final class RecordingListener implements PluginLoader.Listener {
        private final List<String> installed = new CopyOnWriteArrayList<>();
        private final List<String> removed = new CopyOnWriteArrayList<>();

        @Override
        public void onPluginInstalled(String pluginId) {
            installed.add(pluginId);
        }

        @Override
        public void onPluginRemoved(String pluginId) {
            removed.add(pluginId);
        }
    }
}
