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
import com.dsg.nexusmod.osgi.PluginRuntime;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Testa {@link PluginInstaller}, cobrindo instalação de plugins novos,
 * atualização de plugins ativos e desabilitados, compensação de falhas com
 * restauração da versão anterior, rollback reversível e validação prévia do
 * artefato.
 *
 * Os colaboradores são reais (adaptador PF4J/OSGi, armazenamento de backups e
 * validador), enquanto os hooks de UI e a sincronização com o watcher são
 * gravados em memória para inspeção.
 */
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

    /**
     * Monta o ambiente de host, adaptador, caminhos de atualização, backups, lock,
     * hooks e sincronização com watcher, criando o instalador sob teste.
     *
     * @throws IOException se não for possível criar os diretórios do ambiente
     */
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

    /**
     * Verifica a instalação de um plugin novo a partir de um JAR validado e a
     * rejeição de instalação duplicada.
     *
     * O cenário gera um JAR candidato da versão {@code 1.0.0} e chama
     * {@code installNew}. O resultado esperado é o plugin carregado e iniciado na
     * pasta de plugins, o JAR candidato consumido, hooks de UI e sincronização com o
     * watcher acionados, nenhum backup criado e a segunda tentativa de instalar o
     * mesmo plugin rejeitada com
     * {@link PluginUpdateErrorCode#INSTALL_NOT_AVAILABLE}.
     */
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

    /**
     * Verifica a compensação quando a instalação de um plugin novo falha no
     * adaptador.
     *
     * O cenário usa um adaptador que lança exceção ao instalar o JAR da versão
     * {@code 2.0.0}. A ação chama {@code installNew} e o resultado esperado é uma
     * {@link PluginUpdateException} com código
     * {@link PluginUpdateErrorCode#INSTALL_FAILED}, ausência do JAR e do bundle na
     * pasta de plugins, nenhuma notificação ao watcher e hooks de UI acionados ao
     * redor da tentativa.
     */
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

    /**
     * Verifica a atualização de um plugin ativo, validando a preservação do estado
     * {@code STARTED}, o backup da versão anterior e a troca do JAR na pasta de
     * plugins.
     *
     * O cenário instala {@code 1.0.0} e atualiza para {@code 2.0.0}. O resultado
     * esperado inclui versão anterior registrada no resultado, rollback disponível
     * para {@code 1.0.0}, backup presente, JAR antigo removido, hooks e sincronização
     * do watcher acionados, homepage preservada e ausência de marcador de recuperação
     * pendente.
     */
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

    /**
     * Verifica que a atualização de um plugin desabilitado não o inicia e preserva o
     * estado desabilitado.
     *
     * O cenário desabilita {@code 1.0.0} e atualiza para {@code 2.0.0}. O resultado
     * esperado é {@code wasStarted()} falso, plugin ainda desabilitado, versão
     * {@code 2.0.0} disponível e não iniciada, troca de JAR na pasta de plugins e
     * backup da versão anterior presente.
     */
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

    /**
     * Verifica a compensação de falha na atualização após a criação do backup,
     * restaurando a versão anterior.
     *
     * O cenário instala {@code 1.0.0} com um adaptador que falha ao instalar o JAR da
     * versão {@code 2.0.0} e executa a atualização. O resultado esperado é uma
     * {@link PluginUpdateException} de código
     * {@link PluginUpdateErrorCode#INSTALL_FAILED} informando que a versão anterior
     * foi restaurada, com {@code 1.0.0} carregada e iniciada, JAR original de volta na
     * pasta de plugins, backup preservado, ausência de marcador e notificação ao
     * watcher apontando para o JAR restaurado.
     */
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

    /**
     * Verifica que a validação do JAR alvo ocorre antes de qualquer alteração na
     * instalação existente.
     *
     * O cenário mantém {@code 1.0.0} instalada e tenta atualizar com um JAR que
     * declara outro identificador de plugin. O resultado esperado é
     * {@link PluginUpdateErrorCode#INVALID_ARTIFACT}, plugin original intacto e
     * iniciado, nenhum backup criado, o JAR inválido ainda no cache e nenhum hook de
     * UI acionado.
     */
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

    /**
     * Verifica que o rollback restaura uma versão anterior e pode ser revertido para
     * a versão mais nova.
     *
     * O cenário instala {@code 1.0.0}, atualiza para {@code 2.0.0} e faz rollback para
     * {@code 1.0.0}, validando versões, estado iniciado, JARs e backups. Em seguida
     * um novo rollback para {@code 2.0.0} confirma a reversibilidade, com
     * {@code 1.0.0} mantida nos backups.
     */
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

    /**
     * Verifica as rejeições de operações inválidas: atualizar para a mesma versão,
     * rollback para versão inexistente, atualizar plugin inexistente e rollback de
     * plugin inexistente.
     *
     * O resultado esperado é {@link PluginUpdateErrorCode#UPDATE_NOT_AVAILABLE} para
     * as operações de atualização inválidas,
     * {@link PluginUpdateErrorCode#ROLLBACK_UNAVAILABLE} para os rollbacks inválidos
     * e o plugin {@code 1.0.0} permanece carregado e iniciado.
     */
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

    /**
     * Gera e instala diretamente pelo adaptador a versão informada do plugin de
     * teste, confirmando que ficou carregada e iniciada.
     *
     * @param version versão a ser gerada e instalada
     * @return caminho do JAR instalado na pasta de plugins
     * @throws IOException se ocorrer erro ao gerar o JAR
     */
    private Path installInitialVersion(String version) throws IOException {
        Path jar = PluginJarFixture.writeInstallableJar(paths.pluginsDir(),
                "plugin-teste-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
        assertTrue(adapter.install(jar).success());
        assertLoadedState(adapter, version, "STARTED");
        return jar;
    }

    /**
     * Escreve na pasta de cache um JAR instalável candidato para a versão
     * informada.
     *
     * @param version versão do candidato
     * @return caminho do JAR candidato criado
     * @throws IOException se ocorrer erro ao gerar o JAR
     */
    private Path writeCandidateJar(String version) throws IOException {
        return PluginJarFixture.writeInstallableJar(paths.cacheDir(),
                "plugin-teste-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
    }

    /**
     * Procura o bundle carregado do plugin no runtime informado.
     *
     * @param framework runtime ou adaptador consultado
     * @param pluginId identificador do plugin
     * @return plugin carregado ou {@code null} se ausente
     */
    private static Plugin findBundle(PluginRuntime framework, String pluginId) {
        return framework.bundles().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    /**
     * Procura o plugin disponível (mesmo desabilitado) no runtime informado.
     *
     * @param framework runtime ou adaptador consultado
     * @param pluginId identificador do plugin
     * @return plugin disponível ou {@code null} se ausente
     */
    private static Plugin findAvailable(PluginRuntime framework, String pluginId) {
        return framework.availablePlugins().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    /**
     * Verifica que o plugin de teste está carregado na versão e no estado
     * esperados.
     *
     * @param framework runtime ou adaptador consultado
     * @param version versão esperada
     * @param state estado esperado, como {@code STARTED}
     */
    private static void assertLoadedState(PluginRuntime framework, String version, String state) {
        Plugin found = findBundle(framework, PLUGIN_ID);
        assertNotNull(found, "Plugin deveria estar carregado");
        assertEquals(version, found.getVersao());
        assertEquals(state, found.getState());
    }

    /**
     * Verifica que o estado atual difere do estado indesejado, ignorando
     * maiúsculas e minúsculas.
     *
     * @param unexpected estado que não deve estar presente
     * @param actual estado observado
     */
    private static void assertNotEqualsState(String unexpected, String actual) {
        assertFalse(unexpected.equalsIgnoreCase(actual),
                "Estado não deveria ser " + unexpected + " (atual: " + actual + ")");
    }

    /**
     * Adaptador PF4J/OSGi que simula uma falha de instalação quando o diretório ou
     * arquivo informado corresponde ao JAR da versão {@code 2.0.0}.
     */
    private static final class FailingInstallAdapter extends Pf4jOSGiAdapter {
        /**
         * Cria o adaptador com serviço de configurações e ambiente de host informados.
         *
         * @param settingsService serviço de configurações usado pelo adaptador
         * @param hostEnvironment ambiente de host com os diretórios do aplicativo
         */
        FailingInstallAdapter(SettingsService settingsService, HostEnvironment hostEnvironment) {
            super(settingsService, hostEnvironment);
        }

        /**
         * Intercepta a instalação para lançar exceção simulada quando o caminho contém
         * o JAR da versão {@code 2.0.0}.
         *
         * @param directoryPath caminho do arquivo ou diretório do bundle
         * @param started indica se o bundle deve ser iniciado
         * @return resultado da instalação delegada ao adaptador base
         * @throws IllegalStateException quando o caminho corresponde à versão simulada
         * com falha
         */
        @Override
        public String installBundle(String directoryPath, boolean started) {
            if (directoryPath != null && directoryPath.contains("plugin-teste-2.0.0.jar")) {
                throw new IllegalStateException("falha simulada na instalação");
            }
            return super.installBundle(directoryPath, started);
        }
    }

    /**
     * Hooks de UI de teste que registram os eventos de pré e pós-substituição do
     * plugin em memória.
     */
    private static final class RecordingHooks implements PluginUiHooks {
        private final List<String> events = new ArrayList<>();

        /**
         * Registra o evento anterior à substituição do plugin.
         *
         * @param pluginId identificador do plugin
         */
        @Override
        public void beforeReplace(String pluginId) {
            events.add("before:" + pluginId);
        }

        /**
         * Registra o evento posterior à substituição do plugin.
         *
         * @param pluginId identificador do plugin
         */
        @Override
        public void afterReplace(String pluginId) {
            events.add("after:" + pluginId);
        }
    }

    /**
     * Sincronização de teste com o watcher que registra instalações e remoções
     * externas de plugins.
     */
    private static final class RecordingWatcherSync implements PluginWatcherSync {
        private final List<String> installed = new ArrayList<>();
        private final List<String> removed = new ArrayList<>();

        /**
         * Registra uma instalação externa notificada ao watcher.
         *
         * @param pluginId identificador do plugin instalado
         * @param jar caminho do JAR instalado
         */
        @Override
        public void onExternalInstall(String pluginId, Path jar) {
            installed.add(pluginId + ":" + jar);
        }

        /**
         * Registra uma remoção externa notificada ao watcher.
         *
         * @param pluginId identificador do plugin removido
         * @param jar caminho do JAR removido
         */
        @Override
        public void onExternalRemove(String pluginId, Path jar) {
            removed.add(pluginId + ":" + jar);
        }

        /**
         * Retorna o caminho do último JAR de instalação registrado.
         *
         * @return caminho do último JAR instalado ou {@code null} se nenhum registro
         * existir
         */
        Path lastInstalledPath() {
            if (installed.isEmpty()) {
                return null;
            }
            String entry = installed.get(installed.size() - 1);
            return Path.of(entry.substring(entry.indexOf(':') + 1));
        }
    }
}
