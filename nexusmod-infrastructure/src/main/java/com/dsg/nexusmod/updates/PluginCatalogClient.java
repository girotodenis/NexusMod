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
 * plugin, com cache {@code ETag}, timeouts e limite de corpo.
 *
 * <p>O fluxo principal de {@link #fetchResult()} é: obter a URL efetiva em
 * {@link PluginUpdateSettings}, enviar nova condicional quando há catálogo em
 * cache, validar redirecionamentos (até {@link PluginDownloader#MAX_REDIRECTS}
 * saltos, revalidando esquema/host a cada salto), baixar o corpo limitado a
 * {@code maxBodyBytes} e analisá-lo por {@link PluginCatalogParser}. Depois, para
 * cada entrada do schema v2, busca {@code plugin.xml} na URL da página do
 * plugin via {@link PluginMetadataParser} em modo somente leitura, mantendo um
 * cache de metadados por URL com seu próprio {@code ETag}; entradas legadas v1
 * já trazem o release completo.</p>
 *
 * <p>Segurança: exceto quando {@code allowLocalHttp} é verdadeiro e a URL é de
 * loopback (uso em testes), apenas HTTPS em hosts da allowlist
 * ({@link PluginUpdateUrls#isAllowedHost(String)}) é aceito, inclusive após
 * redirecionamentos; URLs com {@code userinfo} são rejeitadas. Timeouts são
 * aplicados por requisição; {@code InterruptedException} restaura o flag de
 * interrupção do thread e é convertida em
 * {@link PluginUpdateException}.</p>
 *
 * <p>Concorrência: {@link #fetch()}, {@link #fetchResult()},
 * {@link #invalidateCache()} e {@link #cachedCatalog()} são {@code synchronized}
 * (monitor da instância), pois compartilham o cache de catálogo e metadados.
 * Efeitos colaterais: persiste o {@code ETag} e o último horário de verificação
 * em {@link PluginUpdateSettings}. Nenhuma operação de rede acontece nos
 * construtores.</p>
 */
public class PluginCatalogClient {

    /** Timeout de conexão TCP usado pelo {@link HttpClient} padrão. */
    public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
    /** Timeout padrão por requisição HTTP do catálogo e dos metadados. */
    public static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(30);
    /** Limite padrão de bytes para o corpo de catálogo/metadados. */
    public static final int DEFAULT_MAX_BODY_BYTES = PluginUpdateSettings.MAX_CATALOG_XML_BYTES;
    /** Nome do arquivo de metadados de versão buscado na URL de cada plugin. */
    static final String METADATA_FILE_NAME = "plugin.xml";

    private static final Logger log = LoggerFactory.getLogger(PluginCatalogClient.class);
    private static final String USER_AGENT = "NexusMod-Updater/1";

    /** Configurações persistidas usadas para URL, ETag e última verificação. */
    private final PluginUpdateSettings settings;
    /** Cliente HTTP (com redirecionamento normal) usado nas requisições. */
    private final HttpClient httpClient;
    /** Timeout aplicado a cada requisição. */
    private final Duration requestTimeout;
    /** Limite máximo de bytes aceito em cada corpo de resposta. */
    private final int maxBodyBytes;
    /** Permite HTTP em loopback quando verdadeiro (uso restrito a testes). */
    private final boolean allowLocalHttp;
    /** Cache em memória dos metadados {@code plugin.xml} indexado pela URL. */
    private final Map<String, CachedMetadata> metadataCache = new HashMap<>();

    /** Último catálogo analisado, reutilizado em respostas 304. */
    private ParsedCatalog cachedEntries;
    /** Último catálogo resolvido, retornado por {@link #cachedCatalog()}. */
    private PluginCatalog cachedCatalog;
    /** URL efetiva da última consulta, usada para detectar troca de catálogo. */
    private String lastUrl;

    /**
     * Cria o cliente com {@link HttpClient} padrão, timeout de requisição de
     * {@link #DEFAULT_REQUEST_TIMEOUT}, limite de
     * {@link #DEFAULT_MAX_BODY_BYTES} bytes e política HTTPS estrita.
     *
     * @param settings configurações do serviço de atualização
     */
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

    /**
     * Cria o cliente reutilizando um {@link HttpClient} fornecido, com timeout
     * e limite padrão e política HTTPS estrita.
     *
     * @param settings configurações do serviço de atualização
     * @param httpClient cliente HTTP a usar nas requisições
     */
    public PluginCatalogClient(PluginUpdateSettings settings, HttpClient httpClient) {
        this(settings, httpClient, DEFAULT_REQUEST_TIMEOUT, DEFAULT_MAX_BODY_BYTES, false);
    }

    /**
     * Cria o cliente com um {@link HttpClient} interno configurado por
     * {@code connectTimeout}, além de timeout de requisição e limite de corpo
     * explícitos.
     *
     * @param settings configurações do serviço de atualização
     * @param connectTimeout timeout de conexão; não pode ser nulo
     * @param requestTimeout timeout por requisição
     * @param maxBodyBytes limite máximo de bytes do corpo; deve ser positivo
     * @throws NullPointerException se um timeout for nulo
     * @throws IllegalArgumentException se {@code maxBodyBytes} não for positivo
     */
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

    /**
     * Construtor completo usado internamente e por subclasses de observabilidade
     * como {@link LoggingPluginCatalogClient}.
     *
     * @param settings configurações do serviço de atualização
     * @param httpClient cliente HTTP a usar
     * @param requestTimeout timeout por requisição
     * @param maxBodyBytes limite máximo de bytes do corpo; deve ser positivo
     * @param allowLocalHttp {@code true} para permitir HTTP em loopback em
     *        testes
     * @throws NullPointerException se {@code settings}, {@code httpClient} ou
     *         {@code requestTimeout} forem nulos
     * @throws IllegalArgumentException se {@code maxBodyBytes} não for positivo
     */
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

    /**
     * Consulta o catálogo e devolve apenas o {@link PluginCatalog} resolvido.
     *
     * @return catálogo com releases prontos
     * @throws PluginUpdateException se a consulta ou a validação falhar
     * @see #fetchResult()
     */
    public PluginCatalog fetch() {
        return fetchResult().catalog();
    }

    /**
     * Consulta o catálogo de forma sincronizada, reutilizando cache condicional
     * e resolvendo os metadados individuais dos plugins.
     *
     * <p>Se a URL efetiva mudou desde a última consulta (por exemplo, após
     * {@link PluginUpdateService#setCatalogUrl(String)} no serviço), o cache é invalidado. O
     * catálogo resolvido é comparado com o anterior para evitar alocações
     * quando schema, data e releases são iguais.</p>
     *
     * <p>Efeitos colaterais: atualiza os caches em memória e persiste
     * {@code ETag}/última verificação em {@link PluginUpdateSettings}. Deve ser
     * chamado fora da EDT.</p>
     *
     * @return catálogo resolvido e indicador de resposta não modificada
     * @throws PluginUpdateException em falha de rede, timeout, HTTP inesperado,
     *         redirecionamento inválido ou XML inválido
     */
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

    /**
     * Descarta os caches em memória e o {@code ETag} persistido, forçando a
     * próxima consulta a baixar tudo novamente.
     *
     * @throws PluginUpdateException se a falha ao limpar o ETag persistido for
     *         propagada por {@link PluginUpdateSettings#saveEtag(String)}
     */
    public synchronized void invalidateCache() {
        cachedEntries = null;
        cachedCatalog = null;
        lastUrl = null;
        metadataCache.clear();
        settings.saveEtag("");
    }

    /**
     * Retorna o último catálogo resolvido mantido em memória, sem realizar
     * requisições de rede.
     *
     * @return catálogo em cache, ou vazio se nenhuma consulta bem-sucedida
     *         ocorreu desde a última invalidação
     */
    public synchronized Optional<PluginCatalog> cachedCatalog() {
        return Optional.ofNullable(cachedCatalog);
    }

    /**
     * Decide se a requisição do catálogo será condicional e delega a busca.
     *
     * @param url URL efetiva do catálogo
     * @param local {@code true} para permitir loopback HTTP em testes
     * @return catálogo carregado (do servidor ou do cache em caso de 304)
     */
    private LoadedCatalog loadCatalog(String url, boolean local) {
        String cachedEtag = settings.etag();
        boolean sendConditional = cachedEntries != null && cachedEtag != null && !cachedEtag.isBlank();
        return doFetchCatalog(url, sendConditional ? cachedEtag : null, local, false);
    }

    /**
     * Executa uma requisição GET do catálogo tratando respostas 200, 304 e
     * erros de rede/timeout/interrupção.
     *
     * <p>Se o servidor responder 304 sem cache local, repete uma vez sem o
     * cabeçalho condicional para obter o corpo completo. Ao receber 200, valida
     * o tamanho pelo {@code Content-Length} e durante a leitura, analisa o XML
     * com {@link PluginCatalogParser} e persiste o {@code ETag} e o horário da
     * verificação.</p>
     *
     * @param url URL absoluta do catálogo
     * @param ifNoneMatch valor do ETag conhecido, ou {@code null}
     * @param local {@code true} para permitir loopback HTTP em testes
     * @param retriedWithoutConditional {@code true} quando já houve nova
     *        tentativa sem {@code If-None-Match}
     * @return dados analisados e indicador de não modificado
     * @throws PluginUpdateException em qualquer falha convertida em código
     *         {@link PluginUpdateErrorCode#CATALOG_UNAVAILABLE} ou
     *         {@link PluginUpdateErrorCode#CATALOG_TOO_LARGE}
     */
    private LoadedCatalog doFetchCatalog(
            String url,
            String ifNoneMatch,
            boolean local,
            boolean retriedWithoutConditional) {
        try {
            HttpResponse<InputStream> response = sendFollowingRedirects(
                    url, ifNoneMatch, local, "Catálogo XML");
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

    /**
     * Resolve as entradas do catálogo em {@link PluginRelease}s, buscando os
     * metadados {@code plugin.xml} das entradas v2 e reutilizando os releases
     * embutidos das entradas legadas v1.
     *
     * <p>Falhas em um plugin específico são registradas em log e o plugin é
     * omitido do resultado, sem abortar os demais. Entradas de metadados que
     * não aparecem mais no catálogo são removidas de
     * {@code metadataCache}.</p>
     *
     * @param entries entradas analisadas do catálogo
     * @return releases resolvidos na ordem das entradas válidas
     */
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

    /**
     * Busca os metadados de uma entrada de plugin, usando o cache existente
     * para enviar {@code If-None-Match}.
     *
     * @param entry entrada do catálogo
     * @param metadataUrl URL absoluta do {@code plugin.xml}
     * @return metadados analisados e validados
     * @throws PluginUpdateException se a busca ou a validação falhar
     */
    private PluginMetadata fetchMetadata(CatalogEntry entry, String metadataUrl) {
        boolean local = allowLocalHttp && isLocalHttpUrl(metadataUrl);
        CachedMetadata cached = metadataCache.get(metadataUrl);
        return doFetchMetadata(entry, metadataUrl, cached, local, false);
    }

    /**
     * Executa a requisição GET de {@code plugin.xml}, tratando 304 com ou sem
     * cache e convertendo falhas de rede/timeout/interrupção em
     * {@link PluginUpdateException}.
     *
     * <p>Se o servidor responder 304 sem entrada em cache, repete uma vez sem
     * requisição condicional. Em 200, o corpo é limitado por
     * {@link #readLimited(InputStream, HttpResponse, String)} e analisado por
     * {@link PluginMetadataParser} contra o id e a URL da entrada, e o
     * {@code ETag} é guardado no cache de metadados.</p>
     *
     * @param entry entrada do catálogo
     * @param metadataUrl URL absoluta do {@code plugin.xml}
     * @param cached metadados/ETag em cache, ou {@code null}
     * @param local {@code true} para permitir loopback HTTP em testes
     * @param retriedWithoutConditional {@code true} quando já houve nova
     *        tentativa sem {@code If-None-Match}
     * @return metadados do plugin
     * @throws PluginUpdateException se a resposta for inválida, grande demais
     *         ou houver falha de rede
     */
    private PluginMetadata doFetchMetadata(
            CatalogEntry entry,
            String metadataUrl,
            CachedMetadata cached,
            boolean local,
            boolean retriedWithoutConditional) {
        String label = "Metadados do plugin '" + entry.pluginId() + "'";
        String ifNoneMatch = cached != null ? cached.etag() : null;
        try {
            HttpResponse<InputStream> response = sendFollowingRedirects(
                    metadataUrl, ifNoneMatch, local, label);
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

    /**
     * Envia uma requisição GET seguindo manualmente redirecionamentos até
     * {@link PluginDownloader#MAX_REDIRECTS} saltos.
     *
     * <p>Cada salto tem sua URL resolvida contra a anterior, convertida para
     * HTTPS quando aplicável por
     * {@link PluginDownloader#upgradeRedirectUri(URI)} e validada por
     * {@link #validateFinalUri(URI, boolean)} antes de ser seguida; o corpo de
     * respostas de redirecionamento é drenado/fechado. O cabeçalho
     * {@code If-None-Match} é incluído em todos os saltos quando informado.</p>
     *
     * @param rawUrl URL inicial
     * @param ifNoneMatch ETag para requisição condicional, ou {@code null}
     * @param local {@code true} para permitir loopback HTTP em testes
     * @param label rótulo para mensagens de erro
     * @return resposta final não redirecionada, com corpo aberto para leitura
     * @throws IOException em erro de transporte
     * @throws InterruptedException se o thread for interrompido durante a
     *         requisição
     * @throws PluginUpdateException se a URL for inválida, houver
     *         redirecionamento sem {@code Location}, excesso de saltos ou host
     *         não permitido
     */
    private HttpResponse<InputStream> sendFollowingRedirects(
            String rawUrl,
            String ifNoneMatch,
            boolean local,
            String label) throws IOException, InterruptedException {
        URI current;
        try {
            current = URI.create(rawUrl);
        } catch (IllegalArgumentException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    label + ": URL inválida: " + ex.getMessage(),
                    ex);
        }
        for (int hop = 0; hop <= PluginDownloader.MAX_REDIRECTS; hop++) {
            HttpRequest request;
            try {
                HttpRequest.Builder builder = HttpRequest.newBuilder(current)
                        .timeout(requestTimeout)
                        .header("Accept", "application/xml")
                        .header("User-Agent", USER_AGENT)
                        .GET();
                if (ifNoneMatch != null && !ifNoneMatch.isBlank()) {
                    builder.header("If-None-Match", ifNoneMatch);
                }
                request = builder.build();
            } catch (IllegalArgumentException ex) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                        label + ": URL inválida: " + ex.getMessage(),
                        ex);
            }
            HttpResponse<InputStream> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofInputStream());
            int status = response.statusCode();
            if (!isRedirect(status)) {
                return response;
            }
            String location = response.headers().firstValue("Location").orElse(null);
            try (InputStream ignored = response.body()) {
                // Descarta o corpo do redirecionamento.
            }
            if (location == null || location.isBlank()) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                        label + ": redirecionamento sem Location (HTTP " + status + ")");
            }
            if (hop == PluginDownloader.MAX_REDIRECTS) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                        label + ": excesso de redirecionamentos");
            }
            URI next;
            try {
                next = current.resolve(location.trim());
            } catch (IllegalArgumentException ex) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                        label + ": redirecionamento com URL inválida",
                        ex);
            }
            next = PluginDownloader.upgradeRedirectUri(next);
            validateFinalUri(next, local);
            current = next;
        }
        throw new PluginUpdateException(
                PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                label + ": excesso de redirecionamentos");
    }

    /**
     * Indica se o status HTTP corresponde a um redirecionamento seguido pelo
     * cliente (301, 302, 303, 307 ou 308).
     *
     * @param status código de status HTTP
     * @return {@code true} para códigos de redirecionamento
     */
    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    /**
     * Confere se a URI final (ou de salto de redirecionamento) não contém
     * credenciais, tem host e usa esquema/host permitidos.
     *
     * @param finalUri URI a validar
     * @param local {@code true} para aceitar HTTP/HTTPS em loopback
     * @throws PluginUpdateException se a URI for inválida ou o host/esquema não
     *         for permitido
     */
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

    /**
     * Lê o corpo da resposta respeitando {@code maxBodyBytes}, tanto pelo
     * cabeçalho {@code Content-Length} quanto pelo total efetivamente lido.
     *
     * @param body stream do corpo
     * @param response resposta HTTP para consultar {@code Content-Length}
     * @param label rótulo para mensagens de erro
     * @return conteúdo completo em bytes
     * @throws IOException em erro de leitura
     * @throws PluginUpdateException com
     *         {@link PluginUpdateErrorCode#CATALOG_TOO_LARGE} se o limite for
     *         excedido
     */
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

    /**
     * Verifica se a URL usa HTTP e aponta para um host de loopback sem
     * credenciais, condição para acesso local de testes.
     *
     * @param url URL a verificar
     * @return {@code true} se for HTTP em loopback
     */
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

    /**
     * Extrai uma mensagem legível de uma exceção, usando o nome da classe
     * quando não há mensagem.
     *
     * @param throwable exceção a descrever, possivelmente {@code null}
     * @return mensagem ou {@code "erro desconhecido"}
     */
    private static String describe(Throwable throwable) {
        if (throwable == null) {
            return "erro desconhecido";
        }
        String message = throwable.getMessage();
        return message == null || message.isBlank()
                ? throwable.getClass().getSimpleName()
                : message;
    }

    /**
     * Resultado interno do carregamento do catálogo XML: dados analisados e
     * sinalização de resposta 304.
     *
     * @param schemaVersion versão do schema
     * @param updatedAt data de atualização declarada
     * @param entries entradas brutas do catálogo
     * @param notModified {@code true} quando veio de cache condicional
     */
    private record LoadedCatalog(
            int schemaVersion,
            Instant updatedAt,
            List<CatalogEntry> entries,
            boolean notModified) {
    }

    /**
     * Entrada do cache em memória de {@code plugin.xml}, associando o
     * {@code ETag} aos metadados analisados.
     *
     * @param etag valor do cabeçalho {@code ETag} da última resposta
     * @param metadata metadados analisados e validados
     */
    private record CachedMetadata(String etag, PluginMetadata metadata) {
    }
}
