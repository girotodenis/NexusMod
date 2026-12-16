package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

class DefaultPluginUpdateServiceTest {

    private static final String PLUGIN_ID = PluginJarFixture.DEFAULT_PLUGIN_ID;
    private static final String HOMEPAGE = PluginJarFixture.DEFAULT_HOMEPAGE;
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @TempDir
    Path tempDir;

    private Path appHome;
    private InMemorySettingsService settingsService;
    private Pf4jOSGiAdapter adapter;
    private PluginUpdatePaths paths;
    private PluginBackupStore backupStore;
    private PluginOperationLock lock;
    private PluginArtifactValidator validator;
    private PluginUpdateSettings updateSettings;
    private PluginCatalogClient catalogClient;
    private PluginDownloader downloader;
    private RecordingHooks hooks;
    private RecordingWatcherSync watcherSync;
    private PluginInstaller installer;
    private ExecutorService workExecutor;
    private RecordingScheduler scheduler;
    private DefaultPluginUpdateService service;

    private HttpServer server;
    private ExecutorService serverExecutor;
    private String baseUrl;
    private AtomicReference<HttpHandler> handlerRef;

    @BeforeEach
    void setUp() throws IOException {
        clearSystemProperties();
        appHome = tempDir.resolve("app");
        Files.createDirectories(appHome.resolve("plugins"));
        Files.createDirectories(appHome.resolve("staging"));

        handlerRef = new AtomicReference<>(exchange ->
                respond(exchange, 404, new byte[] { 1, 2, 3 }, "text/plain", null));
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverExecutor = Executors.newFixedThreadPool(8);
        server.setExecutor(serverExecutor);
        server.createContext("/", exchange -> {
            try {
                handlerRef.get().handle(exchange);
            } catch (Exception ex) {
                exchange.close();
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();

        settingsService = new InMemorySettingsService();
        settingsService.set(PluginUpdateSettings.NAMESPACE,
                PluginUpdateSettings.KEY_CATALOG_URL, baseUrl + "/plugins.xml");

        HostEnvironment hostEnvironment = new HostEnvironment(
                appHome, appHome.resolve("plugins"), appHome.resolve("staging"));
        adapter = new Pf4jOSGiAdapter(settingsService, hostEnvironment);
        paths = new PluginUpdatePaths(appHome);
        backupStore = new PluginBackupStore(paths);
        lock = new PluginOperationLock();
        validator = new PluginArtifactValidator();
        updateSettings = new PluginUpdateSettings(settingsService);
        catalogClient = new PluginCatalogClient(
                updateSettings,
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(3))
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .build(),
                Duration.ofSeconds(3),
                PluginUpdateSettings.MAX_CATALOG_XML_BYTES,
                true);
        downloader = new LocalDownloader(
                paths,
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(3))
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build(),
                Math.toIntExact(PluginUpdateSettings.MAX_JAR_BYTES),
                Duration.ofSeconds(3),
                true,
                baseUrl);
        hooks = new RecordingHooks();
        watcherSync = new RecordingWatcherSync();
        installer = new PluginInstaller(adapter, backupStore, lock, paths, validator, hooks, watcherSync);
    }

    @AfterEach
    void tearDown() {
        clearSystemProperties();
        if (service != null) {
            service.close();
            service = null;
        }
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (serverExecutor != null) {
            serverExecutor.shutdownNow();
            serverExecutor = null;
        }
    }

    private void clearSystemProperties() {
        System.clearProperty(PluginUpdateSettings.KEY_CATALOG_URL);
        System.clearProperty(PluginUpdateSettings.KEY_UPDATE_AUTO_CHECK);
        System.clearProperty(PluginUpdateSettings.KEY_UPDATE_INTERVAL_HOURS);
    }

    private DefaultPluginUpdateService newService() {
        return newService(catalogClient, downloader, installer);
    }

    private DefaultPluginUpdateService newService(
            PluginCatalogClient client,
            PluginDownloader dl,
            PluginInstaller inst) {
        workExecutor = Executors.newFixedThreadPool(4);
        scheduler = new RecordingScheduler();
        service = new DefaultPluginUpdateService(adapter, settingsService, paths, updateSettings,
                client, dl, validator, inst, backupStore, workExecutor, scheduler);
        return service;
    }

    private Path installInitial(String version) throws IOException {
        Path jar = PluginJarFixture.writeInstallableJar(paths.pluginsDir(),
                PLUGIN_ID + "-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
        assertTrue(adapter.install(jar).success());
        return jar;
    }

    private Path candidateJar(String version) throws IOException {
        return PluginJarFixture.writeInstallableJar(tempDir.resolve("candidates"),
                PLUGIN_ID + "-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
    }

    private void serveCatalogAndJar(String catalogXml, byte[] jarBytes) {
        byte[] catalogBytes = catalogXml.getBytes(StandardCharsets.UTF_8);
        handlerRef.set(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/plugins.xml".equals(path)) {
                respond(exchange, 200, catalogBytes, "application/xml; charset=UTF-8", "\"etag-1\"");
            } else if (path.startsWith("/releases/")) {
                respond(exchange, 200, jarBytes, "application/java-archive", null);
            } else {
                respond(exchange, 404, new byte[] { 1, 2, 3 }, "text/plain", null);
            }
        });
    }

    private void serveCatalogAndJars(String catalogXml, Map<String, byte[]> jarsByPath) {
        byte[] catalogBytes = catalogXml.getBytes(StandardCharsets.UTF_8);
        Map<String, byte[]> jars = Map.copyOf(jarsByPath);
        handlerRef.set(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/plugins.xml".equals(path)) {
                respond(exchange, 200, catalogBytes, "application/xml; charset=UTF-8", "\"etag-1\"");
            } else if (jars.containsKey(path)) {
                respond(exchange, 200, jars.get(path), "application/java-archive", null);
            } else {
                respond(exchange, 404, new byte[] { 1, 2, 3 }, "text/plain", null);
            }
        });
    }

    private Path candidateJar(String pluginId, String version, String dependencies) throws IOException {
        return PluginJarFixture.writeInstallableJar(
                tempDir.resolve("candidates"),
                pluginId + "-" + version + ".jar",
                pluginId,
                version,
                "https://girotodenis.github.io/" + pluginId + "/",
                dependencies);
    }

    private static String catalogXmlFor(Map<String, Path> jarsById) throws IOException {
        StringBuilder plugins = new StringBuilder();
        for (Map.Entry<String, Path> entry : jarsById.entrySet()) {
            String id = entry.getKey();
            Path jar = entry.getValue();
            plugins.append("  <plugin id=\"").append(id).append("\">\n")
                    .append("    <name>").append(id).append("</name>\n")
                    .append("    <version>1.0.0</version>\n")
                    .append("    <description>Plugin ").append(id).append("</description>\n")
                    .append("    <url>https://girotodenis.github.io/").append(id).append("/</url>\n")
                    .append("    <sha256>").append(PluginArtifactValidator.sha256(jar)).append("</sha256>\n")
                    .append("    <sizeBytes>").append(Files.size(jar)).append("</sizeBytes>\n")
                    .append("    <minAppVersion>0.0.1</minAppVersion>\n")
                    .append("  </plugin>\n");
        }
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <plugins schemaVersion="1">
                  <updatedAt>2026-12-15T12:00:00Z</updatedAt>
                %s</plugins>
                """.formatted(plugins);
    }

    private static String catalogXml(String version, String minAppVersion, String sha256, long sizeBytes) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <plugins schemaVersion="1">
                  <updatedAt>2026-12-15T12:00:00Z</updatedAt>
                  <plugin id="plugin-teste">
                    <name>Plugin Teste</name>
                    <version>%s</version>
                    <description>Plugin instalável de teste</description>
                    <url>https://girotodenis.github.io/plugin-teste/</url>
                    <sha256>%s</sha256>
                    <sizeBytes>%d</sizeBytes>
                    <minAppVersion>%s</minAppVersion>
                    <releaseNotes>Notas</releaseNotes>
                    <publishedAt>2026-12-15T12:00:00Z</publishedAt>
                  </plugin>
                </plugins>
                """.formatted(version, sha256, sizeBytes, minAppVersion);
    }

    private static String catalogFor(Path jar, String version) throws IOException {
        return catalogXml(version, "0.0.1", PluginArtifactValidator.sha256(jar), Files.size(jar));
    }

    private static void respond(
            HttpExchange exchange,
            int status,
            byte[] body,
            String contentType,
            String etag) throws IOException {
        if (contentType != null) {
            exchange.getResponseHeaders().add("Content-Type", contentType);
        }
        if (etag != null) {
            exchange.getResponseHeaders().add("ETag", etag);
        }
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static void awaitDone(CompletableFuture<Void> future) throws Exception {
        future.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
    }

    private static PluginUpdateException awaitFailure(CompletableFuture<Void> future) throws Exception {
        try {
            future.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            fail("Future deveria falhar com PluginUpdateException");
            return null;
        } catch (ExecutionException ex) {
            assertInstanceOf(PluginUpdateException.class, ex.getCause());
            return (PluginUpdateException) ex.getCause();
        }
    }

    private static void awaitCondition(BooleanSupplier condition, Duration timeout) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(25);
        }
        assertTrue(condition.getAsBoolean(), "Condição não satisfeita dentro do timeout");
    }

    private Plugin available(String pluginId) {
        return adapter.availablePlugins().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    private Plugin loaded(String pluginId) {
        return adapter.bundles().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    @Test
    void catalogWithNewVersionPublishesStatusAndNotifiesListeners() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        serveCatalogAndJar(catalogFor(candidate, "2.0.0"), Files.readAllBytes(candidate));
        newService();

        List<PluginUpdateStatus> notified = new CopyOnWriteArrayList<>();
        service.addListener(status -> {
            throw new IllegalStateException("falha simulada do listener");
        });
        service.addListener(notified::add);

        awaitDone(service.checkForUpdates(true));

        PluginUpdateStatus status = service.statusOf(PLUGIN_ID);
        assertNotNull(status);
        assertEquals(PLUGIN_ID, status.pluginId());
        assertEquals("1.0.0", status.installedVersion());
        assertEquals("2.0.0", status.latestVersion());
        assertTrue(status.updateAvailable());
        assertFalse(status.canRollback());
        assertTrue(status.rollbackVersions().isEmpty());
        assertNotNull(status.release());
        assertEquals("2.0.0", status.release().version());
        assertNotNull(status.lastCheckedAt());
        assertTrue(updateSettings.lastCheckedAt().isPresent());
        assertEquals(Map.of(PLUGIN_ID, status), service.statuses());
        assertEquals(1, notified.size());
        assertEquals(status, notified.get(0));
    }

    @Test
    void minAppVersionAboveCurrentDoesNotOfferUpdate() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        String xml = catalogXml("2.0.0", "99.0.0",
                PluginArtifactValidator.sha256(candidate), Files.size(candidate));
        serveCatalogAndJar(xml, Files.readAllBytes(candidate));
        newService();

        awaitDone(service.checkForUpdates(true));

        PluginUpdateStatus status = service.statusOf(PLUGIN_ID);
        assertNotNull(status);
        assertEquals("2.0.0", status.latestVersion());
        assertFalse(status.updateAvailable());

        PluginUpdateException error = awaitFailure(service.update(PLUGIN_ID, null));
        assertEquals(PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE, error.getErrorCode());
    }

    @Test
    void updateRejectedBeforeCatalogOrWithoutUpdate() throws Exception {
        installInitial("1.0.0");
        Path initial = paths.pluginsDir().resolve(PLUGIN_ID + "-1.0.0.jar");
        String sameVersionXml = catalogXml("1.0.0", "0.0.1",
                PluginArtifactValidator.sha256(initial), Files.size(initial));
        serveCatalogAndJar(sameVersionXml, Files.readAllBytes(initial));
        newService();

        PluginUpdateException beforeCheck = awaitFailure(service.update(PLUGIN_ID, null));
        assertEquals(PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE, beforeCheck.getErrorCode());

        awaitDone(service.checkForUpdates(true));
        assertFalse(service.statusOf(PLUGIN_ID).updateAvailable());

        PluginUpdateException noUpdate = awaitFailure(service.update(PLUGIN_ID, null));
        assertEquals(PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE, noUpdate.getErrorCode());
    }

    @Test
    void catalogListsUninstalledPluginsAndInstallInstallsFromCatalog() throws Exception {
        Path candidate = candidateJar("1.0.0");
        serveCatalogAndJar(catalogFor(candidate, "1.0.0"), Files.readAllBytes(candidate));
        newService();

        awaitDone(service.checkForUpdates(true));

        PluginUpdateStatus catalogStatus = service.statusOf(PLUGIN_ID);
        assertNotNull(catalogStatus);
        assertNull(catalogStatus.installedVersion());
        assertEquals("1.0.0", catalogStatus.latestVersion());
        assertFalse(catalogStatus.updateAvailable());
        assertNotNull(catalogStatus.release());
        assertEquals("Plugin Teste", catalogStatus.release().name());
        assertEquals("Plugin instalável de teste", catalogStatus.release().description());

        List<PluginUpdateStatus> notified = new CopyOnWriteArrayList<>();
        service.addListener(notified::add);
        List<DownloadProgress> progress = new CopyOnWriteArrayList<>();

        awaitDone(service.install(PLUGIN_ID, progress::add));

        Plugin installed = loaded(PLUGIN_ID);
        assertNotNull(installed);
        assertEquals("1.0.0", installed.getVersao());
        assertEquals("STARTED", installed.getState());
        assertTrue(Files.exists(paths.pluginsDir().resolve(PLUGIN_ID + "-1.0.0.jar")));
        assertFalse(Files.exists(paths.cacheDir().resolve(PLUGIN_ID + "-1.0.0.jar")));

        PluginUpdateStatus status = service.statusOf(PLUGIN_ID);
        assertEquals("1.0.0", status.installedVersion());
        assertFalse(status.updateAvailable());
        assertFalse(status.canRollback());
        assertTrue(status.rollbackVersions().isEmpty());
        assertFalse(notified.isEmpty());
        assertEquals("1.0.0", notified.get(notified.size() - 1).installedVersion());
        assertFalse(progress.isEmpty());
        assertEquals(100.0, progress.get(progress.size() - 1).percent());
    }

    @Test
    void installRejectsBeforeCatalogIncompatibleAndAlreadyInstalled() throws Exception {
        newService();

        PluginUpdateException beforeCheck = awaitFailure(service.install(PLUGIN_ID, null));
        assertEquals(PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE, beforeCheck.getErrorCode());

        Path candidate = candidateJar("1.0.0");
        String incompatibleXml = catalogXml("1.0.0", "99.0.0",
                PluginArtifactValidator.sha256(candidate), Files.size(candidate));
        serveCatalogAndJar(incompatibleXml, Files.readAllBytes(candidate));

        awaitDone(service.checkForUpdates(true));
        PluginUpdateException incompatible = awaitFailure(service.install(PLUGIN_ID, null));
        assertEquals(PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE, incompatible.getErrorCode());

        serveCatalogAndJar(catalogFor(candidate, "1.0.0"), Files.readAllBytes(candidate));
        awaitDone(service.checkForUpdates(true));
        awaitDone(service.install(PLUGIN_ID, null));

        PluginUpdateException duplicate = awaitFailure(service.install(PLUGIN_ID, null));
        assertEquals(PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE, duplicate.getErrorCode());
        assertEquals("1.0.0", loaded(PLUGIN_ID).getVersao());
    }

    @Test
    void installAutomaticallyInstallsMissingDependenciesRecursively() throws Exception {
        Path jarC = candidateJar("plugin-c", "1.0.0", null);
        Path jarB = candidateJar("plugin-b", "1.0.0", "plugin-c@>=1.0.0");
        Path jarA = candidateJar("plugin-a", "1.0.0", "plugin-b");
        Map<String, Path> jars = new LinkedHashMap<>();
        jars.put("plugin-a", jarA);
        jars.put("plugin-b", jarB);
        jars.put("plugin-c", jarC);
        Map<String, byte[]> jarBytes = new LinkedHashMap<>();
        for (Map.Entry<String, Path> entry : jars.entrySet()) {
            jarBytes.put("/releases/" + entry.getKey() + "-1.0.0.jar",
                    Files.readAllBytes(entry.getValue()));
        }
        serveCatalogAndJars(catalogXmlFor(jars), jarBytes);
        newService();

        awaitDone(service.checkForUpdates(true));
        awaitDone(service.install("plugin-a", null));

        assertNotNull(loaded("plugin-c"));
        assertNotNull(loaded("plugin-b"));
        assertNotNull(loaded("plugin-a"));
        assertEquals("STARTED", loaded("plugin-a").getState());
        assertEquals("1.0.0", service.statusOf("plugin-c").installedVersion());
        assertEquals("1.0.0", service.statusOf("plugin-b").installedVersion());
        assertEquals("1.0.0", service.statusOf("plugin-a").installedVersion());
        assertEquals(List.of(
                "before:plugin-c", "after:plugin-c",
                "before:plugin-b", "after:plugin-b",
                "before:plugin-a", "after:plugin-a"), hooks.events);
    }

    @Test
    void installFailsWhenRequiredDependencyIsNotInCatalog() throws Exception {
        Path jarA = candidateJar("plugin-a", "1.0.0", "plugin-ausente");
        Map<String, Path> jars = new LinkedHashMap<>();
        jars.put("plugin-a", jarA);
        serveCatalogAndJars(catalogXmlFor(jars),
                Map.of("/releases/plugin-a-1.0.0.jar", Files.readAllBytes(jarA)));
        newService();

        awaitDone(service.checkForUpdates(true));
        PluginUpdateException error = awaitFailure(service.install("plugin-a", null));

        assertEquals(PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE, error.getErrorCode());
        assertTrue(error.getMessage().contains("plugin-ausente"));
        assertNull(loaded("plugin-a"));
        assertNull(service.statusOf("plugin-a").installedVersion());
    }

    @Test
    void installFailsOnCircularDependencies() throws Exception {
        Path jarA = candidateJar("plugin-a", "1.0.0", "plugin-b");
        Path jarB = candidateJar("plugin-b", "1.0.0", "plugin-a");
        Map<String, Path> jars = new LinkedHashMap<>();
        jars.put("plugin-a", jarA);
        jars.put("plugin-b", jarB);
        Map<String, byte[]> jarBytes = new LinkedHashMap<>();
        for (Map.Entry<String, Path> entry : jars.entrySet()) {
            jarBytes.put("/releases/" + entry.getKey() + "-1.0.0.jar",
                    Files.readAllBytes(entry.getValue()));
        }
        serveCatalogAndJars(catalogXmlFor(jars), jarBytes);
        newService();

        awaitDone(service.checkForUpdates(true));
        PluginUpdateException error = awaitFailure(service.install("plugin-a", null));

        assertEquals(PluginUpdateErrorCode.INSTALL_FAILED, error.getErrorCode());
        assertTrue(error.getMessage().contains("circular"));
        assertNull(loaded("plugin-a"));
        assertNull(loaded("plugin-b"));
    }

    @Test
    void installSkipsOptionalMissingDependency() throws Exception {
        Path jarA = candidateJar("plugin-a", "1.0.0", "plugin-opcional?");
        Map<String, Path> jars = new LinkedHashMap<>();
        jars.put("plugin-a", jarA);
        serveCatalogAndJars(catalogXmlFor(jars),
                Map.of("/releases/plugin-a-1.0.0.jar", Files.readAllBytes(jarA)));
        newService();

        awaitDone(service.checkForUpdates(true));
        awaitDone(service.install("plugin-a", null));

        assertNotNull(loaded("plugin-a"));
        assertEquals("STARTED", loaded("plugin-a").getState());
    }

    @Test
    void updateActivePluginInstallsNewVersionUpdatesStatusAndHooks() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        serveCatalogAndJar(catalogFor(candidate, "2.0.0"), Files.readAllBytes(candidate));
        newService();

        awaitDone(service.checkForUpdates(true));
        List<PluginUpdateStatus> updates = new CopyOnWriteArrayList<>();
        service.addListener(updates::add);
        List<DownloadProgress> progress = new CopyOnWriteArrayList<>();

        awaitDone(service.update(PLUGIN_ID, progress::add));

        Plugin loaded = loaded(PLUGIN_ID);
        assertNotNull(loaded);
        assertEquals("2.0.0", loaded.getVersao());
        assertEquals("STARTED", loaded.getState());
        assertTrue(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar")));
        assertTrue(backupStore.find(PLUGIN_ID, "1.0.0").isPresent());
        assertFalse(Files.exists(paths.cacheDir().resolve("plugin-teste-2.0.0.jar")));

        PluginUpdateStatus status = service.statusOf(PLUGIN_ID);
        assertEquals("2.0.0", status.installedVersion());
        assertEquals("2.0.0", status.latestVersion());
        assertFalse(status.updateAvailable());
        assertTrue(status.canRollback());
        assertEquals(List.of("1.0.0"), status.rollbackVersions());

        assertFalse(updates.isEmpty());
        PluginUpdateStatus lastUpdate = updates.get(updates.size() - 1);
        assertEquals("2.0.0", lastUpdate.installedVersion());
        assertFalse(lastUpdate.updateAvailable());

        assertFalse(progress.isEmpty());
        DownloadProgress lastProgress = progress.get(progress.size() - 1);
        assertEquals(100.0, lastProgress.percent());

        assertEquals(List.of("before:" + PLUGIN_ID, "after:" + PLUGIN_ID), hooks.events);
        assertEquals(List.of(PLUGIN_ID), watcherSync.installedPlugins());
    }

    @Test
    void updateDisabledPluginKeepsItDisabled() throws Exception {
        installInitial("1.0.0");
        adapter.disablePlugin(PLUGIN_ID);
        assertTrue(adapter.isPluginDisabled(PLUGIN_ID));
        Path candidate = candidateJar("2.0.0");
        serveCatalogAndJar(catalogFor(candidate, "2.0.0"), Files.readAllBytes(candidate));
        newService();

        awaitDone(service.checkForUpdates(true));
        awaitDone(service.update(PLUGIN_ID, null));

        assertTrue(adapter.isPluginDisabled(PLUGIN_ID));
        Plugin available = available(PLUGIN_ID);
        assertNotNull(available);
        assertEquals("2.0.0", available.getVersao());
        assertFalse("STARTED".equalsIgnoreCase(available.getState()));
        assertTrue(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar")));
        PluginUpdateStatus status = service.statusOf(PLUGIN_ID);
        assertEquals("2.0.0", status.installedVersion());
        assertFalse(status.updateAvailable());
        assertEquals(List.of("1.0.0"), status.rollbackVersions());
    }

    @Test
    void updateFailsOnInvalidHashAndKeepsInstalledPlugin() throws Exception {
        Path candidate = candidateJar("2.0.0");
        assertUpdateFailure(PluginUpdateErrorCode.CHECKSUM_MISMATCH, "2.0.0", "0".repeat(64),
                Files.size(candidate), 200, Files.readAllBytes(candidate));
    }

    @Test
    void updateFailsOnHttp404AndKeepsInstalledPlugin() throws Exception {
        Path candidate = candidateJar("2.0.0");
        assertUpdateFailure(PluginUpdateErrorCode.DOWNLOAD_FAILED, "2.0.0",
                PluginArtifactValidator.sha256(candidate), Files.size(candidate),
                404, new byte[] { 1, 2, 3 });
    }

    @Test
    void updateFailsOnInvalidJarAndKeepsInstalledPlugin() throws Exception {
        byte[] invalidJar = "isto não é um jar".getBytes(StandardCharsets.UTF_8);
        assertUpdateFailure(PluginUpdateErrorCode.INVALID_ARTIFACT, "2.0.0",
                PluginJarFixture.sha256Hex(invalidJar), invalidJar.length, 200, invalidJar);
    }

    private void assertUpdateFailure(
            PluginUpdateErrorCode expected,
            String version,
            String sha256,
            long sizeBytes,
            int downloadStatus,
            byte[] downloadBody) throws Exception {
        installInitial("1.0.0");
        String xml = catalogXml(version, "0.0.1", sha256, sizeBytes);
        byte[] catalogBytes = xml.getBytes(StandardCharsets.UTF_8);
        handlerRef.set(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/plugins.xml".equals(path)) {
                respond(exchange, 200, catalogBytes, "application/xml; charset=UTF-8", null);
            } else {
                respond(exchange, downloadStatus, downloadBody, "application/java-archive", null);
            }
        });
        newService();

        awaitDone(service.checkForUpdates(true));
        PluginUpdateStatus before = service.statusOf(PLUGIN_ID);
        assertTrue(before.updateAvailable());

        PluginUpdateException error = awaitFailure(service.update(PLUGIN_ID, null));
        assertEquals(expected, error.getErrorCode());

        Plugin installed = loaded(PLUGIN_ID);
        assertNotNull(installed);
        assertEquals("1.0.0", installed.getVersao());
        assertEquals("STARTED", installed.getState());
        assertTrue(Files.exists(paths.pluginsDir().resolve("plugin-teste-1.0.0.jar")));
        assertFalse(Files.exists(paths.pluginsDir().resolve("plugin-teste-2.0.0.jar")));
        assertTrue(backupStore.versions(PLUGIN_ID).isEmpty());
        assertFalse(Files.exists(paths.cacheDir().resolve("plugin-teste-2.0.0.jar")));
        assertFalse(Files.exists(paths.cacheDir().resolve("plugin-teste-2.0.0.jar.part")));
        assertEquals(before, service.statusOf(PLUGIN_ID));
    }

    @Test
    void rollbackRestoresPreviousVersionOffersUpdateAndIsReversible() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        serveCatalogAndJar(catalogFor(candidate, "2.0.0"), Files.readAllBytes(candidate));
        newService();

        awaitDone(service.checkForUpdates(true));
        awaitDone(service.update(PLUGIN_ID, null));
        assertEquals("2.0.0", loaded(PLUGIN_ID).getVersao());

        PluginUpdateException unknown = awaitFailure(service.rollback(PLUGIN_ID, "9.9.9"));
        assertEquals(PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE, unknown.getErrorCode());
        assertEquals("2.0.0", loaded(PLUGIN_ID).getVersao());

        awaitDone(service.rollback(PLUGIN_ID, "1.0.0"));

        assertEquals("1.0.0", loaded(PLUGIN_ID).getVersao());
        assertEquals("STARTED", loaded(PLUGIN_ID).getState());
        PluginUpdateStatus status = service.statusOf(PLUGIN_ID);
        assertEquals("1.0.0", status.installedVersion());
        assertEquals("2.0.0", status.latestVersion());
        assertTrue(status.updateAvailable());
        assertTrue(status.canRollback());
        assertTrue(status.rollbackVersions().contains("2.0.0"));
        assertFalse(status.rollbackVersions().contains("1.0.0"));
        assertTrue(backupStore.find(PLUGIN_ID, "1.0.0").isPresent());
        assertTrue(backupStore.find(PLUGIN_ID, "2.0.0").isPresent());

        awaitDone(service.rollback(PLUGIN_ID, "2.0.0"));

        assertEquals("2.0.0", loaded(PLUGIN_ID).getVersao());
        PluginUpdateStatus redone = service.statusOf(PLUGIN_ID);
        assertFalse(redone.updateAvailable());
        assertTrue(redone.rollbackVersions().contains("1.0.0"));
    }

    @Test
    void offlineCatalogAutoCheckPreservesStatusAndManualCheckPropagatesError() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        serveCatalogAndJar(catalogFor(candidate, "2.0.0"), Files.readAllBytes(candidate));
        newService();

        awaitDone(service.checkForUpdates(true));
        PluginUpdateStatus initial = service.statusOf(PLUGIN_ID);
        assertTrue(initial.updateAvailable());

        handlerRef.set(exchange -> respond(exchange, 500, new byte[] { 1, 2, 3 }, "text/plain", null));

        awaitDone(service.checkForUpdates(false));
        assertEquals(initial, service.statusOf(PLUGIN_ID));

        PluginUpdateException error = awaitFailure(service.checkForUpdates(true));
        assertEquals(PluginUpdateErrorCode.CATALOG_UNAVAILABLE, error.getErrorCode());
        assertEquals(initial, service.statusOf(PLUGIN_ID));
    }

    @Test
    void setCatalogUrlPersistsClearsCacheAndStatusAndFetchesNewUrl() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        PluginRelease release = PluginJarFixture.release(candidate, PLUGIN_ID, "2.0.0",
                "https://girotodenis.github.io/plugin-teste/releases/plugin-teste-2.0.0.jar");
        PluginCatalog catalog = new PluginCatalog(1, Instant.parse("2026-12-15T12:00:00Z"), List.of(release));
        RecordingCatalogClient fakeClient = new RecordingCatalogClient(updateSettings, catalog);
        newService(fakeClient, downloader, installer);

        awaitDone(service.checkForUpdates(true));
        assertTrue(service.statusOf(PLUGIN_ID).updateAvailable());
        settingsService.set(PluginUpdateSettings.NAMESPACE,
                PluginUpdateSettings.KEY_CATALOG_ETAG, "\"etag-antigo\"");

        String newUrl = "https://girotodenis.github.io/novo/plugins.xml";
        fakeClient.beginBlocking();
        service.setCatalogUrl(newUrl);

        assertEquals(newUrl, updateSettings.persistedCatalogUrl());
        assertEquals(newUrl, service.getCatalogUrl());
        assertEquals("", updateSettings.etag());
        assertTrue(service.statuses().isEmpty());
        assertTrue(fakeClient.fetchStarted.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS));
        assertEquals(newUrl, fakeClient.fetchedUrl.get());
        assertEquals(1, fakeClient.invalidations.get());

        IllegalArgumentException invalid = assertThrows(IllegalArgumentException.class,
                () -> service.setCatalogUrl("ftp://invalido/catalogo.xml"));
        assertNotNull(invalid.getMessage());
        assertEquals(newUrl, updateSettings.persistedCatalogUrl());
        assertTrue(service.statuses().isEmpty());
        assertEquals(1, fakeClient.invalidations.get());

        fakeClient.allowFetch.countDown();
        awaitCondition(() -> service.statusOf(PLUGIN_ID) != null, TIMEOUT);
        assertTrue(service.statusOf(PLUGIN_ID).updateAvailable());
        assertEquals(newUrl, fakeClient.fetchedUrl.get());
    }

    @Test
    void concurrentChecksShareSameExecution() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        byte[] catalogBytes = catalogFor(candidate, "2.0.0").getBytes(StandardCharsets.UTF_8);
        CountDownLatch requestStarted = new CountDownLatch(1);
        CountDownLatch releaseResponse = new CountDownLatch(1);
        AtomicInteger requests = new AtomicInteger();
        handlerRef.set(exchange -> {
            if ("/plugins.xml".equals(exchange.getRequestURI().getPath())) {
                requests.incrementAndGet();
                requestStarted.countDown();
                try {
                    releaseResponse.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                respond(exchange, 200, catalogBytes, "application/xml; charset=UTF-8", null);
            } else {
                respond(exchange, 404, new byte[] { 1 }, "text/plain", null);
            }
        });
        newService();

        CompletableFuture<Void> first = service.checkForUpdates(true);
        assertTrue(requestStarted.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS));
        CompletableFuture<Void> second = service.checkForUpdates(false);
        assertSame(first, second);

        releaseResponse.countDown();
        awaitDone(first);
        assertEquals(1, requests.get());
        assertTrue(service.statusOf(PLUGIN_ID).updateAvailable());
    }

    @Test
    void concurrentUpdateIsRejectedWithOperationInProgress() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        byte[] catalogBytes = catalogFor(candidate, "2.0.0").getBytes(StandardCharsets.UTF_8);
        byte[] jarBytes = Files.readAllBytes(candidate);
        CountDownLatch downloadStarted = new CountDownLatch(1);
        CountDownLatch releaseDownload = new CountDownLatch(1);
        handlerRef.set(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/plugins.xml".equals(path)) {
                respond(exchange, 200, catalogBytes, "application/xml; charset=UTF-8", null);
            } else if (path.startsWith("/releases/")) {
                downloadStarted.countDown();
                try {
                    releaseDownload.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                respond(exchange, 200, jarBytes, "application/java-archive", null);
            } else {
                respond(exchange, 404, new byte[] { 1 }, "text/plain", null);
            }
        });
        newService();

        awaitDone(service.checkForUpdates(true));
        CompletableFuture<Void> first = service.update(PLUGIN_ID, null);
        assertTrue(downloadStarted.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS));

        PluginUpdateException rejected = awaitFailure(service.update(PLUGIN_ID, null));
        assertEquals(PluginUpdateErrorCode.OPERATION_IN_PROGRESS, rejected.getErrorCode());

        releaseDownload.countDown();
        awaitDone(first);
        assertEquals("2.0.0", loaded(PLUGIN_ID).getVersao());
    }

    @Test
    void startSchedulesChecksAndCloseShutsDownExecutors() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        serveCatalogAndJar(catalogFor(candidate, "2.0.0"), Files.readAllBytes(candidate));
        settingsService.set(PluginUpdateSettings.NAMESPACE,
                PluginUpdateSettings.KEY_UPDATE_INTERVAL_HOURS, "6");
        newService();

        service.start();
        service.start();

        assertEquals(1, scheduler.scheduleCalls.get());
        assertEquals(DefaultPluginUpdateService.INITIAL_CHECK_DELAY_SECONDS, scheduler.initialDelay);
        assertEquals(TimeUnit.HOURS.toSeconds(6), scheduler.delay);
        assertEquals(TimeUnit.SECONDS, scheduler.unit);
        awaitCondition(() -> service.statusOf(PLUGIN_ID) != null, Duration.ofSeconds(4));
        assertTrue(service.statusOf(PLUGIN_ID).updateAvailable());

        service.close();
        service.close();

        assertTrue(scheduler.isShutdown());
        assertTrue(workExecutor.isShutdown());
        service.start();
        assertEquals(1, scheduler.scheduleCalls.get());
    }

    @Test
    void startRespectsAutoCheckDisabled() {
        settingsService.set(PluginUpdateSettings.NAMESPACE,
                PluginUpdateSettings.KEY_UPDATE_AUTO_CHECK, "false");
        newService();

        service.start();

        assertEquals(0, scheduler.scheduleCalls.get());
        assertFalse(scheduler.isShutdown());
        service.close();
        assertTrue(scheduler.isShutdown());
    }

    @Test
    void catalogoMinimoV2CarregaMetadadosDoPluginXmlEPermiteAtualizar() throws Exception {
        installInitial("1.0.0");
        Path candidate = candidateJar("2.0.0");
        String sha256 = PluginArtifactValidator.sha256(candidate);
        long size = Files.size(candidate);
        byte[] jarBytes = Files.readAllBytes(candidate);
        handlerRef.set(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/plugins.xml".equals(path)) {
                String xml = """
                        <?xml version="1.0" encoding="UTF-8"?>
                        <plugins schemaVersion="2">
                          <updatedAt>2026-12-15T12:00:00Z</updatedAt>
                          <plugin id="plugin-teste">
                            <name>Plugin Teste</name>
                            <description>Plugin instalável de teste</description>
                            <url>%s/plugin-teste/</url>
                          </plugin>
                        </plugins>
                        """.formatted(baseUrl);
                respond(exchange, 200, xml.getBytes(StandardCharsets.UTF_8),
                        "application/xml; charset=UTF-8", "\"etag-1\"");
            } else if ("/plugin-teste/plugin.xml".equals(path)) {
                String metadata = """
                        <?xml version="1.0" encoding="UTF-8"?>
                        <plugin id="plugin-teste">
                          <name>Plugin Teste</name>
                          <version>2.0.0</version>
                          <description>Plugin instalável de teste</description>
                          <release version="2.0.0" publishedAt="2026-12-15T12:00:00Z">
                            <sha256>%s</sha256>
                            <sizeBytes>%d</sizeBytes>
                            <minAppVersion>0.0.1</minAppVersion>
                            <notes>Notas</notes>
                          </release>
                        </plugin>
                        """.formatted(sha256, size);
                respond(exchange, 200, metadata.getBytes(StandardCharsets.UTF_8),
                        "application/xml; charset=UTF-8", "\"meta-1\"");
            } else if (path.startsWith("/releases/")) {
                respond(exchange, 200, jarBytes, "application/java-archive", null);
            } else {
                respond(exchange, 404, new byte[] { 1 }, "text/plain", null);
            }
        });
        newService();

        awaitDone(service.checkForUpdates(true));
        PluginUpdateStatus status = service.statusOf(PLUGIN_ID);
        assertNotNull(status);
        assertEquals("2.0.0", status.latestVersion());
        assertTrue(status.updateAvailable());
        assertEquals("Plugin Teste", status.release().name());
        assertEquals("Plugin instalável de teste", status.release().description());
        assertEquals("Notas", status.release().notes());

        awaitDone(service.update(PLUGIN_ID, null));
        assertEquals("2.0.0", loaded(PLUGIN_ID).getVersao());
        assertFalse(service.statusOf(PLUGIN_ID).updateAvailable());
    }

    private static final class LocalDownloader extends PluginDownloader {

        private final String baseUrl;

        private LocalDownloader(
                PluginUpdatePaths paths,
                HttpClient httpClient,
                int maxJarBytes,
                Duration requestTimeout,
                boolean allowLocalHttp,
                String baseUrl) {
            super(paths, httpClient, maxJarBytes, requestTimeout, allowLocalHttp);
            this.baseUrl = baseUrl;
        }

        @Override
        public DownloadedArtifact download(PluginRelease release, Consumer<DownloadProgress> progress) {
            PluginRelease local = new PluginRelease(
                    release.pluginId(),
                    release.version(),
                    release.minAppVersion(),
                    release.pageUrl(),
                    baseUrl + "/releases/" + release.pluginId() + "-" + release.version() + ".jar",
                    release.sha256(),
                    release.sizeBytes(),
                    release.notes(),
                    release.publishedAt());
            return super.download(local, progress);
        }
    }

    private static final class RecordingCatalogClient extends PluginCatalogClient {

        private final PluginUpdateSettings settings;
        private final PluginCatalog catalog;
        private final AtomicInteger invalidations = new AtomicInteger();
        private final AtomicReference<String> fetchedUrl = new AtomicReference<>();
        private final AtomicBoolean block = new AtomicBoolean();
        private volatile CountDownLatch fetchStarted;
        private volatile CountDownLatch allowFetch;

        private RecordingCatalogClient(PluginUpdateSettings settings, PluginCatalog catalog) {
            super(settings);
            this.settings = settings;
            this.catalog = catalog;
        }

        private void beginBlocking() {
            fetchStarted = new CountDownLatch(1);
            allowFetch = new CountDownLatch(1);
            block.set(true);
        }

        @Override
        public PluginCatalog fetch() {
            fetchedUrl.set(settings.rawCatalogUrl());
            if (block.get()) {
                CountDownLatch started = fetchStarted;
                if (started != null) {
                    started.countDown();
                }
                CountDownLatch allow = allowFetch;
                if (allow != null) {
                    try {
                        allow.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
            return catalog;
        }

        @Override
        public synchronized void invalidateCache() {
            invalidations.incrementAndGet();
            super.invalidateCache();
        }
    }

    private static final class RecordingScheduler extends ScheduledThreadPoolExecutor {

        private final AtomicInteger scheduleCalls = new AtomicInteger();
        private volatile long initialDelay = -1;
        private volatile long delay = -1;
        private volatile TimeUnit unit;

        private RecordingScheduler() {
            super(1);
        }

        @Override
        public ScheduledFuture<?> scheduleWithFixedDelay(
                Runnable command,
                long initialDelay,
                long delay,
                TimeUnit unit) {
            this.initialDelay = initialDelay;
            this.delay = delay;
            this.unit = unit;
            scheduleCalls.incrementAndGet();
            return super.scheduleWithFixedDelay(command, initialDelay, delay, unit);
        }
    }

    private static final class RecordingHooks implements PluginUiHooks {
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
        private final Map<String, Path> installed = new ConcurrentHashMap<>();

        @Override
        public void onExternalInstall(String pluginId, Path jar) {
            installed.put(pluginId, jar);
        }

        private List<String> installedPlugins() {
            return new ArrayList<>(installed.keySet());
        }
    }
}
