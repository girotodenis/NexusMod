package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PluginUpdateRecoveryTest {

    private static final String PLUGIN_ID = PluginJarFixture.DEFAULT_PLUGIN_ID;
    private static final String HOMEPAGE = PluginJarFixture.DEFAULT_HOMEPAGE;

    @TempDir
    Path tempDir;

    private PluginUpdatePaths paths;
    private PluginBackupStore backupStore;
    private PluginArtifactValidator validator;

    @BeforeEach
    void setUp() {
        paths = new PluginUpdatePaths(tempDir.resolve("app"));
        backupStore = new PluginBackupStore(paths);
        validator = new PluginArtifactValidator();
    }

    @Test
    void completedTransactionOnlyCleansMarkerAndStagingKeepingTargetVersion() throws IOException {
        Path target = PluginJarFixture.writeInstallableJar(paths.pluginsDir(),
                "plugin-teste-2.0.0.jar", PLUGIN_ID, "2.0.0", HOMEPAGE);
        Path staged = paths.cacheDir().resolve("plugin-teste-2.0.0.jar");
        Files.createDirectories(paths.cacheDir());
        Files.write(staged, new byte[] { 1, 2, 3 });
        Path part = paths.cacheDir().resolve("plugin-teste-2.0.0.jar.part");
        Files.write(part, new byte[] { 4, 5, 6 });

        PluginUpdateRecovery.writeMarker(paths, PLUGIN_ID, "1.0.0", "2.0.0", staged, "replacing");

        List<PluginUpdateRecovery.RecoveryReport> reports = PluginUpdateRecovery.recover(
                paths, backupStore, validator);

        assertEquals(1, reports.size());
        assertEquals(PluginUpdateRecovery.RecoveryAction.COMPLETED, reports.get(0).action());
        assertTrue(Files.isRegularFile(target));
        assertFalse(Files.exists(PluginUpdateRecovery.markerPath(paths, PLUGIN_ID)));
        assertFalse(Files.exists(staged));
        assertFalse(Files.exists(part));
        assertTrue(backupStore.versions(PLUGIN_ID).isEmpty());
    }

    @Test
    void incompleteTransactionRestoresPreviousVersionAndRemovesStaging() throws IOException {
        BackupInfo backup = createBackup("1.0.0");
        Path corruptedTarget = paths.pluginsDir().resolve("plugin-teste-2.0.0.jar");
        Files.createDirectories(paths.pluginsDir());
        Files.write(corruptedTarget, new byte[] { 9, 9, 9 });
        Path staged = paths.cacheDir().resolve("plugin-teste-2.0.0.jar");
        Files.write(staged, new byte[] { 7, 8, 9 });
        Path part = paths.cacheDir().resolve("plugin-teste-2.0.0.jar.part");
        Files.write(part, new byte[] { 1, 1 });

        PluginUpdateRecovery.writeMarker(paths, PLUGIN_ID, "1.0.0", "2.0.0", staged, "replacing");

        List<PluginUpdateRecovery.RecoveryReport> reports = PluginUpdateRecovery.recover(
                paths, backupStore, validator);

        assertEquals(1, reports.size());
        assertEquals(PluginUpdateRecovery.RecoveryAction.RESTORED, reports.get(0).action());
        assertEquals("1.0.0", reports.get(0).previousVersion());
        assertFalse(Files.exists(PluginUpdateRecovery.markerPath(paths, PLUGIN_ID)));
        assertFalse(Files.exists(corruptedTarget));
        assertFalse(Files.exists(staged));
        assertFalse(Files.exists(part));

        Path restored = paths.pluginsDir().resolve("plugin-teste-1.0.0.jar");
        assertTrue(Files.isRegularFile(restored));
        PluginArtifactMetadata metadata = validator.validateBackupJar(restored, backup);
        assertEquals("1.0.0", metadata.version());
    }

    @Test
    void preservesDisabledStateWhileRestoring() throws IOException {
        createBackup("1.0.0");
        InMemorySettingsService settings = new InMemorySettingsService();
        settings.set("system", "plugins.disabled", PLUGIN_ID);
        String before = settings.get("system", "plugins.disabled", "");

        PluginUpdateRecovery.writeMarker(paths, PLUGIN_ID, "1.0.0", "2.0.0", null, "replacing");
        List<PluginUpdateRecovery.RecoveryReport> reports = PluginUpdateRecovery.recover(
                paths, backupStore, validator);

        assertEquals(PluginUpdateRecovery.RecoveryAction.RESTORED, reports.get(0).action());
        assertEquals(before, settings.get("system", "plugins.disabled", ""));
        assertTrue(Files.isRegularFile(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar")));
    }

    @Test
    void corruptedBackupDoesNotBreakBootAndRemovesMarker() throws IOException {
        BackupInfo backup = createBackup("1.0.0");
        Files.write(backup.jarPath(), new byte[0]);
        Path part = paths.cacheDir().resolve("plugin-teste-2.0.0.jar.part");
        Files.write(part, new byte[] { 1 });

        PluginUpdateRecovery.writeMarker(paths, PLUGIN_ID, "1.0.0", "2.0.0", null, "replacing");
        List<PluginUpdateRecovery.RecoveryReport> reports = PluginUpdateRecovery.recover(
                paths, backupStore, validator);

        assertEquals(PluginUpdateRecovery.RecoveryAction.FAILED, reports.get(0).action());
        assertFalse(Files.exists(PluginUpdateRecovery.markerPath(paths, PLUGIN_ID)));
        assertFalse(Files.exists(part));
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar")));
    }

    @Test
    void malformedMarkerIsIgnoredWithoutThrowing() throws IOException {
        Path pluginDir = paths.backupsDir().resolve(PLUGIN_ID);
        Files.createDirectories(pluginDir);
        Path marker = pluginDir.resolve(PluginUpdateRecovery.MARKER_FILE);
        Files.writeString(marker, "pluginId=../escape\npreviousVersion=??\ntargetVersion=??\n");

        List<PluginUpdateRecovery.RecoveryReport> reports = PluginUpdateRecovery.recover(
                paths, backupStore, validator);

        assertEquals(1, reports.size());
        assertEquals(PluginUpdateRecovery.RecoveryAction.FAILED, reports.get(0).action());
        assertFalse(Files.exists(marker));
    }

    private BackupInfo createBackup(String version) throws IOException {
        Path source = PluginJarFixture.writeInstallableJar(tempDir.resolve("source"),
                "plugin-teste-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
        return backupStore.backup(source, PLUGIN_ID, version);
    }
}
