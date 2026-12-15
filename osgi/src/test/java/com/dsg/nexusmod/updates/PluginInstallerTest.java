package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.ui.SettingsService;

class PluginInstallerTest {

    private static final String PLUGIN_ID = PluginJarFixture.DEFAULT_PLUGIN_ID;
    private static final String HOMEPAGE = PluginJarFixture.DEFAULT_HOMEPAGE;

    @TempDir
    Path tempDir;

    private Path appHome;
    private HostEnvironment hostEnvironment;
    private InMemorySettingsService settings;
    private Pf4jOSGiAdapter adapter;
    private PluginUpdatePaths paths;
    private PluginBackupStore backupStore;
    private PluginOperationLock lock;
    private RecordingHooks hooks;
    private RecordingWatcherSync watcherSync;
    private PluginInstaller installer;

    @BeforeEach
    void setUp() throws IOException {
        appHome = tempDir.resolve("app");
        Files.createDirectories(appHome.resolve("plugins"));
        Files.createDirectories(appHome.resolve("staging"));
        hostEnvironment = new HostEnvironment(appHome, appHome.resolve("plugins"), appHome.resolve("staging"));
        settings = new InMemorySettingsService();
        adapter = new Pf4jOSGiAdapter(settings, hostEnvironment);
        paths = new PluginUpdatePaths(appHome);
        backupStore = new PluginBackupStore(paths);
        lock = new PluginOperationLock();
        hooks = new RecordingHooks();
        watcherSync = new RecordingWatcherSync();
        installer = new PluginInstaller(adapter, backupStore, lock, paths,
                new PluginArtifactValidator(), hooks, watcherSync);
    }

    @Test
    void installsNewPluginFromValidatedJarAndRejectsDuplicate() throws IOException {
        Path candidate = writeCandidateJar("1.0.0");

        UpdateResult result = installer.installNew(PLUGIN_ID, "1.0.0", candidate);

        assertEquals(PLUGIN_ID, result.pluginId());
        assertNull(result.previousVersion());
        assertEquals("1.0.0", result.newVersion());
        assertTrue(result.wasStarted());
        assertTrue(result.rollbackVersions().isEmpty());
        Path targetJar = paths.pluginsDir().resolve("plugin-teste-1.0.0.jar");
        assertTrue(Files.exists(targetJar));
        assertFalse(Files.exists(candidate));
        assertLoadedState(adapter, "1.0.0", "STARTED");
        assertEquals(HOMEPAGE, findAvailable(adapter, PLUGIN_ID).getHomepage());
        assertTrue(backupStore.versions(PLUGIN_ID).isEmpty());
        assertEquals(List.of("before:" + PLUGIN_ID, "after:" + PLUGIN_ID), hooks.events);
        assertEquals(List.of(PLUGIN_ID + ":" + targetJar), watcherSync.installed);

        PluginUpdateException duplicate = assertThrows(PluginUpdateException.class,
                () -> installer.installNew(PLUGIN_ID, "1.0.0", writeCandidateJar("1.0.0")));
        assertEquals(PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE, duplicate.getErrorCode());
    }

    @Test
    void compensatesFailureWhileInstallingNewPlugin() throws IOException {
        FailingInstallAdapter failingAdapter = new FailingInstallAdapter(settings, hostEnvironment);
        PluginInstaller failingInstaller = new PluginInstaller(failingAdapter, backupStore, lock, paths,
                new PluginArtifactValidator(), hooks, watcherSync);
        Path candidate = writeCandidateJar("2.0.0");

        PluginUpdateException error = assertThrows(PluginUpdateException.class,
                () -> failingInstaller.installNew(PLUGIN_ID, "2.0.0", candidate));

        assertEquals(PluginUpdateErrorCode.INSTALL_FAILED, error.getErrorCode());
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertTrue(failingAdapter.bundles().isEmpty());
        assertTrue(watcherSync.installed.isEmpty());
        assertEquals(List.of("before:" + PLUGIN_ID, "after:" + PLUGIN_ID), hooks.events);
    }

