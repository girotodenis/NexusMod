package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

class PluginDownloaderTest {

    private static final String PLUGIN_ID = "plugin-teste";
    private static final String VERSION = "1.0.0";
    private static final int MAX_JAR_BYTES = (int) PluginUpdateSettings.MAX_JAR_BYTES;

    @TempDir
    Path tempDir;

    private PluginUpdatePaths paths;
    private HttpServer server;
    private ExecutorService executor;
    private String baseUrl;

    @BeforeEach
    void setUp() {
        paths = new PluginUpdatePaths(tempDir.resolve("home"));
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    private void startServer(HttpHandler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newFixedThreadPool(4);
        server.setExecutor(executor);
        server.createContext("/", handler);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private PluginDownloader newDownloader(int maxJarBytes) {
        return newDownloader(maxJarBytes, Duration.ofSeconds(3));
    }

    private PluginDownloader newDownloader(int maxJarBytes, Duration requestTimeout) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        return new PluginDownloader(paths, client, maxJarBytes, requestTimeout, true);
    }

    private static void respond(HttpExchange exchange, int status, byte[] body, String location) throws IOException {
        if (location != null) {
            exchange.getResponseHeaders().add("Location", location);
        }
        exchange.getResponseHeaders().add("Content-Type", "application/java-archive");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static void respondChunked(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.getResponseHeaders().add("Content-Type", "application/java-archive");
        exchange.sendResponseHeaders(status, 0);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static PluginRelease release(String downloadUrl, byte[] payload) {
        long size = payload == null ? 1024 : payload.length;
        String sha = payload == null ? "a".repeat(64) : PluginJarFixture.sha256Hex(payload);
        return new PluginRelease(
                PLUGIN_ID,
                VERSION,
                "0.0.1",
                "https://girotodenis.github.io/plugin-teste/",
                downloadUrl,
                sha,
                size,
                "Notas",
                Instant.parse("2026-12-15T12:00:00Z"));
    }

    private static byte[] artifactBytes(int size) {
        byte[] bytes = new byte[size];
        for (int i = 0; i < size; i++) {
            bytes[i] = (byte) (i * 31 + 7);
        }
        return bytes;
    }

    private Path finalPath() {
        return paths.cacheDir().resolve(PLUGIN_ID + "-" + VERSION + ".jar");
    }

    private Path partPath() {
        return paths.cacheDir().resolve(PLUGIN_ID + "-" + VERSION + ".jar.part");
    }

    private void assertNoCacheLeftovers() throws IOException {
        assertFalse(Files.exists(partPath()), ".part não deveria existir");
        assertFalse(Files.exists(finalPath()), "arquivo final não deveria existir");
        if (!Files.isDirectory(paths.cacheDir())) {
            return;
        }
        try (Stream<Path> files = Files.list(paths.cacheDir())) {
            assertEquals(List.of(), files.toList(), "cache deveria estar vazio após falha");
        }
    }

    @Test
    void downloadPromotesPartToFinalAndReports100Percent() throws IOException {
        byte[] payload = artifactBytes(200_000);
        startServer(exchange -> respond(exchange, 200, payload, null));
        PluginRelease release = release(baseUrl + "/releases/plugin-teste-1.0.0.jar", payload);
        List<DownloadProgress> events = new ArrayList<>();

        PluginDownloader.DownloadedArtifact artifact = newDownloader(MAX_JAR_BYTES)
                .download(release, events::add);

        assertEquals(finalPath(), artifact.path());
        assertTrue(Files.isRegularFile(artifact.path()));
        assertFalse(Files.exists(partPath()));
        assertEquals(payload.length, artifact.sizeBytes());
        assertEquals(PluginJarFixture.sha256Hex(payload), artifact.sha256());
        assertArrayEquals(payload, Files.readAllBytes(artifact.path()));

        assertFalse(events.isEmpty());
        DownloadProgress last = events.get(events.size() - 1);
        assertEquals(100.0, last.percent());
        assertEquals(payload.length, last.bytesRead());
        assertEquals(payload.length, last.totalBytes());
        for (int i = 1; i < events.size(); i++) {
            assertTrue(events.get(i).bytesRead() >= events.get(i - 1).bytesRead());
            assertTrue(events.get(i).percent() >= events.get(i - 1).percent());
        }
    }

    @Test
    void downloadFailsOnHttpErrorAndLeavesNoCacheFiles() throws IOException {
        byte[] payload = artifactBytes(1024);
        for (int status : List.of(404, 500)) {
            startServer(exchange -> respond(exchange, status, new byte[] { 1, 2, 3 }, null));
            PluginRelease release = release(baseUrl + "/releases/plugin-teste-1.0.0.jar", payload);

            PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                    () -> newDownloader(MAX_JAR_BYTES).download(release, null));
            assertEquals(PluginUpdateErrorCode.DOWNLOAD_FAILED, ex.getErrorCode());
            assertNoCacheLeftovers();
            tearDown();
        }
    }

    @Test
    void downloadTimeoutFailsAndLeavesNoCacheFiles() throws IOException {
        startServer(exchange -> {
            try {
                Thread.sleep(2000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        PluginRelease release = release(baseUrl + "/releases/plugin-teste-1.0.0.jar", artifactBytes(1024));

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> newDownloader(MAX_JAR_BYTES, Duration.ofMillis(250))
                        .download(release, null));
        assertEquals(PluginUpdateErrorCode.DOWNLOAD_FAILED, ex.getErrorCode());
        assertNoCacheLeftovers();
    }

    @Test
    void downloadFailsOnWrongHashAndLeavesNoCacheFiles() throws IOException {
        byte[] payload = artifactBytes(4096);
        startServer(exchange -> respond(exchange, 200, payload, null));
        PluginRelease release = PluginJarFixture.withSha(
                release(baseUrl + "/releases/plugin-teste-1.0.0.jar", payload),
                "0".repeat(64));

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> newDownloader(MAX_JAR_BYTES).download(release, null));
        assertEquals(PluginUpdateErrorCode.CHECKSUM_MISMATCH, ex.getErrorCode());
        assertNoCacheLeftovers();
    }

    @Test
    void downloadFailsOnWrongSizeAndLeavesNoCacheFiles() throws IOException {
        byte[] payload = artifactBytes(4096);
        startServer(exchange -> respondChunked(exchange, 200, payload));

        for (long delta : List.of(10L, -10L)) {
            PluginRelease base = release(baseUrl + "/releases/plugin-teste-1.0.0.jar", payload);
            PluginRelease release = PluginJarFixture.withSize(base, base.sizeBytes() + delta);

            PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                    () -> newDownloader(MAX_JAR_BYTES).download(release, null));
            assertEquals(PluginUpdateErrorCode.SIZE_MISMATCH, ex.getErrorCode());
            assertNoCacheLeftovers();
        }
    }

    @Test
    void downloadRejectsPayloadAboveLimitAndLeavesNoCacheFiles() throws IOException {
        byte[] payload = artifactBytes(4096);
        startServer(exchange -> respond(exchange, 200, payload, null));
        PluginRelease release = release(baseUrl + "/releases/plugin-teste-1.0.0.jar", payload);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> newDownloader(payload.length - 1).download(release, null));
        assertEquals(PluginUpdateErrorCode.DOWNLOAD_TOO_LARGE, ex.getErrorCode());
        assertNoCacheLeftovers();
    }

    @Test
    void downloadFollowsAllowedRedirect() throws IOException {
        byte[] payload = artifactBytes(8192);
        startServer(exchange -> {
            if ("/redirect".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 302, new byte[0], "/releases/plugin-teste-1.0.0.jar");
            } else {
                respond(exchange, 200, payload, null);
            }
        });
        PluginRelease release = release(baseUrl + "/redirect", payload);

        PluginDownloader.DownloadedArtifact artifact = newDownloader(MAX_JAR_BYTES)
                .download(release, null);

        assertEquals(finalPath(), artifact.path());
        assertArrayEquals(payload, Files.readAllBytes(artifact.path()));
        assertFalse(Files.exists(partPath()));
    }

    @Test
    void redirecionamentoHttpDeHostPermitidoEhElevadoParaHttps() {
        URI upgraded = PluginDownloader.upgradeRedirectUri(URI.create(
                "http://6271798ma.com.br/plugin-renda/releases/renda-plugin-1.0.0.jar"));
        assertEquals(
                "https://6271798ma.com.br/plugin-renda/releases/renda-plugin-1.0.0.jar",
                upgraded.toString());

        URI forbidden = URI.create("http://evil.example.com/plugin.jar");
        assertEquals(forbidden, PluginDownloader.upgradeRedirectUri(forbidden));
        URI credentials = URI.create("http://user:pass@6271798ma.com.br/plugin.jar");
        assertEquals(credentials, PluginDownloader.upgradeRedirectUri(credentials));
    }

    @Test
    void downloadRejectsRedirectToForbiddenHost() throws IOException {
        byte[] payload = artifactBytes(1024);
        startServer(exchange -> respond(exchange, 302, new byte[0],
                "https://evil.example.com/plugin-teste-1.0.0.jar"));
        PluginRelease release = release(baseUrl + "/redirect", payload);

        PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                () -> newDownloader(MAX_JAR_BYTES).download(release, null));
        assertEquals(PluginUpdateErrorCode.DOWNLOAD_FAILED, ex.getErrorCode());
        assertNoCacheLeftovers();
    }

