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

/**
 * Testa a sincronização entre o watcher de {@link PluginLoader} e o processo de
 * atualização executado por {@link PluginInstaller}, garantindo que a troca de
 * arquivo JAR por uma versão nova não seja interpretada como remoção externa do
 * plugin.
 */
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

    /**
     * Prepara o ambiente de host, o adaptador PF4J/OSGi, os caminhos de atualização,
     * o armazenamento de backups, o lock de operações, o listener de eventos do
     * loader e o instalador usados no teste.
     *
     * @throws IOException se não for possível criar os diretórios do ambiente
     */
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

    /**
     * Interrompe o monitoramento do {@link PluginLoader} ao final do teste.
     */
    @AfterEach
    void tearDown() {
        if (loader != null) {
            loader.stop();
        }
    }

    /**
     * Verifica que uma atualização que troca o nome do arquivo JAR não provoca
     * desinstalação indevida pelo watcher do loader.
     *
     * O cenário instala a versão {@code 1.0.0} pelo watcher e aguarda seu
     * carregamento. A ação executa uma atualização para {@code 2.0.0} usando um JAR
     * com nome diferente e aguarda tempo suficiente para o watcher processar o
     * sistema de arquivos. O resultado esperado é que apenas a versão {@code 2.0.0}
     * permaneça instalada e iniciada, sem eventos de remoção reportados pelo
     * listener do loader, mantendo o instalado registrado uma única vez.
     */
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

    /**
     * Verifica que apagar o JAR de um plugin carregado diretamente na pasta faz o
     * watcher desinstalá-lo do runtime e notificar a remoção.
     *
     * @throws Exception se o monitoramento ou a espera falhar
     */
    @Test
    void removingJarExternallyUninstallsLoadedPlugin() throws Exception {
        PluginJarFixture.writeInstallableJar(paths.pluginsDir(), "plugin-teste-1.0.0.jar",
                PLUGIN_ID, "1.0.0", HOMEPAGE);
        loader.startMonitoring(paths.pluginsDir().toString());
        waitUntil(() -> findBundle(PLUGIN_ID) != null, Duration.ofSeconds(4));

        Files.delete(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar"));

        waitUntil(() -> findBundle(PLUGIN_ID) == null && listener.removed.contains(PLUGIN_ID),
                Duration.ofSeconds(4));
        assertTrue(listener.removed.contains(PLUGIN_ID));
    }

    /**
     * Procura o bundle carregado do plugin informado no adaptador.
     *
     * @param pluginId identificador do plugin
     * @return plugin carregado ou {@code null} se não estiver presente
     */
    private Plugin findBundle(String pluginId) {
        return adapter.bundles().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    /**
     * Aguarda até que uma condição seja satisfeita ou o tempo limite expire.
     *
     * @param check condição a ser verificada periodicamente
     * @param timeout tempo máximo de espera
     * @throws Exception se a thread for interrompida durante a espera
     * @throws AssertionError se a condição não for satisfeita dentro do tempo limite
     */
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

    /**
     * Condição booleana usada pelo utilitário de espera ativa.
     */
    private interface Check {
        /**
         * Avalia a condição.
         *
         * @return {@code true} se a condição foi satisfeita
         */
        boolean ok();
    }

    /**
     * Listener de teste que registra os identificadores de plugins instalados e
     * removidos notificados pelo {@link PluginLoader}.
     */
    private static final class RecordingListener implements PluginLoader.Listener {
        private final List<String> installed = new CopyOnWriteArrayList<>();
        private final List<String> removed = new CopyOnWriteArrayList<>();

        /**
         * Registra a instalação notificada pelo loader.
         *
         * @param pluginId identificador do plugin instalado
         */
        @Override
        public void onPluginInstalled(String pluginId) {
            installed.add(pluginId);
        }

        /**
         * Registra a remoção notificada pelo loader.
         *
         * @param pluginId identificador do plugin removido
         */
        @Override
        public void onPluginRemoved(String pluginId) {
            removed.add(pluginId);
        }
    }
}