    @Test
    void updatesActivePluginPreservingStateAndBackingUpPreviousVersion() throws IOException {
        Path oldJar = installInitialVersion("1.0.0");
        Path newJar = writeCandidateJar("2.0.0");

        UpdateResult result = installer.installUpdate(PLUGIN_ID, "2.0.0", newJar);

        assertEquals(PLUGIN_ID, result.pluginId());
        assertEquals("1.0.0", result.previousVersion());
        assertEquals("2.0.0", result.newVersion());
        assertTrue(result.wasStarted());
        assertTrue(result.rollbackVersions().contains("1.0.0"));

        Path targetJar = paths.pluginsDir().resolve("plugin-teste-2.0.0.jar");
        assertTrue(Files.exists(targetJar));
        assertFalse(Files.exists(oldJar));
        assertFalse(Files.exists(newJar));
        assertLoadedState(adapter, "2.0.0", "STARTED");
        assertTrue(backupStore.find(PLUGIN_ID, "1.0.0").isPresent());

        assertEquals(List.of("before:" + PLUGIN_ID, "after:" + PLUGIN_ID), hooks.events);
        assertEquals(List.of(PLUGIN_ID + ":" + targetJar), watcherSync.installed);
        assertEquals(HOMEPAGE, findBundle(adapter, PLUGIN_ID).getHomepage());
        assertEquals(HOMEPAGE, findAvailable(adapter, PLUGIN_ID).getHomepage());
        assertFalse(Files.exists(PluginUpdateRecovery.markerPath(paths, PLUGIN_ID)));
    }

    @Test
    void updatesDisabledPluginWithoutStartingAndPreservesMarker() throws IOException {
        installInitialVersion("1.0.0");
        adapter.disablePlugin(PLUGIN_ID);
        assertTrue(adapter.isPluginDisabled(PLUGIN_ID));

        Path newJar = writeCandidateJar("2.0.0");
        UpdateResult result = installer.installUpdate(PLUGIN_ID, "2.0.0", newJar);

        assertFalse(result.wasStarted());
        assertTrue(adapter.isPluginDisabled(PLUGIN_ID));
        Plugin available = findAvailable(adapter, PLUGIN_ID);
        assertNotNull(available);
        assertEquals("2.0.0", available.getVersao());
        assertNotEqualsState("STARTED", available.getState());
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar")));
        assertTrue(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertTrue(backupStore.find(PLUGIN_ID, "1.0.0").isPresent());
    }

    @Test
    void compensatesFailureAfterBackupRestoringPreviousVersion() throws IOException {
        FailingInstallAdapter failingAdapter = new FailingInstallAdapter(settings, hostEnvironment);
        PluginInstaller failingInstaller = new PluginInstaller(failingAdapter, backupStore, lock, paths,
                new PluginArtifactValidator(), hooks, watcherSync);
        Path oldJar = PluginJarFixture.writeInstallableJar(paths.pluginsDir(), "plugin-teste-1.0.0.jar",
                PLUGIN_ID, "1.0.0", HOMEPAGE);
        assertTrue(failingAdapter.install(oldJar).success());

        Path newJar = writeCandidateJar("2.0.0");
        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> failingInstaller.installUpdate(PLUGIN_ID, "2.0.0", newJar));

        assertEquals(PluginUpdateErrorCode.INSTALL_FAILED, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("versão anterior restaurada"));
        assertLoadedState(failingAdapter, "1.0.0", "STARTED");
        assertTrue(Files.exists(oldJar));
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertTrue(backupStore.find(PLUGIN_ID, "1.0.0").isPresent());
        assertFalse(Files.exists(PluginUpdateRecovery.markerPath(paths, PLUGIN_ID)));
        assertEquals(oldJar, watcherSync.lastInstalledPath());
    }

    @Test
    void rejectsInvalidTargetJarWithoutTouchingInstalledPlugin() throws IOException {
        Path oldJar = installInitialVersion("1.0.0");
        Path wrongIdJar = PluginJarFixture.writeInstallableJar(paths.cacheDir(), "outro.jar",
                "outro-plugin", "2.0.0", HOMEPAGE);

        PluginUpdateException invalid = assertThrows(PluginUpdateException.class,
                () -> installer.installUpdate(PLUGIN_ID, "2.0.0", wrongIdJar));

        assertEquals(PluginUpdateErrorCode.INVALID_ARTIFACT, invalid.getErrorCode());
        assertLoadedState(adapter, "1.0.0", "STARTED");
        assertTrue(Files.exists(oldJar));
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertTrue(Files.exists(wrongIdJar));
        assertTrue(backupStore.find(PLUGIN_ID, "1.0.0").isEmpty());
        assertTrue(hooks.events.isEmpty());
    }

