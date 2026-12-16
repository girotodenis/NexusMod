package com.dsg.nexusmod.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginTestReport;
import com.dsg.nexusmod.osgi.PluginTestStep;
import com.dsg.nexusmod.osgi.PluginTestStepStatus;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.test.fixture.FailureSelfTest;
import com.dsg.nexusmod.test.fixture.FailingStartPlugin;
import com.dsg.nexusmod.test.fixture.FixtureControllerExtension;
import com.dsg.nexusmod.test.fixture.FixtureMenuExtension;
import com.dsg.nexusmod.test.fixture.FixtureSettingsContributor;
import com.dsg.nexusmod.test.fixture.FixtureThemeContributor;
import com.dsg.nexusmod.test.fixture.SelfTestPlugin;
import com.dsg.nexusmod.test.fixture.SuccessSelfTest;
import com.dsg.nexusmod.test.fixture.TimeoutSelfTest;
import com.dsg.nexusmod.ui.ControllerPlugin;
import com.dsg.nexusmod.ui.DefaultThemeRegistry;
import com.dsg.nexusmod.ui.ItemMenu;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.ThemeContributor;
import com.dsg.nexusmod.updates.DefaultPluginManagementService;
import com.dsg.nexusmod.updates.PluginArtifactValidator;
import com.dsg.nexusmod.updates.PluginJarFixture;
import com.dsg.nexusmod.updates.PluginOperationLock;
import com.dsg.nexusmod.updates.PluginUiHooks;
import com.dsg.nexusmod.updates.PluginUpdatePaths;
import com.dsg.nexusmod.updates.PluginWatcherSync;

class DefaultPluginTestServiceTest {

    @TempDir
    Path tempDir;

    private Path appHome;
    private Path pluginsDir;
    private Path cacheDir;
    private Pf4jOSGiAdapter adapter;
    private PluginUpdatePaths paths;
    private PluginOperationLock lock;
    private RecordingSettingsService settings;
    private DefaultThemeRegistry themes;
    private List<String> menus;
    private List<String> controllers;
    private List<String> uiEvents;
    private RecordingWatcherSync watcher;
    private DefaultPluginManagementService management;
    private DefaultPluginTestService testService;

    @BeforeEach
    void setUp() throws IOException {
        appHome = tempDir.resolve("app");
        pluginsDir = appHome.resolve("plugins");
        cacheDir = tempDir.resolve("cache");
        Files.createDirectories(pluginsDir);
        Files.createDirectories(cacheDir);
        Files.createDirectories(appHome.resolve("staging"));
        HostEnvironment environment = new HostEnvironment(appHome, pluginsDir, appHome.resolve("staging"));
        settings = new RecordingSettingsService();
        themes = new DefaultThemeRegistry();
        menus = new CopyOnWriteArrayList<>();
        controllers = new CopyOnWriteArrayList<>();
        uiEvents = new CopyOnWriteArrayList<>();
        adapter = new Pf4jOSGiAdapter(settings, environment);
        adapter.registerPlugin(SettingsContributor.class, (extension, plugin) -> {
            if (extension instanceof SettingsContributor contributor) {
                settings.register(contributor);
            }
        });
        adapter.registerPlugin(ThemeContributor.class, (extension, plugin) -> {
            if (extension instanceof ThemeContributor contributor) {
                themes.register(contributor);
            }
        });
        adapter.registerPlugin(ItemMenu.class, (extension, plugin) -> {
            if (extension != null && plugin instanceof Plugin pluginDTO) {
                menus.add(pluginDTO.getPluginId());
            }
        });
        adapter.registerPlugin(ControllerPlugin.class, (extension, plugin) -> {
            if (extension != null && plugin instanceof Plugin pluginDTO) {
                controllers.add(pluginDTO.getPluginId());
            }
        });
        paths = new PluginUpdatePaths(appHome);
        lock = new PluginOperationLock();
        watcher = new RecordingWatcherSync();
        PluginUiHooks uiHooks = new PluginUiHooks() {
            @Override
            public void beforeReplace(String pluginId) {
                uiEvents.add("before:" + pluginId);
                menus.removeIf(pluginId::equals);
                controllers.removeIf(pluginId::equals);
            }

            @Override
            public void afterReplace(String pluginId) {
                uiEvents.add("after:" + pluginId);
            }
        };
        management = new DefaultPluginManagementService(adapter, adapter, lock, paths,
                new PluginArtifactValidator(), uiHooks, watcher, settings, themes);
        testService = new DefaultPluginTestService(adapter, management, lock, Duration.ofSeconds(5));
    }

