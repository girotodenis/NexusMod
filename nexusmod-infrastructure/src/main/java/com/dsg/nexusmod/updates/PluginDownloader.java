package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Download seguro de JARs de plugins com streaming para {@code .part},
 * validação de tamanho/SHA-256, redirects revalidados e progresso.
 */
public class PluginDownloader {

    public static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(30);
    public static final int MAX_REDIRECTS = 5;

    public static final long PROGRESS_BYTES_INTERVAL = 64L * 1024;
    public static final long PROGRESS_TIME_INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(100);

    private static final Logger log = LoggerFactory.getLogger(PluginDownloader.class);
    private static final String USER_AGENT = "NexusMod-Updater/1";
    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");

    private final PluginUpdatePaths paths;
    private final HttpClient httpClient;
    private final int maxJarBytes;
    private final Duration requestTimeout;
    private final boolean allowLocalHttp;

    public PluginDownloader(PluginUpdatePaths paths, HttpClient httpClient, int maxJarBytes) {
        this(paths, httpClient, maxJarBytes, DEFAULT_REQUEST_TIMEOUT, false);
    }

    PluginDownloader(
            PluginUpdatePaths paths,
            HttpClient httpClient,
            int maxJarBytes,
            Duration requestTimeout,
            boolean allowLocalHttp) {
        this.paths = Objects.requireNonNull(paths, "paths");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
        if (maxJarBytes <= 0) {
            throw new IllegalArgumentException("maxJarBytes deve ser positivo");
        }
        this.maxJarBytes = maxJarBytes;
        this.requestTimeout = Objects.requireNonNull(requestTimeout, "requestTimeout");
        this.allowLocalHttp = allowLocalHttp;
    }