    @Test
    void rollbackRestoresPreviousVersionAndIsReversible() throws IOException {
        installInitialVersion("1.0.0");
        installer.installUpdate(PLUGIN_ID, "2.0.0", writeCandidateJar("2.0.0"));

        UpdateResult rollback = installer.rollback(PLUGIN_ID, "1.0.0");

        assertEquals("2.0.0", rollback.previousVersion());
        assertEquals("1.0.0", rollback.newVersion());
        assertTrue(rollback.wasStarted());
        assertTrue(rollback.rollbackVersions().contains("2.0.0"));
        assertTrue(rollback.rollbackVersions().contains("1.0.0"));
        assertLoadedState(adapter, "1.0.0", "STARTED");
        assertTrue(Files.exists(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar")));
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertTrue(backupStore.find(PLUGIN_ID, "2.0.0").isPresent());
        assertTrue(backupStore.find(PLUGIN_ID, "1.0.0").isPresent());

        UpdateResult redo = installer.rollback(PLUGIN_ID, "2.0.0");

        assertEquals("1.0.0", redo.previousVersion());
        assertEquals("2.0.0", redo.newVersion());
        assertLoadedState(adapter, "2.0.0", "STARTED");
        assertTrue(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar")));
        assertTrue(backupStore.find(PLUGIN_ID, "1.0.0").isPresent());
    }

    @Test
    void rejectsMissingPluginVersionAndInvalidRollbackTarget() throws IOException {
        installInitialVersion("1.0.0");

        PluginUpdateException sameVersion = assertThrows(PluginUpdateException.class,
                () -> installer.installUpdate(PLUGIN_ID, "1.0.0", writeCandidateJar("1.0.0")));
        assertEquals(PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE, sameVersion.getErrorCode());

        PluginUpdateException missingVersion = assertThrows(PluginUpdateException.class,
                () -> installer.rollback(PLUGIN_ID, "9.9.9"));
        assertEquals(PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE, missingVersion.getErrorCode());

        Path candidate = writeCandidateJar("2.0.0");
        PluginUpdateException missingPlugin = assertThrows(PluginUpdateException.class,
                () -> installer.installUpdate("plugin-inexistente", "2.0.0", candidate));
        assertEquals(PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE, missingPlugin.getErrorCode());

        PluginUpdateException missingRollback = assertThrows(PluginUpdateException.class,
                () -> installer.rollback("plugin-inexistente", "1.0.0"));
        assertEquals(PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE, missingRollback.getErrorCode());
        assertLoadedState(adapter, "1.0.0", "STARTED");
    }

    private Path installInitialVersion(String version) throws IOException {
        Path jar = PluginJarFixture.writeInstallableJar(paths.pluginsDir(),
                "plugin-teste-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
        assertTrue(adapter.install(jar).success());
        assertLoadedState(adapter, version, "STARTED");
        return jar;
    }

    private Path writeCandidateJar(String version) throws IOException {
        return PluginJarFixture.writeInstallableJar(paths.cacheDir(),
                "plugin-teste-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
    }

    private static Plugin findBundle(OSGiFramework framework, String pluginId) {
        return framework.bundles().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    private static Plugin findAvailable(OSGiFramework framework, String pluginId) {
        return framework.availablePlugins().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    private static void assertLoadedState(OSGiFramework framework, String version, String state) {
        Plugin found = findBundle(framework, PLUGIN_ID);
        assertNotNull(found, "Plugin deveria estar carregado");
        assertEquals(version, found.getVersao());
        assertEquals(state, found.getState());
    }

    private static void assertNotEqualsState(String unexpected, String actual) {
        assertFalse(unexpected.equalsIgnoreCase(actual),
                "Estado não deveria ser " + unexpected + " (atual: " + actual + ")");
    }

    private static final class FailingInstallAdapter extends Pf4jOSGiAdapter {
        FailingInstallAdapter(SettingsService settingsService, HostEnvironment hostEnvironment) {
            super(settingsService, hostEnvironment);
        }

        @Override
        public String installBundle(String directoryPath, boolean started) {
            if (directoryPath != null && directoryPath.contains("plugin-teste-2.0.0.jar")) {
                throw new IllegalStateException("falha simulada na instalação");
            }
            return super.installBundle(directoryPath, started);
        }
    }

    private static final class RecordingHooks implements PluginUiHooks {
        private final List<String> events = new ArrayList<>();

        @Override
        public void beforeReplace(String pluginId) {
            events.add("before:" + pluginId);
        }

        @Override
        public void afterReplace(String pluginId) {
            events.add("after:" + pluginId);
        }
    }

    private static final class RecordingWatcherSync implements PluginWatcherSync {
        private final List<String> installed = new ArrayList<>();
        private final List<String> removed = new ArrayList<>();

        @Override
        public void onExternalInstall(String pluginId, Path jar) {
            installed.add(pluginId + ":" + jar);
        }

        @Override
        public void onExternalRemove(String pluginId, Path jar) {
            removed.add(pluginId + ":" + jar);
        }

        Path lastInstalledPath() {
            if (installed.isEmpty()) {
                return null;
            }
            String entry = installed.get(installed.size() - 1);
            return Path.of(entry.substring(entry.indexOf(':') + 1));
        }
    }
}
