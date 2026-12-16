package com.dsg.nexusmod.updates;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * Validação e normalização de URLs do catálogo e dos JARs de plugins.
 *
 * <p>Implementa a política de segurança de rede do subsistema de atualização:
 * somente HTTPS é aceito (com exceção opcional de HTTP em hosts de loopback
 * para testes locais), URLs com credenciais embutidas são rejeitadas e os
 * hosts precisam estar na allowlist — {@code github.com},
 * {@code objects.githubusercontent.com}, {@code raw.githubusercontent.com},
 * {@code 6271798ma.com.br} e qualquer subdomínio {@code *.github.io}. A URL
 * do catálogo é validada sem exigir allowlist de host, mas ainda exige HTTPS,
 * host e ausência de credenciais.</p>
 *
 * <p>As URL são normalizadas em minúsculas no esquema/host, com caminho
 * garantido (barra final quando aplicável) e preservação de porta/query. As
 * falhas são expostas como {@link IllegalArgumentException} nas rotinas
 * internas e convertidas em {@link PluginUpdateException} (código
 * {@link PluginUpdateErrorCode#INVALID_CONFIGURATION} para a URL do catálogo)
 * nas fachadas públicas.</p>
 */
public final class PluginUpdateUrls {

    /** Hosts explicitamente permitidos para download/metadados. */
    private static final Set<String> ALLOWED_HOSTS = Set.of(
            "github.com",
            "objects.githubusercontent.com",
            "raw.githubusercontent.com",
            "6271798ma.com.br");

    /** Sufixo que habilita qualquer subdomínio do GitHub Pages. */
    private static final String GITHUB_PAGES_SUFFIX = ".github.io";

    /**
     * Construtor privado: a classe é utilitária e expõe apenas métodos
     * estáticos.
     */
    private PluginUpdateUrls() {
    }

    /**
     * Verifica se um host pertence à allowlist (comparação sem diferenciar
     * maiúsculas/minúsculas), aceitando também subdomínios de
     * {@code *.github.io}.
     *
     * @param host host a testar (pode ser {@code null})
     * @return {@code true} se o host for permitido
     */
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
     *
     * @param url URL configurada do catálogo
     * @return a URL normalizada
     * @throws PluginUpdateException com código
     *                               {@link PluginUpdateErrorCode#INVALID_CONFIGURATION}
     *                               se a URL for inválida
     */
    public static String validateCatalogUrl(String url) {
        try {
            URI uri = parseUrl(url, false, false);
            return rebuild(uri, false, false);
        } catch (IllegalArgumentException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.INVALID_CONFIGURATION,
                    "URL do catálogo inválida: " + ex.getMessage());
        }
    }

    /**
     * Normaliza a URL HTTPS da página de um plugin, com barra final.
     *
     * @param url URL da página do plugin
     * @return URL normalizada com barra final e host permitido
     * @throws IllegalArgumentException se a URL for inválida ou o host não for
     *                                  permitido
     */
    public static String normalizePageUrl(String url) {
        return normalizePageUrl(url, false);
    }

    /**
     * Normaliza a URL da página do plugin, com opção de aceitar HTTP em
     * loopback para testes locais.
     *
     * @param url            URL da página do plugin
     * @param allowLocalHttp permite HTTP para {@code localhost}/{@code 127.0.0.1}/{@code ::1}
     * @return URL normalizada com barra final
     * @throws IllegalArgumentException se a URL for inválida, insegura ou com
     *                                  host não permitido
     */
    static String normalizePageUrl(String url, boolean allowLocalHttp) {
        URI uri = parseUrl(url, true, allowLocalHttp);
        return rebuild(uri, true, false);
    }

    /**
     * Valida uma URL HTTPS explícita de download.
     *
     * @param url URL de download
     * @return URL normalizada, sem barra final forçada
     * @throws IllegalArgumentException se a URL for inválida ou o host não for
     *                                  permitido
     */
    public static String normalizeDownloadUrl(String url) {
        return normalizeDownloadUrl(url, false);
    }

    /**
     * Valida e normaliza uma URL de download, com opção de aceitar HTTP em
     * loopback para testes locais.
     *
     * @param url            URL de download
     * @param allowLocalHttp permite HTTP para hosts de loopback
     * @return URL de download normalizada
     * @throws IllegalArgumentException se a URL for inválida, insegura ou com
     *                                  host não permitido
     */
    static String normalizeDownloadUrl(String url, boolean allowLocalHttp) {
        URI uri = parseUrl(url, true, allowLocalHttp);
        return rebuild(uri, false, false);
    }

    /**
     * Resolve o download de um plugin: usa {@code explicitDownloadUrl} quando
     * presente ou aplica a convenção {@code <url>releases/<id>-<version>.jar}.
     *
     * @param pageUrl             URL base da página do plugin
     * @param pluginId            id do plugin
     * @param version             versão alvo
     * @param explicitDownloadUrl URL explícita de download (opcional)
     * @return URL de download validada e normalizada
     * @throws IllegalArgumentException se alguma URL for inválida/insegura
     */
    public static String resolveDownloadUrl(
            String pageUrl,
            String pluginId,
            String version,
            String explicitDownloadUrl) {
        return resolveDownloadUrl(pageUrl, pluginId, version, explicitDownloadUrl, false);
    }

    /**
     * Resolve o download de um plugin com controle de HTTP em loopback.
     *
     * @param pageUrl             URL base da página do plugin
     * @param pluginId            id do plugin
     * @param version             versão alvo
     * @param explicitDownloadUrl URL explícita de download (opcional)
     * @param allowLocalHttp      permite HTTP apenas para hosts de loopback
     * @return URL de download validada e normalizada
     * @throws IllegalArgumentException se alguma URL for inválida/insegura
     */
    static String resolveDownloadUrl(
            String pageUrl,
            String pluginId,
            String version,
            String explicitDownloadUrl,
            boolean allowLocalHttp) {
        String normalizedPage = normalizePageUrl(pageUrl, allowLocalHttp);
        if (explicitDownloadUrl != null && !explicitDownloadUrl.isBlank()) {
            return normalizeDownloadUrl(explicitDownloadUrl, allowLocalHttp);
        }
        String fallback = normalizedPage + "releases/" + pluginId + "-" + version + ".jar";
        return normalizeDownloadUrl(fallback, allowLocalHttp);
    }

    /**
     * Indica se o host é um endereço de loopback ({@code localhost},
     * {@code 127.0.0.1}, {@code ::1} ou {@code [::1]}), sem diferenciar
     * maiúsculas/minúsculas.
     *
     * @param host host a testar (pode ser {@code null})
     * @return {@code true} se for loopback
     */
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

    /**
     * Faz o parse bruto da URL e aplica as regras de esquema, credenciais,
     * host e allowlist. HTTP só é aceito se {@code allowLocalHttp} for true e
     * o host for de loopback.
     *
     * @param rawUrl              URL de entrada
     * @param requireAllowedHost  exige que o host esteja na allowlist (ou
     *                            seja loopback permitido)
     * @param allowLocalHttp      permite HTTP para hosts de loopback
     * @return URI validada
     * @throws IllegalArgumentException se a URL for vazia, malformada,
     *                                  insegura ou não permitida
     */
    private static URI parseUrl(String rawUrl, boolean requireAllowedHost, boolean allowLocalHttp) {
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
        String host = uri.getHost();
        boolean loopback = allowLocalHttp && isLoopbackHost(host);
        String scheme = uri.getScheme();
        boolean https = "https".equalsIgnoreCase(scheme);
        boolean localHttp = loopback && "http".equalsIgnoreCase(scheme);
        if (scheme == null || (!https && !localHttp)) {
            throw new IllegalArgumentException("a URL deve usar HTTPS: " + trimmed);
        }
        if (uri.getRawUserInfo() != null || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("a URL não pode conter credenciais: " + trimmed);
        }
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("a URL não possui host válido: " + trimmed);
        }
        if (requireAllowedHost && !isAllowedHost(host) && !loopback) {
            throw new IllegalArgumentException("host não permitido: " + host);
        }
        return uri;
    }

    /**
     * Reconstrói a URL com esquema/host normalizados em minúsculas, caminho
     * preenchido, barra final opcional e query preservada quando permitido.
     *
     * @param uri                 URI validada
     * @param ensureTrailingSlash garante barra final no caminho
     * @param dropQueryAndFragment descarta query string na saída
     * @return URL textual normalizada
     */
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
        StringBuilder sb = new StringBuilder(uri.getScheme().toLowerCase(Locale.ROOT))
                .append("://").append(host);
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