    /**
     * Baixa o JAR do release de forma sincronizada; deve ser chamado fora da
     * EDT. Só promove {@code .part} para o arquivo final após validar tamanho e
     * SHA-256. Em qualquer falha/cancelamento o {@code .part} é removido.
     */
    public DownloadedArtifact download(PluginRelease release, Consumer<DownloadProgress> progress) {
        if (release == null) {
            throw new PluginUpdateException(PluginUpdateErrorCode.DOWNLOAD_FAILED, "Release não informado");
        }
        String pluginId = PluginUpdatePaths.sanitizePluginId(release.pluginId());
        String version = PluginUpdatePaths.sanitizeVersion(release.version());
        long expectedSize = release.sizeBytes();
        if (expectedSize <= 0) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.SIZE_MISMATCH,
                    "Tamanho esperado do JAR inválido");
        }
        if (expectedSize > maxJarBytes) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.DOWNLOAD_TOO_LARGE,
                    "JAR excede o limite de " + maxJarBytes + " bytes");
        }
        String expectedHash = requireExpectedHash(release.sha256());
        boolean local = allowLocalHttp && isLocalHttpUrl(release.downloadUrl());
        URI initialUri = resolveInitialUri(release.downloadUrl(), local);

        paths.ensureDirectories();
        Path cacheDir = paths.cacheDir();
        String baseName = pluginId + "-" + version + ".jar";
        Path part = cacheDir.resolve(baseName + ".part");
        Path finalPath = cacheDir.resolve(baseName);

        try {
            Files.deleteIfExists(part);
            downloadToPart(initialUri, local, part, release, expectedHash, progress);
            PluginUpdatePaths.moveAtomically(part, finalPath);
            notifyProgress(progress, expectedSize, expectedSize, 100.0);
            return new DownloadedArtifact(finalPath, expectedSize, expectedHash);
        } catch (PluginUpdateException ex) {
            deleteQuietly(part);
            throw ex;
        } catch (IOException ex) {
            deleteQuietly(part);
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.DOWNLOAD_FAILED,
                    "Falha ao baixar o plugin",
                    ex);
        } catch (RuntimeException ex) {
            deleteQuietly(part);
            throw ex;
        }
    }

    /**
     * Remove arquivos temporários ({@code *.part}, {@code *.tmp}) do cache.
     */
    public void cleanupCache() {
        Path cacheDir = paths.cacheDir();
        if (!Files.isDirectory(cacheDir)) {
            return;
        }
        try (Stream<Path> files = Files.list(cacheDir)) {
            files.filter(Files::isRegularFile)
                    .filter(PluginDownloader::isTemporaryFile)
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ex) {
                            log.warn("Falha ao remover temporário do cache: {}", path.getFileName());
                        }
                    });
        } catch (IOException ex) {
            log.warn("Falha ao limpar o cache de plugins", ex);
        }
    }

    private void downloadToPart(
            URI initialUri,
            boolean local,
            Path part,
            PluginRelease release,
            String expectedHash,
            Consumer<DownloadProgress> progress) {
        long expectedSize = release.sizeBytes();
        try {
            HttpResponse<InputStream> response = sendFollowingRedirects(initialUri, local);
            long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
            if (contentLength > maxJarBytes) {
                closeQuietly(response.body());
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.DOWNLOAD_TOO_LARGE,
                        "JAR excede o limite de " + maxJarBytes + " bytes");
            }
            if (contentLength >= 0 && contentLength != expectedSize) {
                closeQuietly(response.body());
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.SIZE_MISMATCH,
                        "Tamanho do JAR divergente do catálogo");
            }

            MessageDigest digest = newSha256();
            long total = 0;
            long lastReportedBytes = 0;
            long lastReportedNanos = System.nanoTime();
            try (InputStream body = response.body();
                    OutputStream out = Files.newOutputStream(part,
                            StandardOpenOption.CREATE,
                            StandardOpenOption.TRUNCATE_EXISTING,
                            StandardOpenOption.WRITE)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = body.read(buffer)) != -1) {
                    if (read == 0) {
                        continue;
                    }
                    total += read;
                    if (total > maxJarBytes) {
                        throw new PluginUpdateException(
                                PluginUpdateErrorCode.DOWNLOAD_TOO_LARGE,
                                "JAR excede o limite de " + maxJarBytes + " bytes");
                    }
                    if (total > expectedSize) {
                        throw new PluginUpdateException(
                                PluginUpdateErrorCode.SIZE_MISMATCH,
                                "Tamanho do JAR divergente do catálogo");
                    }
                    out.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                    long now = System.nanoTime();
                    if (total - lastReportedBytes >= PROGRESS_BYTES_INTERVAL
                            || now - lastReportedNanos >= PROGRESS_TIME_INTERVAL_NANOS) {
                        notifyProgress(progress, total, expectedSize, percent(total, expectedSize));
                        lastReportedBytes = total;
                        lastReportedNanos = now;
                    }
                }
            }
            if (total != expectedSize) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.SIZE_MISMATCH,
                        "Tamanho do JAR divergente do catálogo");
            }
            String actualHash = PluginArtifactValidator.toHex(digest.digest());
            if (!actualHash.equalsIgnoreCase(expectedHash)) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.CHECKSUM_MISMATCH,
                        "SHA-256 do JAR divergente do catálogo");
            }
        } catch (PluginUpdateException ex) {
            throw ex;
        } catch (HttpTimeoutException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.DOWNLOAD_FAILED,
                    "Tempo esgotado ao baixar o plugin",
                    ex);
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.DOWNLOAD_FAILED,
                    "Falha de rede ao baixar o plugin",
                    ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.DOWNLOAD_FAILED,
                    "Download do plugin interrompido",
                    ex);
        }
    }

    private HttpResponse<InputStream> sendFollowingRedirects(URI initialUri, boolean local)
            throws IOException, InterruptedException {
        URI current = initialUri;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            validateUri(current, local);
            HttpRequest request = HttpRequest.newBuilder(current)
                    .timeout(requestTimeout)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/java-archive, application/octet-stream, */*")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofInputStream());
            int status = response.statusCode();
            if (isRedirect(status)) {
                String location = response.headers().firstValue("Location").orElse(null);
                closeQuietly(response.body());
                if (location == null || location.isBlank()) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.DOWNLOAD_FAILED,
                            "Redirecionamento sem Location (HTTP " + status + ")");
                }
                if (hop == MAX_REDIRECTS) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.DOWNLOAD_FAILED,
                            "Excesso de redirecionamentos no download");
                }
                URI next;
                try {
                    next = current.resolve(location.trim());
                } catch (IllegalArgumentException ex) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.DOWNLOAD_FAILED,
                            "Redirecionamento com URL inválida",
                            ex);
                }
                next = upgradeRedirectUri(next);
                validateUri(next, local);
                current = next;
                continue;
            }
            try {
                validateUri(response.uri(), local);
            } catch (RuntimeException ex) {
                closeQuietly(response.body());
                throw ex;
            }
            if (status != 200) {
                closeQuietly(response.body());
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.DOWNLOAD_FAILED,
                        "Falha ao baixar o plugin (HTTP " + status + ")");
            }
            return response;
        }
        throw new PluginUpdateException(
                PluginUpdateErrorCode.DOWNLOAD_FAILED,
                "Excesso de redirecionamentos no download");
    }

    static URI upgradeRedirectUri(URI uri) {
        if (uri == null || uri.getScheme() == null || !"http".equalsIgnoreCase(uri.getScheme())) {
            return uri;
        }
        String host = uri.getHost();
        if (uri.getRawUserInfo() != null || host == null || !PluginUpdateUrls.isAllowedHost(host)) {
            return uri;
        }
        StringBuilder upgraded = new StringBuilder("https://").append(uri.getRawAuthority());
        String path = uri.getRawPath();
        upgraded.append(path == null || path.isEmpty() ? "/" : path);
        if (uri.getRawQuery() != null) {
            upgraded.append('?').append(uri.getRawQuery());
        }
        return URI.create(upgraded.toString());
    }

    private void validateUri(URI uri, boolean local) {
        if (uri == null) {
            throw new PluginUpdateException(PluginUpdateErrorCode.DOWNLOAD_FAILED, "URL de download inválida");
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (uri.getRawUserInfo() != null || host == null || host.isBlank()) {
            throw new PluginUpdateException(PluginUpdateErrorCode.DOWNLOAD_FAILED, "URL de download inválida");
        }
        if (local) {
            boolean validScheme = "https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
            if (!validScheme || !PluginUpdateUrls.isLoopbackHost(host)) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.DOWNLOAD_FAILED,
                        "Host de download não permitido");
            }
            return;
        }
        if (!"https".equalsIgnoreCase(scheme) || !PluginUpdateUrls.isAllowedHost(host)) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.DOWNLOAD_FAILED,
                    "URL de download inválida ou host não permitido");
        }
    }

    private URI resolveInitialUri(String downloadUrl, boolean local) {
        if (downloadUrl == null || downloadUrl.isBlank()) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.DOWNLOAD_FAILED,
                    "URL de download não informada");
        }
        try {
            if (local) {
                URI uri = new URI(downloadUrl.trim());
                validateUri(uri, true);
                return uri;
            }
            String normalized = PluginUpdateUrls.normalizeDownloadUrl(downloadUrl);
            URI uri = URI.create(normalized);
            validateUri(uri, false);
            return uri;
        } catch (URISyntaxException | IllegalArgumentException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.DOWNLOAD_FAILED,
                    "URL de download inválida ou host não permitido",
                    ex);
        }
    }

    private static String requireExpectedHash(String value) {
        if (value == null || !SHA256.matcher(value.trim()).matches()) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CHECKSUM_MISMATCH,
                    "SHA-256 esperado inválido");
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static void notifyProgress(
            Consumer<DownloadProgress> progress,
            long bytesRead,
            long totalBytes,
            double percent) {
        if (progress == null) {
            return;
        }
        try {
            progress.accept(new DownloadProgress(bytesRead, totalBytes, percent));
        } catch (RuntimeException ex) {
            log.debug("Listener de progresso do download lançou exceção", ex);
        }
    }

    private static double percent(long bytesRead, long totalBytes) {
        if (totalBytes <= 0) {
            return 100.0;
        }
        double value = (bytesRead * 100.0) / totalBytes;
        return Math.max(0.0, Math.min(100.0, value));
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 não disponível", ex);
        }
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private static boolean isLocalHttpUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return false;
        }
        try {
            URI uri = new URI(rawUrl.trim());
            return "http".equalsIgnoreCase(uri.getScheme())
                    && PluginUpdateUrls.isLoopbackHost(uri.getHost())
                    && uri.getRawUserInfo() == null;
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    private static boolean isTemporaryFile(Path path) {
        String name = path.getFileName().toString();
        return name.endsWith(".part")
                || name.endsWith(".tmp")
                || name.startsWith(".tmp-")
                || name.startsWith(".download-");
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.debug("Falha ao remover arquivo temporário de download: {}", path.getFileName());
        }
    }

    private static void closeQuietly(InputStream stream) {
        if (stream == null) {
            return;
        }
        try {
            stream.close();
        } catch (IOException ex) {
            log.debug("Falha ao fechar stream de resposta HTTP", ex);
        }
    }

    public record DownloadedArtifact(Path path, long sizeBytes, String sha256) {
    }
}
