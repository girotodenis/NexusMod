package com.dsg.nexusmod.updates;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cliente HTTP do catálogo XML e dos metadados {@code plugin.xml} de cada
 * plugin, com cache {@code ETag}, timeouts e limite de corpo. Nenhuma operação
 * de rede acontece no construtor.
 */
public class PluginCatalogClient {

    public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
    public static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(30);
    public static final int DEFAULT_MAX_BODY_BYTES = PluginUpdateSettings.MAX_CATALOG_XML_BYTES;
    static final String METADATA_FILE_NAME = "plugin.xml";

    private static final Logger log = LoggerFactory.getLogger(PluginCatalogClient.class);
    private static final String USER_AGENT = "NexusMod-Updater/1";

    private final PluginUpdateSettings settings;
    private final HttpClient httpClient;
    private final Duration requestTimeout;
    private final int maxBodyBytes;
    private final boolean allowLocalHttp;
    private final Map<String, CachedMetadata> metadataCache = new HashMap<>();

    private ParsedCatalog cachedEntries;
    private PluginCatalog cachedCatalog;
    private String lastUrl;

    public PluginCatalogClient(PluginUpdateSettings settings) {
        this(settings,
                HttpClient.newBuilder()
                        .connectTimeout(DEFAULT_CONNECT_TIMEOUT)
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .build(),
                DEFAULT_REQUEST_TIMEOUT,
                DEFAULT_MAX_BODY_BYTES,
                false);
    }

    public PluginCatalogClient(PluginUpdateSettings settings, HttpClient httpClient) {
        this(settings, httpClient, DEFAULT_REQUEST_TIMEOUT, DEFAULT_MAX_BODY_BYTES, false);
    }

    public PluginCatalogClient(
            PluginUpdateSettings settings,
            Duration connectTimeout,
            Duration requestTimeout,
            int maxBodyBytes) {
        this(settings,
                HttpClient.newBuilder()
                        .connectTimeout(Objects.requireNonNull(connectTimeout, "connectTimeout"))
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .build(),
                requestTimeout,
                maxBodyBytes,
                false);
    }