    @Test
    void downloadRejectsNonHttpsAndForbiddenHostUrls() throws IOException {
        byte[] payload = artifactBytes(1024);
        for (String url : List.of(
                "http://github.com/plugins/plugin-teste-1.0.0.jar",
                "https://evil.example.com/plugins/plugin-teste-1.0.0.jar")) {
            PluginRelease release = release(url, payload);

            PluginUpdateException ex = assertThrows(PluginUpdateException.class,
                    () -> newDownloader(MAX_JAR_BYTES).download(release, null));
            assertEquals(PluginUpdateErrorCode.DOWNLOAD_FAILED, ex.getErrorCode());
            assertNoCacheLeftovers();
        }
    }

    @Test
    void cleanupCacheRemovesTemporaryFilesOnly() throws IOException {
        Files.createDirectories(paths.cacheDir());
        Path part = paths.cacheDir().resolve("plugin-a-1.0.0.jar.part");
        Path tmp = paths.cacheDir().resolve("other.tmp");
        Path hiddenTmp = paths.cacheDir().resolve(".tmp-backup");
        Path cachedJar = paths.cacheDir().resolve("plugin-a-1.0.0.jar");
        Files.writeString(part, "partial");
        Files.writeString(tmp, "tmp");
        Files.writeString(hiddenTmp, "hidden");
        Files.writeString(cachedJar, "jar");

        newDownloader(MAX_JAR_BYTES).cleanupCache();

        assertFalse(Files.exists(part));
        assertFalse(Files.exists(tmp));
        assertFalse(Files.exists(hiddenTmp));
        assertTrue(Files.exists(cachedJar));
    }
}
