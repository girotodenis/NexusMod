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

class PluginUpdateMaintenanceTest {

    private static final String PLUGIN_ID = PluginJarFixture.DEFAULT_PLUGIN_ID;
    private static final String HOMEPAGE = PluginJarFixture.DEFAULT_HOMEPAGE;

    @TempDir
    Path tempDir;

    private PluginUpdatePaths paths;
    private PluginBackupStore backupStore;
    private PluginArtifactValidator validator;
    private PluginUpdateMaintenance maintenance;

    @BeforeEach
    void setUp() {
        paths = new PluginUpdatePaths(tempDir.resolve("app"));
        backupStore = new PluginBackupStore(paths);
        validator = new PluginArtifactValidator();
        maintenance = new PluginUpdateMaintenance(paths, backupStore, validator);
    }

    @Test
    void cleanupCacheRemovesPartialAndTemporaryFilesKeepingFinishedJars() throws IOException {
        Files.createDirectories(paths.cacheDir());
        Path part = Files.write(paths.cacheDir().resolve("plugin-teste-2.0.0.jar.part"), new byte[] { 1 });
        Path tmp = Files.write(paths.cacheDir().resolve("tmp-file.tmp"), new byte[] { 1 });
        Path hiddenTmp = Files.write(paths.cacheDir().resolve(".tmp-123"), new byte[] { 1 });
        Path download = Files.write(paths.cacheDir().resolve(".download-abc"), new byte[] { 1 });
        Path finished = Files.write(paths.cacheDir().resolve("plugin-teste-2.0.0.jar"), new byte[] { 2 });

        int removed = maintenance.cleanupCache();

        assertEquals(4, removed);
        assertFalse(Files.exists(part));
        assertFalse(Files.exists(tmp));
        assertFalse(Files.exists(hiddenTmp));
        assertFalse(Files.exists(download));
        assertTrue(Files.exists(finished));
    }

    @Test
    void cleanupBackupsAppliesKeepLimit() throws IOException {
        for (String version : List.of("1.0.0", "1.1.0", "1.2.0", "2.0.0")) {
            createBackup(version);
        }

        maintenance.cleanupBackups(2);

        assertEquals(List.of("2.0.0", "1.2.0"), backupStore.versions(PLUGIN_ID));
        assertFalse(Files.exists(paths.backupVersionDir(PLUGIN_ID, "1.0.0")));
        assertFalse(Files.exists(paths.backupVersionDir(PLUGIN_ID, "1.1.0")));
        assertTrue(Files.exists(paths.backupVersionDir(PLUGIN_ID, "2.0.0")));
    }

    @Test
    void cleanupBackupsRemovesCorruptedBackupsAndInvalidDirectories() throws IOException {
        BackupInfo valid = createBackup("1.0.0");
        BackupInfo corrupted = createBackup("1.1.0");
        Files.write(corrupted.jarPath(), new byte[0]);
        Path invalidDir = paths.backupsDir().resolve(PLUGIN_ID).resolve("not-a-version");
        Files.createDirectories(invalidDir);
        Files.writeString(invalidDir.resolve("lixo.txt"), "x");
        Path strayTemp = paths.backupsDir().resolve(PLUGIN_ID).resolve(".metadata-123.tmp");
        Files.writeString(strayTemp, "x");

        int removed = maintenance.cleanupBackups(5);

        assertEquals(1, removed);
        assertEquals(List.of("1.0.0"), backupStore.versions(PLUGIN_ID));
        assertTrue(Files.exists(valid.jarPath()));
        assertFalse(Files.exists(corrupted.jarPath()));
        assertFalse(Files.exists(invalidDir));
        assertFalse(Files.exists(strayTemp));
    }

    @Test
    void runCleansCacheAndBackupsInSingleCall() throws IOException {
        createBackup("1.0.0");
        createBackup("1.1.0");
        Files.createDirectories(paths.cacheDir());
        Path part = Files.write(paths.cacheDir().resolve("plugin-teste-2.0.0.jar.part"), new byte[] { 1 });

        maintenance.run(1);

        assertFalse(Files.exists(part));
        assertEquals(List.of("1.1.0"), backupStore.versions(PLUGIN_ID));
    }

    private BackupInfo createBackup(String version) throws IOException {
        Path source = PluginJarFixture.writeInstallableJar(tempDir.resolve("source"),
                "plugin-teste-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
        return backupStore.backup(source, PLUGIN_ID, version);
    }
}
