package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginUninstallResult;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.test.fixture.FailingStartPlugin;
import com.dsg.nexusmod.test.fixture.FixtureSettingsContributor;
import com.dsg.nexusmod.test.fixture.FixtureThemeContributor;
import com.dsg.nexusmod.test.fixture.SelfTestPlugin;
import com.dsg.nexusmod.ui.DefaultThemeRegistry;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.ThemeContributor;

class DefaultPluginManagementServiceTest {

    @TempDir
    Path tempDir;

    private Path appHome;
    private Path pluginsDir;
    private Path cacheDir;
    private Pf4jOSGiAdapter adapter;
    private PluginUpdatePaths paths;
    private PluginOperationLock lock;
    private InMemorySettingsService settings;
    private DefaultThemeRegistry themes;
    private RecordingUiHooks uiHooks;
    private RecordingWatcherSync watcher;
    private DefaultPluginManagementService management;

    @BeforeEach
    void setUp() throws IOException {
        appHome = tempDir.resolve("app");
        pluginsDir = appHome.resolve("plugins");
        cacheDir = appHome.resolve("cache");
        Files.createDirectories(pluginsDir);
        Files.createDirectories(cacheDir);
        Files.createDirectories(appHome.resolve("staging"));
        HostEnvironment environment = new HostEnvironment(appHome, pluginsDir, appHome.resolve("staging"));
        settings = new InMemorySettingsService();
        themes = new DefaultThemeRegistry();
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
        paths = new PluginUpdatePaths(appHome);
        lock = new PluginOperationLock();
        uiHooks = new RecordingUiHooks();
        watcher = new RecordingWatcherSync();
        management = new DefaultPluginManagementService(adapter, adapter, lock, paths,
                new PluginArtifactValidator(), uiHooks, watcher, settings, themes);
    }

    @Test
    void installPublishesAtomicallySyncsWatcherAndHooksAndUninstallRemoves() throws IOException {
        Path source = PluginJarFixture.writePluginJar(cacheDir, "demo.jar", "plugin-demo", "1.0.0",
                SelfTestPlugin.class, null, FixtureSettingsContributor.class, FixtureThemeContributor.class);

        PluginInstallResult result = management.install(source);

        assertTrue(result.success(), result.message());
        assertEquals("plugin-demo", result.pluginId());
        assertEquals("1.0.0", result.version());
        assertEquals("STARTED", result.state());
        Path published = pluginsDir.resolve("plugin-demo-1.0.0.jar").toAbsolutePath().normalize();
        assertTrue(Files.exists(published));
        assertTrue(Files.exists(source), "origem não deve ser consumida pela publicação");
        assertEquals(published, management.findInstalledJar("plugin-demo").orElseThrow());
        assertEquals(1, settings.getContributors().size());
        assertEquals(1, themes.getContributors().size());
        assertEquals(List.of("before:plugin-demo", "after:plugin-demo"), uiHooks.events);
        assertEquals(List.of("plugin-demo@" + published), watcher.installs);
        assertTrue(watcher.removes.isEmpty());
        assertBundle("plugin-demo", "1.0.0", "STARTED");

        PluginUninstallResult uninstall = management.uninstall("plugin-demo");

        assertTrue(uninstall.success());
        assertFalse(Files.exists(published));
        assertTrue(adapter.bundles().stream().noneMatch(plugin -> "plugin-demo".equals(plugin.getPluginId())));
        assertEquals(List.of("plugin-demo"), watcher.removes.stream()
                .map(event -> event.substring(0, event.indexOf('@')))
                .toList());
        assertEquals(List.of("before:plugin-demo", "after:plugin-demo",
                "before:plugin-demo", "after:plugin-demo"), uiHooks.events);
        assertTrue(settings.getContributors().isEmpty());
        assertTrue(themes.getContributors().isEmpty());

        PluginUninstallResult again = management.uninstall("plugin-demo");
        assertFalse(again.success());
        assertEquals(PluginInstallErrorCode.NOT_INSTALLED, again.errorCode());
    }