    PluginCatalogClient(
            PluginUpdateSettings settings,
            HttpClient httpClient,
            Duration requestTimeout,
            int maxBodyBytes,
            boolean allowLocalHttp) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
        this.requestTimeout = Objects.requireNonNull(requestTimeout, "requestTimeout");
        if (maxBodyBytes <= 0) {
            throw new IllegalArgumentException("maxBodyBytes deve ser positivo");
        }
        this.maxBodyBytes = maxBodyBytes;
        this.allowLocalHttp = allowLocalHttp;
    }

    public PluginCatalog fetch() {
        return fetchResult().catalog();
    }

    public synchronized CatalogFetchResult fetchResult() {
        String rawUrl = settings.rawCatalogUrl();
        boolean local = allowLocalHttp && isLocalHttpUrl(rawUrl);
        String url = local ? rawUrl : settings.catalogUrl();
        if (lastUrl != null && !lastUrl.equals(url)) {
            invalidateCache();
        }
        lastUrl = url;

        LoadedCatalog loaded = loadCatalog(url, local);
        List<PluginRelease> releases = resolveReleases(loaded.entries());
        PluginCatalog catalog;
        if (cachedCatalog != null
                && cachedCatalog.schemaVersion() == loaded.schemaVersion()
                && Objects.equals(cachedCatalog.updatedAt(), loaded.updatedAt())
                && cachedCatalog.releases().equals(releases)) {
            catalog = cachedCatalog;
        } else {
            catalog = new PluginCatalog(loaded.schemaVersion(), loaded.updatedAt(), releases);
        }
        cachedCatalog = catalog;
        return new CatalogFetchResult(catalog, loaded.notModified());
    }

    public synchronized void invalidateCache() {
        cachedEntries = null;
        cachedCatalog = null;
        lastUrl = null;
        metadataCache.clear();
        settings.saveEtag("");
    }

    public synchronized Optional<PluginCatalog> cachedCatalog() {
        return Optional.ofNullable(cachedCatalog);
    }

    private LoadedCatalog loadCatalog(String url, boolean local) {
        String cachedEtag = settings.etag();
        boolean sendConditional = cachedEntries != null && cachedEtag != null && !cachedEtag.isBlank();
        return doFetchCatalog(url, sendConditional ? cachedEtag : null, local, false);
    }

    private LoadedCatalog doFetchCatalog(
            String url,
            String ifNoneMatch,
            boolean local,
            boolean retriedWithoutConditional) {
        HttpRequest.Builder builder;
        try {
            builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(requestTimeout)
                    .header("Accept", "application/xml")
                    .header("User-Agent", USER_AGENT)
                    .GET();
        } catch (IllegalArgumentException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.INVALID_CONFIGURATION,
                    "URL do catálogo inválida: " + ex.getMessage(),
                    ex);
        }
        if (ifNoneMatch != null && !ifNoneMatch.isBlank()) {
            builder.header("If-None-Match", ifNoneMatch);
        }

        try {
            HttpResponse<InputStream> response = httpClient.send(
                    builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                validateFinalUri(response.uri(), local);
                int status = response.statusCode();
                if (status == 304) {
                    if (cachedEntries == null) {
                        body.close();
                        if (!retriedWithoutConditional) {
                            return doFetchCatalog(url, null, local, true);
                        }
                        throw new PluginUpdateException(
                                PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                                "Servidor retornou 304 sem catálogo em cache");
                    }
                    response.headers().firstValue("ETag").ifPresent(settings::saveEtag);
                    settings.saveLastCheckedAt(Instant.now());
                    return new LoadedCatalog(
                            cachedEntries.schemaVersion(),
                            cachedEntries.updatedAt(),
                            cachedEntries.entries(),
                            true);
                }
                if (status != 200) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                            "Falha ao baixar o catálogo (HTTP " + status + ")");
                }
                byte[] payload = readLimited(body, response, "Catálogo XML");
                ParsedCatalog parsed = PluginCatalogParser.parse(payload, local);
                cachedEntries = parsed;
                String etag = response.headers().firstValue("ETag").orElse("");
                settings.saveEtag(etag);
                settings.saveLastCheckedAt(Instant.now());
                return new LoadedCatalog(
                        parsed.schemaVersion(), parsed.updatedAt(), parsed.entries(), false);
            }
        } catch (PluginUpdateException ex) {
            throw ex;
        } catch (HttpTimeoutException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Tempo esgotado ao baixar o catálogo XML",
                    ex);
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Falha de rede ao baixar o catálogo XML: " + ex.getMessage(),
                    ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Download do catálogo interrompido",
                    ex);
        }
    }

    private List<PluginRelease> resolveReleases(List<CatalogEntry> entries) {
        List<PluginRelease> releases = new ArrayList<>(entries.size());
        Set<String> metadataUrls = new HashSet<>();
        for (CatalogEntry entry : entries) {
            if (entry.isLegacy()) {
                releases.add(entry.legacyRelease());
                continue;
            }
            String metadataUrl = entry.metadataUrl();
            metadataUrls.add(metadataUrl);
            try {
                PluginMetadata metadata = fetchMetadata(entry, metadataUrl);
                releases.add(metadata.toRelease(entry));
            } catch (RuntimeException ex) {
                log.warn("Falha ao carregar metadados do plugin '{}' em {}: {}",
                        entry.pluginId(), metadataUrl, describe(ex));
            }
        }
        metadataCache.keySet().retainAll(metadataUrls);
        return releases;
    }

    private PluginMetadata fetchMetadata(CatalogEntry entry, String metadataUrl) {
        boolean local = allowLocalHttp && isLocalHttpUrl(metadataUrl);
        CachedMetadata cached = metadataCache.get(metadataUrl);
        return doFetchMetadata(entry, metadataUrl, cached, local, false);
    }

    private PluginMetadata doFetchMetadata(
            CatalogEntry entry,
            String metadataUrl,
            CachedMetadata cached,
            boolean local,
            boolean retriedWithoutConditional) {
        HttpRequest.Builder builder;
        try {
            builder = HttpRequest.newBuilder(URI.create(metadataUrl))
                    .timeout(requestTimeout)
                    .header("Accept", "application/xml")
                    .header("User-Agent", USER_AGENT)
                    .GET();
        } catch (IllegalArgumentException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_INVALID,
                    "URL de metadados inválida para o plugin '" + entry.pluginId() + "': "
                            + ex.getMessage(),
                    ex);
        }
        if (cached != null && cached.etag() != null && !cached.etag().isBlank()) {
            builder.header("If-None-Match", cached.etag());
        }
        String label = "Metadados do plugin '" + entry.pluginId() + "'";
        try {
            HttpResponse<InputStream> response = httpClient.send(
                    builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                validateFinalUri(response.uri(), local);
                int status = response.statusCode();
                if (status == 304) {
                    if (cached == null) {
                        body.close();
                        if (!retriedWithoutConditional) {
                            return doFetchMetadata(entry, metadataUrl, null, local, true);
                        }
                        throw new PluginUpdateException(
                                PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                                "Servidor retornou 304 sem metadados em cache para o plugin '"
                                        + entry.pluginId() + "'");
                    }
                    return cached.metadata();
                }
                if (status != 200) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                            "Falha ao baixar " + label + " (HTTP " + status + ")");
                }
                byte[] payload = readLimited(body, response, label);
                PluginMetadata metadata = PluginMetadataParser.parse(
                        payload, entry.pluginId(), entry.pageUrl(), allowLocalHttp);
                String etag = response.headers().firstValue("ETag").orElse("");
                metadataCache.put(metadataUrl, new CachedMetadata(etag, metadata));
                return metadata;
            }
        } catch (PluginUpdateException ex) {
            throw ex;
        } catch (HttpTimeoutException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Tempo esgotado ao baixar " + label,
                    ex);
        } catch (IOException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Falha de rede ao baixar " + label + ": " + ex.getMessage(),
                    ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Download de " + label + " interrompido",
                    ex);
        }
    }

    private void validateFinalUri(URI finalUri, boolean local) {
        String scheme = finalUri.getScheme();
        String host = finalUri.getHost();
        if (finalUri.getRawUserInfo() != null || host == null || host.isBlank()) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Redirecionamento para URL inválida: " + finalUri);
        }
        if (local) {
            boolean validScheme = "https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
            if (!validScheme || !PluginUpdateUrls.isLoopbackHost(host)) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                        "Redirecionamento para host não permitido: " + host);
            }
            return;
        }
        if (!"https".equalsIgnoreCase(scheme) || !PluginUpdateUrls.isAllowedHost(host)) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Redirecionamento para host não permitido: " + finalUri);
        }
    }

    private byte[] readLimited(InputStream body, HttpResponse<?> response, String label)
            throws IOException {
        long contentLength = response.headers()
                .firstValueAsLong("Content-Length")
                .orElse(-1L);
        if (contentLength > maxBodyBytes) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_TOO_LARGE,
                    label + " excede o limite de " + maxBodyBytes + " bytes");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = body.read(buffer)) != -1) {
            total += read;
            if (total > maxBodyBytes) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.CATALOG_TOO_LARGE,
                        label + " excede o limite de " + maxBodyBytes + " bytes");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static boolean isLocalHttpUrl(String url) {
        try {
            URI uri = URI.create(url.trim());
            return "http".equalsIgnoreCase(uri.getScheme())
                    && PluginUpdateUrls.isLoopbackHost(uri.getHost())
                    && uri.getRawUserInfo() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static String describe(Throwable throwable) {
        if (throwable == null) {
            return "erro desconhecido";
        }
        String message = throwable.getMessage();
        return message == null || message.isBlank()
                ? throwable.getClass().getSimpleName()
                : message;
    }

    private record LoadedCatalog(
            int schemaVersion,
            Instant updatedAt,
            List<CatalogEntry> entries,
            boolean notModified) {
    }

    private record CachedMetadata(String etag, PluginMetadata metadata) {
    }
}