    @Test
    void validJarRunsSelfTestsCapturesLogsCleansContributionsAndTempInstall() throws IOException {
        Path jar = writeJar("ok.jar", "plugin-ok", "1.0.0", SelfTestPlugin.class, null,
                SuccessSelfTest.class, FixtureSettingsContributor.class, FixtureThemeContributor.class,
                FixtureMenuExtension.class, FixtureControllerExtension.class);

        PluginTestReport report = testService.testJar(jar);

        assertTrue(report.success(), report.summary() + " steps=" + report.steps());
        assertEquals("plugin-ok", report.pluginId());
        assertEquals("1.0.0", report.version());
        assertTrue(report.installedByTest());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.INSPECT).status());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.INSTALL).status());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.START).status());
        PluginTestStep selfTest = step(report, PluginTestStep.SELF_TEST_PREFIX + "ok");
        assertEquals(PluginTestStepStatus.PASSED, selfTest.status());
        assertEquals("verificação concluída", selfTest.message());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.CLEANUP).status());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.LOGS).status());
        assertTrue(report.logs().contains("self-test ok para plugin-ok-1.0.0"), report.logs());
        assertTrue(report.failedStep().isEmpty());

        assertTrue(adapter.bundles().stream().noneMatch(plugin -> "plugin-ok".equals(plugin.getPluginId())));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-ok-1.0.0.jar")));
        assertTrue(Files.exists(jar), "JAR de origem deve ser preservado");
        assertTrue(settings.getContributors().isEmpty());
        assertTrue(themes.getContributors().isEmpty());
        assertTrue(menus.isEmpty());
        assertTrue(controllers.isEmpty());
        assertTrue(watcher.installs.stream().anyMatch(event -> event.startsWith("plugin-ok@")));
        assertTrue(watcher.removes.stream().anyMatch(event -> event.startsWith("plugin-ok@")));
        assertTrue(uiEvents.contains("before:plugin-ok"));
        assertTrue(uiEvents.contains("after:plugin-ok"));
    }

    @Test
    void validJarWithoutSelfTestSucceedsWithSkippedSelfTestStep() throws IOException {
        Path jar = PluginJarFixture.writePluginJar(cacheDir, "sem-selftest.jar", "plugin-sem-selftest", "1.0.0",
                SelfTestPlugin.class, null);

        PluginTestReport report = testService.testJar(jar);

        assertTrue(report.success(), report.summary());
        assertEquals(PluginTestStepStatus.SKIPPED, step(report, PluginTestStep.SELF_TEST).status());
        assertTrue(adapter.bundles().stream().noneMatch(plugin -> "plugin-sem-selftest".equals(plugin.getPluginId())));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-sem-selftest-1.0.0.jar")));
    }

    @Test
    void invalidDescriptorFailsInspectStepWithCause() throws IOException {
        Path jar = PluginJarFixture.writeJar(cacheDir, "invalido.jar", "plugin-invalido", "1.0.0",
                PluginJarFixture.DEFAULT_CLASS, null, false, true);

        PluginTestReport report = testService.testJar(jar);

        assertFalse(report.success());
        PluginTestStep inspect = step(report, PluginTestStep.INSPECT);
        assertTrue(inspect.failed());
        assertTrue(inspect.message().contains("plugin.properties"), inspect.message());
        assertFalse(report.hasStep(PluginTestStep.INSTALL));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-invalido-1.0.0.jar")));
    }

    @Test
    void missingDependencyFailsInspectStepWithSpecificCode() throws IOException {
        Path jar = writeJar("dep.jar", "plugin-dep", "1.0.0", SelfTestPlugin.class, "plugin-inexistente");

        PluginTestReport report = testService.testJar(jar);

        assertFalse(report.success());
        PluginTestStep inspect = step(report, PluginTestStep.INSPECT);
        assertTrue(inspect.failed());
        assertTrue(inspect.message().contains("DEPENDENCY_MISSING"), inspect.message());
        assertTrue(inspect.message().contains("plugin-inexistente"), inspect.message());
        assertTrue(adapter.bundles().stream().noneMatch(plugin -> "plugin-dep".equals(plugin.getPluginId())));
    }

    @Test
    void startFailureReportsStartStepAndCleansUi() throws IOException {
        Path jar = writeJar("fail-start.jar", "plugin-failstart", "1.0.0", FailingStartPlugin.class, null,
                FixtureMenuExtension.class);

        PluginTestReport report = testService.testJar(jar);

        assertFalse(report.success());
        PluginTestStep start = step(report, PluginTestStep.START);
        assertTrue(start.failed());
        assertTrue(start.message().contains("START_FAILED"), start.message());
        assertTrue(adapter.bundles().stream().noneMatch(plugin -> "plugin-failstart".equals(plugin.getPluginId())));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-failstart-1.0.0.jar")));
        assertTrue(menus.isEmpty());
        assertTrue(controllers.isEmpty());
        assertEquals(2, uiEvents.stream().filter(event -> event.equals("before:plugin-failstart")).count(),
                "cleanup deve invocar beforeReplace novamente para remover contribuições órfãs");
    }

    @Test
    void selfTestFailureReportsFailedStepAndCleansTempInstall() throws IOException {
        Path jar = writeJar("fail-selftest.jar", "plugin-selftest-fail", "1.0.0", SelfTestPlugin.class, null,
                FailureSelfTest.class);

        PluginTestReport report = testService.testJar(jar);

        assertFalse(report.success());
        PluginTestStep selfTest = step(report, PluginTestStep.SELF_TEST_PREFIX + "falha");
        assertTrue(selfTest.failed());
        assertTrue(selfTest.message().contains("condição esperada falhou"), selfTest.message());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.CLEANUP).status());
        assertTrue(adapter.bundles().stream()
                .noneMatch(plugin -> "plugin-selftest-fail".equals(plugin.getPluginId())));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-selftest-fail-1.0.0.jar")));
    }

    @Test
    void selfTestTimeoutReportsTimedOutStepAndCleansTempInstall() throws IOException {
        Path jar = writeJar("timeout-selftest.jar", "plugin-selftest-timeout", "1.0.0", SelfTestPlugin.class, null,
                TimeoutSelfTest.class);

        PluginTestReport report = testService.testJar(jar);

        assertFalse(report.success());
        PluginTestStep selfTest = step(report, PluginTestStep.SELF_TEST_PREFIX + "lento");
        assertEquals(PluginTestStepStatus.TIMED_OUT, selfTest.status());
        assertTrue(selfTest.message().contains("timeout"), selfTest.message());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.CLEANUP).status());
        assertTrue(adapter.bundles().stream()
                .noneMatch(plugin -> "plugin-selftest-timeout".equals(plugin.getPluginId())));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-selftest-timeout-1.0.0.jar")));
    }

    @Test
    void failedTestPreservesPreviousPluginAndItsContributions() throws IOException {
        Path previous = writeJar("previous.jar", "plugin-alvo", "1.0.0", SelfTestPlugin.class, null,
                FixtureSettingsContributor.class, FixtureThemeContributor.class, FixtureMenuExtension.class,
                FixtureControllerExtension.class);
        PluginInstallResult installed = management.install(previous,
                PluginInstallOptions.defaults().withTimeout(Duration.ofSeconds(5)));
        assertTrue(installed.success(), installed.message());
        assertEquals(1, settings.getContributors().size());
        assertEquals(1, themes.getContributors().size());
        assertTrue(menus.contains("plugin-alvo"));
        assertTrue(controllers.contains("plugin-alvo"));

        Path failing = writeJar("alvo-falha.jar", "plugin-alvo", "2.0.0", FailingStartPlugin.class, null);
        PluginTestReport report = testService.testJar(failing);

        assertFalse(report.success());
        assertTrue(step(report, PluginTestStep.START).failed());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.CLEANUP).status());
        assertBundle("plugin-alvo", "1.0.0", "STARTED");
        assertTrue(Files.exists(pluginsDir.resolve("plugin-alvo-1.0.0.jar")));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-alvo-2.0.0.jar")));
        assertEquals(1, settings.getContributors().size());
        assertEquals(1, themes.getContributors().size());
        assertTrue(menus.contains("plugin-alvo"));
        assertTrue(controllers.contains("plugin-alvo"));
    }

    @Test
    void successfulTestRestoresPreviousPluginAfterCleanup() throws IOException {
        Path previous = writeJar("previous-ok.jar", "plugin-restore", "1.0.0", SelfTestPlugin.class, null,
                FixtureSettingsContributor.class, FixtureThemeContributor.class, FixtureMenuExtension.class,
                FixtureControllerExtension.class);
        assertTrue(management.install(previous, PluginInstallOptions.defaults().withTimeout(Duration.ofSeconds(5)))
                .success());

        Path candidate = writeJar("candidate.jar", "plugin-restore", "2.0.0", SelfTestPlugin.class, null,
                SuccessSelfTest.class, FixtureSettingsContributor.class, FixtureThemeContributor.class,
                FixtureMenuExtension.class, FixtureControllerExtension.class);
        PluginTestReport report = testService.testJar(candidate);

        assertTrue(report.success(), report.summary() + " steps=" + report.steps());
        assertEquals("2.0.0", report.version());
        assertTrue(step(report, PluginTestStep.CLEANUP).message().contains("restaurado"), 
                step(report, PluginTestStep.CLEANUP).message());
        assertBundle("plugin-restore", "1.0.0", "STARTED");
        assertTrue(Files.exists(pluginsDir.resolve("plugin-restore-1.0.0.jar")));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-restore-2.0.0.jar")));
        assertEquals(1, settings.getContributors().size());
        assertEquals(1, themes.getContributors().size());
        assertTrue(menus.contains("plugin-restore"));
        assertTrue(controllers.contains("plugin-restore"));
    }

    @Test
    void testingInstalledPluginDoesNotUninstallOrMutateIt() throws IOException {
        Path jar = writeJar("installed.jar", "plugin-instalado", "1.0.0", SelfTestPlugin.class, null,
                SuccessSelfTest.class, FixtureSettingsContributor.class, FixtureMenuExtension.class);
        assertTrue(management.install(jar, PluginInstallOptions.defaults().withTimeout(Duration.ofSeconds(5)))
                .success());
        int installRemoves = watcher.removes.size();

        PluginTestReport report = testService.testInstalled("plugin-instalado");

        assertTrue(report.success(), report.summary() + " steps=" + report.steps());
        assertFalse(report.installedByTest());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.INSTALL).status());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.START).status());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.SELF_TEST_PREFIX + "ok").status());
        assertEquals(PluginTestStepStatus.PASSED, step(report, PluginTestStep.CLEANUP).status());
        assertBundle("plugin-instalado", "1.0.0", "STARTED");
        assertTrue(Files.exists(pluginsDir.resolve("plugin-instalado-1.0.0.jar")));
        assertEquals(1, settings.getContributors().size());
        assertTrue(menus.contains("plugin-instalado"));
        assertEquals(installRemoves, watcher.removes.size());
    }

    @Test
    void testOperationWaitsForUpdaterWriteLease() throws Exception {
        Path jar = writeJar("lock.jar", "plugin-lock", "1.0.0", SelfTestPlugin.class, null, SuccessSelfTest.class);
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = new Thread(() -> {
            try (PluginOperationLock.Lease ignored = lock.acquireWrite()) {
                held.countDown();
                release.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }, "updater-write-lease");
        holder.start();
        assertTrue(held.await(2, TimeUnit.SECONDS));

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<PluginTestReport> future = executor.submit(
                    () -> testService.testJar(jar, Duration.ofSeconds(5)));
            Thread.sleep(250);
            assertFalse(future.isDone(), "teste não deve executar durante lease de escrita do updater");
            release.countDown();
            PluginTestReport report = future.get(5, TimeUnit.SECONDS);
            assertTrue(report.success(), report.summary() + " steps=" + report.steps());
        } finally {
            release.countDown();
            executor.shutdownNow();
            holder.join(2000);
        }
    }

    private Path writeJar(String fileName, String pluginId, String version, Class<?> pluginClass,
            String dependencies, Class<?>... extensionClasses) throws IOException {
        return PluginJarFixture.writePluginJar(cacheDir, fileName, pluginId, version, pluginClass,
                dependencies, extensionClasses);
    }

    private static PluginTestStep step(PluginTestReport report, String name) {
        return report.step(name).orElseThrow(() -> new AssertionError(
                "Passo '" + name + "' ausente no relatório: " + report.steps()));
    }

    private void assertBundle(String pluginId, String version, String state) {
        Plugin found = adapter.bundles().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
        assertNotNull(found, "Plugin '" + pluginId + "' deveria estar carregado");
        assertEquals(version, found.getVersao());
        assertEquals(state, found.getState());
    }

    private static final class RecordingSettingsService implements SettingsService {
        private final Map<String, Map<String, String>> values = new LinkedHashMap<>();
        private final List<SettingsContributor> contributors = new CopyOnWriteArrayList<>();

        @Override
        public String get(String pluginId, String key, String defaultValue) {
            Map<String, String> map = values.get(pluginId);
            return map == null ? defaultValue : map.getOrDefault(key, defaultValue);
        }

        @Override
        public void set(String pluginId, String key, String value) {
            values.computeIfAbsent(pluginId, ignored -> new LinkedHashMap<>()).put(key, value);
        }

        @Override
        public Map<String, String> getAll(String pluginId) {
            Map<String, String> map = values.get(pluginId);
            return map == null ? new LinkedHashMap<>() : new LinkedHashMap<>(map);
        }

        @Override
        public void register(SettingsContributor contributor) {
            if (contributor != null) {
                contributors.add(contributor);
            }
        }

        @Override
        public boolean unregister(SettingsContributor contributor) {
            return contributor != null && contributors.remove(contributor);
        }

        @Override
        public List<SettingsContributor> getContributors() {
            return new ArrayList<>(contributors);
        }
    }

    private static final class RecordingWatcherSync implements PluginWatcherSync {
        private final List<String> installs = new CopyOnWriteArrayList<>();
        private final List<String> removes = new CopyOnWriteArrayList<>();

        @Override
        public void onExternalInstall(String pluginId, Path jar) {
            installs.add(pluginId + "@" + jar.toAbsolutePath().normalize());
        }

        @Override
        public void onExternalRemove(String pluginId, Path jar) {
            removes.add(pluginId + "@" + (jar == null ? "-" : jar.toAbsolutePath().normalize()));
        }
    }
}
