package com.dsg.nexusmod.updates;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * Validação e normalização de URLs do catálogo e dos JARs de plugins.
 */
public final class PluginUpdateUrls {

    private static final Set<String> ALLOWED_HOSTS = Set.of(
            "github.com",
            "objects.githubusercontent.com",
            "raw.githubusercontent.com",
            "6271798ma.com.br");

    private static final String GITHUB_PAGES_SUFFIX = ".github.io";

    private PluginUpdateUrls() {
    }

    public static boolean isAllowedHost(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        return ALLOWED_HOSTS.contains(normalized)
                || (normalized.endsWith(GITHUB_PAGES_SUFFIX)
                        && normalized.length() > GITHUB_PAGES_SUFFIX.length());
    }

    /**
     * Valida a URL do catálogo XML: HTTPS, host presente e sem credenciais.
     */
    public static String validateCatalogUrl(String url) {
        try {
            URI uri = parseHttpsUrl(url, false);
            return rebuild(uri, false, false);
        } catch (IllegalArgumentException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.INVALID_CONFIGURATION,
                    "URL do catálogo inválida: " + ex.getMessage());
        }
    }

    /**
     * Normaliza a URL HTTPS da página de um plugin, com barra final.
     */
    public static String normalizePageUrl(String url) {
        URI uri = parseHttpsUrl(url, true);
        return rebuild(uri, true, false);
    }

    /**
     * Valida uma URL HTTPS explícita de download.
     */
    public static String normalizeDownloadUrl(String url) {
        URI uri = parseHttpsUrl(url, true);
        return rebuild(uri, false, false);
    }

    /**
     * Resolve o download de um plugin: usa {@code explicitDownloadUrl} quando
     * presente ou aplica a convenção {@code <url>releases/<id>-<version>.jar}.
     */
    public static String resolveDownloadUrl(
            String pageUrl,
            String pluginId,
            String version,
            String explicitDownloadUrl) {
        String normalizedPage = normalizePageUrl(pageUrl);
        if (explicitDownloadUrl != null && !explicitDownloadUrl.isBlank()) {
            return normalizeDownloadUrl(explicitDownloadUrl);
        }
        String fallback = normalizedPage + "releases/" + pluginId + "-" + version + ".jar";
        return normalizeDownloadUrl(fallback);
    }

    static boolean isLoopbackHost(String host) {
        if (host == null) {
            return false;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        return normalized.equals("localhost")
                || normalized.equals("127.0.0.1")
                || normalized.equals("::1")
                || normalized.equals("[::1]");
    }

    private static URI parseHttpsUrl(String rawUrl, boolean requireAllowedHost) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("URL vazia");
        }
        String trimmed = rawUrl.trim();
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("URL malformada: " + trimmed);
        }
        if (uri.getScheme() == null || !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("a URL deve usar HTTPS: " + trimmed);
        }
        if (uri.getRawUserInfo() != null || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("a URL não pode conter credenciais: " + trimmed);
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("a URL não possui host válido: " + trimmed);
        }
        if (requireAllowedHost && !isAllowedHost(host)) {
            throw new IllegalArgumentException("host não permitido: " + host);
        }
        return uri;
    }

    private static String rebuild(URI uri, boolean ensureTrailingSlash, boolean dropQueryAndFragment) {
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        int port = uri.getPort();
        String path = uri.getRawPath();
        if (path == null || path.isEmpty()) {
            path = "/";
        }
        if (ensureTrailingSlash && !path.endsWith("/")) {
            path = path + "/";
        }
        StringBuilder sb = new StringBuilder("https://").append(host);
        if (port != -1) {
            sb.append(':').append(port);
        }
        sb.append(path);
        if (!dropQueryAndFragment && uri.getRawQuery() != null) {
            sb.append('?').append(uri.getRawQuery());
        }
        return sb.toString();
    }
}