    @Test
    void failedReplacementRestoresPreviousPluginJarAndContributions() throws IOException {
        Path previous = PluginJarFixture.writePluginJar(cacheDir, "alvo-1.0.0.jar", "plugin-alvo", "1.0.0",
                SelfTestPlugin.class, null, FixtureSettingsContributor.class, FixtureThemeContributor.class);
        assertTrue(management.install(previous).success());
        assertEquals(1, settings.getContributors().size());
        assertEquals(1, themes.getContributors().size());

        Path failing = PluginJarFixture.writePluginJar(cacheDir, "alvo-2.0.0.jar", "plugin-alvo", "2.0.0",
                FailingStartPlugin.class, null);
        PluginInstallResult result = management.install(failing);

        assertFalse(result.success());
        assertEquals(PluginInstallErrorCode.START_FAILED, result.errorCode());
        assertBundle("plugin-alvo", "1.0.0", "STARTED");
        assertTrue(Files.exists(pluginsDir.resolve("plugin-alvo-1.0.0.jar")));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-alvo-2.0.0.jar")));
        assertEquals(1, settings.getContributors().size());
        assertEquals(1, themes.getContributors().size());
        assertTrue(watcher.installs.stream().noneMatch(event -> event.contains("2.0.0")));
        assertTrue(uiHooks.events.contains("after:plugin-alvo"));
    }

    @Test
    void reinstallSameVersionFromDifferentSourcePathReplacesDeterministicTarget() throws IOException {
        Path first = PluginJarFixture.writePluginJar(cacheDir, "build-1.jar", "plugin-reinst", "1.0.0",
                SelfTestPlugin.class, null, FixtureSettingsContributor.class);
        assertTrue(management.install(first).success());

        Path second = PluginJarFixture.writePluginJar(cacheDir, "build-2.jar", "plugin-reinst", "1.0.0",
                SelfTestPlugin.class, null, FixtureSettingsContributor.class, FixtureThemeContributor.class);
        PluginInstallResult result = management.install(second);

        assertTrue(result.success(), result.message());
        Path target = pluginsDir.resolve("plugin-reinst-1.0.0.jar").toAbsolutePath().normalize();
        assertTrue(Files.exists(target));
        assertBundle("plugin-reinst", "1.0.0", "STARTED");
        assertEquals(1, settings.getContributors().size());
        assertEquals(1, themes.getContributors().size());
    }

    @Test
    void sameVersionInstalledFromDifferentPathIsRejected() throws IOException {
        Path manual = PluginJarFixture.writePluginJar(cacheDir, "manual.jar", "plugin-conflito", "1.0.0",
                SelfTestPlugin.class, null);
        Path installedPath = pluginsDir.resolve("plugin-conflito.jar");
        Files.copy(manual, installedPath);
        assertTrue(adapter.install(installedPath).success());

        Path rebuilt = PluginJarFixture.writePluginJar(cacheDir, "rebuilt.jar", "plugin-conflito", "1.0.0",
                SelfTestPlugin.class, null, FixtureSettingsContributor.class);
        PluginInstallResult result = management.install(rebuilt);

        assertFalse(result.success());
        assertEquals(PluginInstallErrorCode.DUPLICATE_VERSION, result.errorCode());
        assertBundle("plugin-conflito", "1.0.0", "STARTED");
        assertTrue(Files.exists(installedPath));
        assertFalse(Files.exists(pluginsDir.resolve("plugin-conflito-1.0.0.jar")));
    }

    @Test
    void inspectCombinesArtifactValidatorAndInstallServiceChecks() throws IOException {
        Path missingDescriptor = PluginJarFixture.writeJar(cacheDir, "sem-descriptor.jar", "plugin-x", "1.0.0",
                PluginJarFixture.DEFAULT_CLASS, null, false, true);
        var invalid = management.inspect(missingDescriptor);
        assertFalse(invalid.isValid());
        assertEquals(PluginInstallErrorCode.INVALID_DESCRIPTOR, invalid.issues().get(0).code());

        Path missingDependency = PluginJarFixture.writePluginJar(cacheDir, "dep.jar", "plugin-dep", "1.0.0",
                SelfTestPlugin.class, "plugin-inexistente");
        var dependency = management.inspect(missingDependency);
        assertFalse(dependency.isValid());
        assertEquals(PluginInstallErrorCode.DEPENDENCY_MISSING, dependency.issues().get(0).code());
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

    private static final class RecordingUiHooks implements PluginUiHooks {
        private final List<String> events = new CopyOnWriteArrayList<>();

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
