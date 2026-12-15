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
import java.util.Objects;
import java.util.Optional;

/**
 * Cliente HTTP do catálogo XML com cache {@code ETag}, timeouts e limite de
 * corpo. Nenhuma operação de rede acontece no construtor.
 */
public class PluginCatalogClient {

    public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
    public static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(30);
    public static final int DEFAULT_MAX_BODY_BYTES = PluginUpdateSettings.MAX_CATALOG_XML_BYTES;

    private static final String USER_AGENT = "NexusMod-Updater/1";

    private final PluginUpdateSettings settings;
    private final HttpClient httpClient;
    private final Duration requestTimeout;
    private final int maxBodyBytes;
    private final boolean allowLocalHttp;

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

        String cachedEtag = settings.etag();
        boolean sendConditional = cachedCatalog != null && cachedEtag != null && !cachedEtag.isBlank();
        return doFetch(url, sendConditional ? cachedEtag : null, local, false);
    }

    public synchronized void invalidateCache() {
        cachedCatalog = null;
        lastUrl = null;
        settings.saveEtag("");
    }

    public synchronized Optional<PluginCatalog> cachedCatalog() {
        return Optional.ofNullable(cachedCatalog);
    }

    private CatalogFetchResult doFetch(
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
                    if (cachedCatalog == null) {
                        body.close();
                        if (!retriedWithoutConditional) {
                            return doFetch(url, null, local, true);
                        }
                        throw new PluginUpdateException(
                                PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                                "Servidor retornou 304 sem catálogo em cache");
                    }
                    response.headers().firstValue("ETag").ifPresent(settings::saveEtag);
                    settings.saveLastCheckedAt(Instant.now());
                    return new CatalogFetchResult(cachedCatalog, true);
                }
                if (status != 200) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                            "Falha ao baixar o catálogo (HTTP " + status + ")");
                }
                byte[] payload = readLimited(body, response);
                PluginCatalog catalog = PluginCatalogParser.parse(payload);
                cachedCatalog = catalog;
                String etag = response.headers().firstValue("ETag").orElse("");
                settings.saveEtag(etag);
                settings.saveLastCheckedAt(Instant.now());
                return new CatalogFetchResult(catalog, false);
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

    private byte[] readLimited(InputStream body, HttpResponse<?> response) throws IOException {
        long contentLength = response.headers()
                .firstValueAsLong("Content-Length")
                .orElse(-1L);
        if (contentLength > maxBodyBytes) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_TOO_LARGE,
                    "Catálogo XML excede o limite de " + maxBodyBytes + " bytes");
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
                        "Catálogo XML excede o limite de " + maxBodyBytes + " bytes");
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
}
