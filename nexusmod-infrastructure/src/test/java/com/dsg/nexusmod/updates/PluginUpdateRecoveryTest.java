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
 * Testa {@link PluginUpdateRecovery}, validando o comportamento de recuperação
 * após uma transação de atualização interrompida: conclusão de transações
 * completas, restauração da versão anterior a partir do backup e tratamento
 * seguro de backups corrompidos ou marcadores inválidos.
 */
class PluginUpdateRecoveryTest {

    private static final String PLUGIN_ID = PluginJarFixture.DEFAULT_PLUGIN_ID;
    private static final String HOMEPAGE = PluginJarFixture.DEFAULT_HOMEPAGE;

    @TempDir
    Path tempDir;

    private PluginUpdatePaths paths;
    private PluginBackupStore backupStore;
    private PluginArtifactValidator validator;

    /**
     * Inicializa os caminhos de atualização, o armazenamento de backups e o
     * validador de artefatos usados em cada teste.
     */
    @BeforeEach
    void setUp() {
        paths = new PluginUpdatePaths(tempDir.resolve("app"));
        backupStore = new PluginBackupStore(paths);
        validator = new PluginArtifactValidator();
    }

    /**
     * Verifica que uma transação já concluída apenas remove o marcador e os arquivos
     * de staging, preservando a versão nova instalada.
     *
     * O cenário grava o JAR alvo na pasta de plugins, cria JAR e arquivo parcial no
     * cache e registra um marcador. A ação executa a recuperação e o resultado
     * esperado é um relatório {@code COMPLETED}, com o JAR alvo intacto e sem
     * marcador, staging ou arquivos parciais restantes.
     */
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

    /**
     * Verifica que uma transação incompleta restaura a versão anterior a partir do
     * backup e remove artefatos temporários.
     *
     * O cenário cria um backup da versão {@code 1.0.0}, um JAR alvo corrompido da
     * versão {@code 2.0.0}, arquivos de staging e um marcador de transação. A ação
     * executa a recuperação e o resultado esperado é um relatório {@code RESTORED}
     * com a versão anterior restaurada, validada contra os metadados do backup, e
     * sem marcador, alvo corrompido ou arquivos temporários.
     */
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

    /**
     * Verifica que a recuperação não altera o estado de desabilitação do plugin nas
     * configurações.
     *
     * O cenário registra o plugin como desabilitado, cria backup e marcador sem
     * staging e executa a recuperação. O resultado esperado é a restauração da
     * versão anterior e a preservação do valor {@code plugins.disabled}.
     */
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

    /**
     * Verifica que um backup corrompido não impede a inicialização e que o marcador
     * é removido mesmo diante da falha.
     *
     * O cenário corrompe o JAR do backup e cria um arquivo parcial antes de chamar a
     * recuperação. O resultado esperado é um relatório {@code FAILED}, remoção do
     * marcador e do arquivo parcial e ausência de JAR restaurando a versão anterior.
     */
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

    /**
     * Verifica que um marcador com conteúdo malformado é tratado sem lançar exceção
     * e é removido.
     *
     * O cenário grava um marcador com identificador e versões inválidos. A ação
     * executa a recuperação e o resultado esperado é um relatório {@code FAILED}
     * sem exceção propagada e com o marcador removido.
     */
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

    /**
     * Gera um JAR instalável e cria um backup válido para a versão informada.
     *
     * @param version versão do plugin usada no nome e no descritor do JAR
     * @return metadados do backup criado
     * @throws IOException se ocorrer erro ao gerar o JAR ou gravar o backup
     */
    private BackupInfo createBackup(String version) throws IOException {
        Path source = PluginJarFixture.writeInstallableJar(tempDir.resolve("source"),
                "plugin-teste-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
        return backupStore.backup(source, PLUGIN_ID, version);
    }
}
