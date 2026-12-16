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

/**
 * Testa {@link PluginUpdateMaintenance}, responsável pela limpeza de arquivos
 * temporários do cache de downloads e pela aplicação de limites e saneamento no
 * armazenamento de backups de plugins.
 */
class PluginUpdateMaintenanceTest {

    private static final String PLUGIN_ID = PluginJarFixture.DEFAULT_PLUGIN_ID;
    private static final String HOMEPAGE = PluginJarFixture.DEFAULT_HOMEPAGE;

    @TempDir
    Path tempDir;

    private PluginUpdatePaths paths;
    private PluginBackupStore backupStore;
    private PluginArtifactValidator validator;
    private PluginUpdateMaintenance maintenance;

    /**
     * Monta os diretórios, o armazenamento de backups, o validador e o serviço de
     * manutenção usados em cada teste.
     */
    @BeforeEach
    void setUp() {
        paths = new PluginUpdatePaths(tempDir.resolve("app"));
        backupStore = new PluginBackupStore(paths);
        validator = new PluginArtifactValidator();
        maintenance = new PluginUpdateMaintenance(paths, backupStore, validator);
    }

    /**
     * Verifica que a limpeza do cache remove arquivos parciais e temporários
     * ({@code .part}, {@code .tmp}, temporários ocultos e downloads em andamento),
     * preservando os JARs concluídos.
     *
     * O cenário cria cinco arquivos no cache. A ação chama {@code cleanupCache()} e o
     * resultado esperado é a remoção de quatro arquivos e a permanência apenas do JAR
     * final.
     */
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

    /**
     * Verifica que a limpeza de backups respeita o limite de versões mantidas,
     * removendo as mais antigas por ordem semântica.
     *
     * O cenário cria backups das versões {@code 1.0.0}, {@code 1.1.0}, {@code 1.2.0}
     * e {@code 2.0.0}, aplica o limite de duas versões e espera que somente
     * {@code 2.0.0} e {@code 1.2.0} permaneçam.
     */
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

    /**
     * Verifica que a limpeza de backups remove backups corrompidos, diretórios com
     * nomes inválidos e arquivos temporários soltos, mantendo apenas backups válidos.
     *
     * O cenário cria um backup válido, um backup corrompido (JAR vazio), um diretório
     * fora do padrão de versão e um arquivo temporário de metadados. A ação chama
     * {@code cleanupBackups(5)} e o resultado esperado é um único item removido,
     * restando apenas a versão válida.
     */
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

    /**
     * Verifica que {@code run} executa em uma única chamada a limpeza do cache e a
     * limpeza de backups com o limite de retenção informado.
     *
     * O cenário cria dois backups e um arquivo parcial de cache. A ação chama
     * {@code run(1)} e o resultado esperado é a remoção do arquivo parcial e a
     * manutenção apenas do backup mais recente.
     */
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

    /**
     * Cria um JAR instalável no diretório de origem e registra um backup dele para a
     * versão informada.
     *
     * @param version versão do plugin a ser usada no JAR e no backup
     * @return metadados do backup criado
     * @throws IOException se ocorrer erro ao gerar o JAR ou gravar o backup
     */
    private BackupInfo createBackup(String version) throws IOException {
        Path source = PluginJarFixture.writeInstallableJar(tempDir.resolve("source"),
                "plugin-teste-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
        return backupStore.backup(source, PLUGIN_ID, version);
    }
}
