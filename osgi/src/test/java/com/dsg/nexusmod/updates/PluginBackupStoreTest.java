package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PluginBackupStoreTest {

    @TempDir
    Path tempDir;

    private PluginUpdatePaths paths;
    private PluginBackupStore store;

    @BeforeEach
    void setUp() {
        paths = new PluginUpdatePaths(tempDir.resolve("home"));
        store = new PluginBackupStore(paths);
    }

    @Test
    void backupStoresJarAndMetadataAndSurvivesValidation() throws IOException {
        Path jar = PluginJarFixture.writeJar(paths.pluginsDir(), "plugin-teste-1.0.0.jar");
        String expectedHash = PluginArtifactValidator.sha256(jar);
        long expectedSize = Files.size(jar);

        BackupInfo info = store.backup(jar, PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0");

        assertEquals(PluginJarFixture.DEFAULT_PLUGIN_ID, info.pluginId());
        assertEquals("1.0.0", info.version());
        assertEquals("plugin-teste-1.0.0.jar", info.fileName());
        assertEquals("plugin-teste-1.0.0.jar", info.originalFileName());
        assertEquals(expectedHash, info.sha256());
        assertEquals(expectedSize, info.sizeBytes());
        assertNotNull(info.backedUpAt());
        assertTrue(Files.isRegularFile(info.jarPath()));
        assertTrue(info.jarPath().startsWith(paths.backupsDir()));
        assertFalse(info.jarPath().startsWith(paths.pluginsDir()));

        Path metadataPath = paths.backupVersionDir(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0")
                .resolve(PluginBackupStore.METADATA_FILE);
        Properties metadata = new Properties();
        try (InputStream in = Files.newInputStream(metadataPath)) {
            metadata.load(in);
        }
        assertEquals("1.0.0", metadata.getProperty("version"));
        assertEquals("plugin-teste-1.0.0.jar", metadata.getProperty("fileName"));
        assertEquals(expectedHash, metadata.getProperty("sha256"));
        assertEquals(Long.toString(expectedSize), metadata.getProperty("sizeBytes"));
        assertEquals(info.backedUpAt().toString(), metadata.getProperty("backedUpAt"));
        assertEquals("plugin-teste-1.0.0.jar", metadata.getProperty("originalFileName"));

        Optional<BackupInfo> found = store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0");
        assertTrue(found.isPresent());
        assertEquals(info.jarPath(), found.get().jarPath());

        PluginArtifactMetadata artifact = new PluginArtifactValidator().validateBackupJar(found.get().jarPath(), found.get());
        assertEquals(PluginJarFixture.DEFAULT_PLUGIN_ID, artifact.pluginId());
        assertEquals("1.0.0", artifact.version());
    }

    @Test
    void versionsAreSortedByDescendingSemVer() throws IOException {
        String[] versions = { "1.0.0", "1.2.0", "1.10.0", "2.0.0" };
        for (String version : versions) {
            Path jar = PluginJarFixture.writeJar(tempDir.resolve("src"),
                    "plugin-teste-" + version + ".jar",
                    PluginJarFixture.DEFAULT_PLUGIN_ID,
                    version,
                    PluginJarFixture.DEFAULT_CLASS,
                    PluginJarFixture.DEFAULT_HOMEPAGE,
                    true,
                    true);
            store.backup(jar, PluginJarFixture.DEFAULT_PLUGIN_ID, version);
        }

        assertEquals(List.of("2.0.0", "1.10.0", "1.2.0", "1.0.0"),
                store.versions(PluginJarFixture.DEFAULT_PLUGIN_ID));
        assertTrue(store.versions("plugin-inexistente").isEmpty());
    }

    @Test
    void pruneKeepsNewestVersionsAndDeletesOldOnes() throws IOException {
        for (String version : List.of("1.0.0", "1.1.0", "1.2.0", "2.0.0")) {
            Path jar = PluginJarFixture.writeJar(tempDir.resolve("src"),
                    "plugin-" + version + ".jar",
                    PluginJarFixture.DEFAULT_PLUGIN_ID,
                    version,
                    PluginJarFixture.DEFAULT_CLASS,
                    PluginJarFixture.DEFAULT_HOMEPAGE,
                    true,
                    true);
            store.backup(jar, PluginJarFixture.DEFAULT_PLUGIN_ID, version);
        }

        store.prune(PluginJarFixture.DEFAULT_PLUGIN_ID, 2);

        assertEquals(List.of("2.0.0", "1.2.0"), store.versions(PluginJarFixture.DEFAULT_PLUGIN_ID));
        assertTrue(store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0").isEmpty());
        assertTrue(store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.1.0").isEmpty());
        assertFalse(Files.exists(paths.backupVersionDir(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0")));
        assertTrue(store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "2.0.0").isPresent());
    }

    @Test
    void versionsAndFindIgnoreCorruptedEntries() throws IOException {
        for (String version : List.of("1.0.0", "1.1.0", "1.2.0")) {
            Path jar = PluginJarFixture.writeJar(tempDir.resolve("src"),
                    "plugin-" + version + ".jar",
                    PluginJarFixture.DEFAULT_PLUGIN_ID,
                    version,
                    PluginJarFixture.DEFAULT_CLASS,
                    PluginJarFixture.DEFAULT_HOMEPAGE,
                    true,
                    true);
            store.backup(jar, PluginJarFixture.DEFAULT_PLUGIN_ID, version);
        }

        Path corruptedJar = store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.1.0").orElseThrow().jarPath();
        byte[] corruptedBytes = new byte[(int) Files.size(corruptedJar)];
        Files.write(corruptedJar, corruptedBytes);

        Path missingMetadata = paths.backupVersionDir(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.2.0")
                .resolve(PluginBackupStore.METADATA_FILE);
        Files.delete(missingMetadata);

        assertEquals(List.of("1.0.0"), store.versions(PluginJarFixture.DEFAULT_PLUGIN_ID));
        assertTrue(store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.1.0").isEmpty());
        assertTrue(store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.2.0").isEmpty());
        assertTrue(store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0").isPresent());
    }

    @Test
    void findRejectsMetadataWithDivergentHash() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir.resolve("src"), "plugin-teste-1.0.0.jar");
        store.backup(jar, PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0");

        Path metadataPath = paths.backupVersionDir(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0")
                .resolve(PluginBackupStore.METADATA_FILE);
        Properties metadata = new Properties();
        try (InputStream in = Files.newInputStream(metadataPath)) {
            metadata.load(in);
        }
        metadata.setProperty(PluginBackupStore.KEY_SHA256, "0".repeat(64));
        try (OutputStream out = Files.newOutputStream(metadataPath)) {
            metadata.store(out, null);
        }

        assertTrue(store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0").isEmpty());
        assertTrue(store.versions(PluginJarFixture.DEFAULT_PLUGIN_ID).isEmpty());
    }

    @Test
    void deleteRemovesBackupSafely() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir.resolve("src"), "plugin-teste-1.0.0.jar");
        BackupInfo info = store.backup(jar, PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0");

        store.delete(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0");
        assertFalse(Files.exists(info.jarPath()));
        assertTrue(store.find(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0").isEmpty());
        assertTrue(store.versions(PluginJarFixture.DEFAULT_PLUGIN_ID).isEmpty());
        store.delete(PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0");
    }

    @Test
    void backupRejectsInvalidPluginIdAndVersion() throws IOException {
        Path jar = PluginJarFixture.writeJar(tempDir.resolve("src"), "plugin-teste-1.0.0.jar");

        for (String invalidId : List.of("", " ", "Plugin", "com plug", "../escape", "a/b", "..", ".", "plugin@1")) {
            PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                    () -> store.backup(jar, invalidId, "1.0.0"),
                    "id deveria ser inválido: " + invalidId);
            assertEquals(PluginUpdateErrorCode.INVALID_ARTIFACT, ex.getErrorCode());
        }
        for (String invalidVersion : List.of("", " ", "../1.0.0", "1/0.0", "..", ".", "1..0")) {
            assertThrows(PluginUpdateException.class,
                    () -> store.backup(jar, PluginJarFixture.DEFAULT_PLUGIN_ID, invalidVersion),
                    "versão deveria ser inválida: " + invalidVersion);
        }
        assertThrows(PluginUpdateException.class, () -> store.versions("../escape"));
        assertThrows(PluginUpdateException.class, () -> store.find("../escape", "1.0.0"));
        assertThrows(PluginUpdateException.class, () -> store.delete("../escape", "1.0.0"));
        assertThrows(PluginUpdateException.class, () -> store.prune("../escape", 1));
    }

    @Test
    void cacheAndBackupsStayOutsidePluginsDirectory() throws IOException {
        Path appHome = tempDir.resolve("app-home");
        PluginUpdatePaths custom = new PluginUpdatePaths(appHome);
        assertEquals(appHome.resolve("plugins"), custom.pluginsDir());
        assertEquals(appHome.resolve("plugin-cache"), custom.cacheDir());
        assertEquals(appHome.resolve("plugin-backups"), custom.backupsDir());
        assertFalse(custom.cacheDir().startsWith(custom.pluginsDir()));
        assertFalse(custom.backupsDir().startsWith(custom.pluginsDir()));

        custom.ensureDirectories();
        assertTrue(Files.isDirectory(custom.cacheDir()));
        assertTrue(Files.isDirectory(custom.backupsDir()));
        assertFalse(Files.exists(custom.pluginsDir()));

        PluginBackupStore customStore = new PluginBackupStore(custom);
        Path jar = PluginJarFixture.writeJar(tempDir.resolve("src"), "plugin-teste-1.0.0.jar");
        BackupInfo info = customStore.backup(jar, PluginJarFixture.DEFAULT_PLUGIN_ID, "1.0.0");
        assertTrue(info.jarPath().startsWith(custom.backupsDir()));
        assertFalse(info.jarPath().startsWith(custom.pluginsDir()));
    }
}
