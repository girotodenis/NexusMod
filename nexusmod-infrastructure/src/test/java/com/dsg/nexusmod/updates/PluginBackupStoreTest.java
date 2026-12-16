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

/**
 * Testa {@link PluginBackupStore}, validando gravação e leitura de JARs e
 * metadados de backup, ordenação semântica de versões, aplicação de limites de
 * retenção, tolerância a entradas corrompidas, exclusão segura e rejeição de
 * identificadores e versões inválidos.
 */
class PluginBackupStoreTest {

    @TempDir
    Path tempDir;

    private PluginUpdatePaths paths;
    private PluginBackupStore store;

    /**
     * Cria os caminhos de atualização em diretório temporário e o armazenamento de
     * backups sob teste.
     */
    @BeforeEach
    void setUp() {
        paths = new PluginUpdatePaths(tempDir.resolve("home"));
        store = new PluginBackupStore(paths);
    }

    /**
     * Verifica que o backup grava o JAR e um arquivo de metadados completo em
     * diretório próprio e que o backup resultante passa pela validação do artefato.
     *
     * O cenário realiza o backup de um JAR padrão e inspeciona {@link BackupInfo}, o
     * arquivo de propriedades persistido e a busca posterior. O resultado esperado
     * inclui caminho dentro do diretório de backups, hash e tamanho corretos,
     * metadados persistidos, busca bem-sucedida e validação do JAR pelo
     * {@link PluginArtifactValidator}.
     */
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

    /**
     * Verifica que as versões de backup de um plugin são listadas em ordem
     * decrescente segundo comparação semântica, incluindo versões com múltiplos
     * dígitos, e que plugin sem backups retorna lista vazia.
     */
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

    /**
     * Verifica que {@code prune} mantém apenas as versões mais recentes e apaga os
     * diretórios das versões excedentes.
     *
     * O cenário cria quatro backups e aplica limite de duas versões. O resultado
     * esperado é a manutenção de {@code 2.0.0} e {@code 1.2.0}, com as versões
     * {@code 1.0.0} e {@code 1.1.0} ausentes tanto da busca quanto do disco.
     */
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

    /**
     * Verifica que backups corrompidos são ignorados pela listagem e pela busca.
     *
     * O cenário cria três backups, substitui o JAR de {@code 1.1.0} por bytes zerados
     * e remove os metadados de {@code 1.2.0}. O resultado esperado é que apenas
     * {@code 1.0.0} apareça em {@code versions} e que as buscas por {@code 1.1.0} e
     * {@code 1.2.0} retornem vazias.
     */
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

    /**
     * Verifica que metadados cujo hash diverge do JAR armazenado são rejeitados na
     * busca e na listagem de versões.
     *
     * O cenário altera o hash no arquivo de propriedades do backup. O resultado
     * esperado é que {@code find} retorne vazio e {@code versions} também fique
     * vazia.
     */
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

    /**
     * Verifica que {@code delete} remove o backup e que uma segunda exclusão do
     * mesmo item não lança exceção (idempotência).
     */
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

    /**
     * Verifica que identificadores e versões inválidos são rejeitados nas operações
     * do armazenamento, evitando travessia de diretórios e nomes malformados.
     *
     * O cenário testa {@code backup}, {@code versions}, {@code find}, {@code delete}
     * e {@code prune} com valores inválidos. O resultado esperado são exceções
     * {@link PluginUpdateException} e, para os identificadores inválidos de backup,
     * o código {@link PluginUpdateErrorCode#INVALID_ARTIFACT}.
     */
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

    /**
     * Verifica que os diretórios de cache e de backups ficam fora da pasta de
     * plugins e que {@code ensureDirectories} cria apenas esses diretórios.
     *
     * O cenário inspeciona {@link PluginUpdatePaths}, cria os diretórios, realiza um
     * backup e confirma que nem o cache nem o backup ficam sob a pasta de plugins,
     * que não é criada pela inicialização dos caminhos.
     */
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
