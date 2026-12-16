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
 * validação de tamanho/SHA-256, redirecionamentos revalidados e progresso.
 *
 * <p>O método {@link #download(PluginRelease, Consumer)} baixa o artefato para
 * {@code plugin-cache/<id>-<versão>.jar.part}, calcula o SHA-256 em streaming,
 * compara tamanho e hash com os metadados do {@link PluginRelease} e só então
 * promove o arquivo para o nome final via
 * {@link PluginUpdatePaths#moveAtomically(Path, Path)}. Qualquer falha,
 * cancelamento (interrupção) ou divergência remove o arquivo parcial.</p>
 *
 * <p>Segurança: antes de cada requisição valida esquema/host (HTTPS na
 * allowlist, ou loopback HTTP quando permitido em testes), rejeita
 * {@code userinfo}, segue no máximo {@value #MAX_REDIRECTS} redirecionamentos
 * validando cada destino e promove redirecionamentos HTTP de hosts permitidos
 * para HTTPS ({@link #upgradeRedirectUri(URI)}). O corpo é limitado por
 * {@code maxJarBytes} e pelo {@code Content-Length}.</p>
 *
 * <p>O download é síncrono e bloqueante: deve ser executado em thread virtual
 * de trabalho (fora da EDT). A notificação de progresso é limitada em
 * frequência por {@link #PROGRESS_BYTES_INTERVAL} bytes ou
 * {@link #PROGRESS_TIME_INTERVAL_NANOS} nanossegundos e exceções lançadas pelo
 * consumidor são apenas registradas em log.</p>
 */
public class PluginDownloader {

    /** Timeout padrão por requisição HTTP de download. */
    public static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(30);
    /** Número máximo de redirecionamentos seguidos, inclusive pelo catálogo. */
    public static final int MAX_REDIRECTS = 5;

    /** Intervalo mínimo em bytes entre notificações de progresso. */
    public static final long PROGRESS_BYTES_INTERVAL = 64L * 1024;
    /** Intervalo mínimo em nanossegundos entre notificações de progresso. */
    public static final long PROGRESS_TIME_INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(100);

    private static final Logger log = LoggerFactory.getLogger(PluginDownloader.class);
    private static final String USER_AGENT = "NexusMod-Updater/1";
    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");

    private final PluginUpdatePaths paths;
    private final HttpClient httpClient;
    private final int maxJarBytes;
    private final Duration requestTimeout;
    private final boolean allowLocalHttp;

    /**
     * Cria o downloader com timeout padrão e política HTTPS estrita.
     *
     * @param paths resolvedor dos diretórios de cache e plugins
     * @param httpClient cliente HTTP a usar nas requisições
     * @param maxJarBytes limite máximo de bytes do JAR; deve ser positivo
     * @throws NullPointerException se {@code paths} ou {@code httpClient} forem
     *         nulos
     * @throws IllegalArgumentException se {@code maxJarBytes} não for positivo
     */
    public PluginDownloader(PluginUpdatePaths paths, HttpClient httpClient, int maxJarBytes) {
        this(paths, httpClient, maxJarBytes, DEFAULT_REQUEST_TIMEOUT, false);
    }

    /**
     * Construtor completo usado internamente e em testes para configurar
     * timeout e acesso HTTP local.
     *
     * @param paths resolvedor dos diretórios de cache e plugins
     * @param httpClient cliente HTTP a usar
     * @param maxJarBytes limite máximo de bytes do JAR; deve ser positivo
     * @param requestTimeout timeout por requisição
     * @param allowLocalHttp {@code true} para permitir HTTP em loopback
     * @throws NullPointerException se algum parâmetro obrigatório for nulo
     * @throws IllegalArgumentException se {@code maxJarBytes} não for positivo
     */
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
     *
     * <p>Valida antes da rede: release presente, id/versão sanitizáveis,
     * {@code sizeBytes} positivo e dentro de {@code maxJarBytes}, SHA-256 no
     * formato correto e URL de download permitida. Efeitos colaterais: cria os
     * diretórios de cache, grava o arquivo final em
     * {@code plugin-cache/<id>-<versão>.jar}, apaga um {@code .part} residual e
     * notifica progresso até 100%.</p>
     *
     * @param release release do catálogo com URL, tamanho e hash esperados
     * @param progress consumidor opcional de progresso, chamado em thread de
     *        trabalho
     * @return artefato baixado com caminho final, tamanho e hash calculado
     * @throws PluginUpdateException com
     *         {@link PluginUpdateErrorCode#DOWNLOAD_TOO_LARGE},
     *         {@link PluginUpdateErrorCode#SIZE_MISMATCH},
     *         {@link PluginUpdateErrorCode#CHECKSUM_MISMATCH} ou
     *         {@link PluginUpdateErrorCode#DOWNLOAD_FAILED} conforme a falha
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
     * Remove arquivos temporários ({@code *.part}, {@code *.tmp}, prefixos
     * {@code .tmp-}/{@code .download-}) do diretório de cache.
     *
     * <p>Falhas individuais de exclusão e de listagem são registradas em log e
     * não propagadas.</p>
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

    /**
     * Efetua a requisição, lê o corpo em streaming para {@code .part}
     * calculando SHA-256, valida limite/tamanho/hash e converte exceções de
     * transporte em {@link PluginUpdateException}.
     *
     * @param initialUri URI inicial validada do download
     * @param local {@code true} para permitir loopback HTTP em testes
     * @param part caminho do arquivo parcial de destino
     * @param release release com tamanho e hash esperados
     * @param expectedHash hash SHA-256 esperado normalizado em minúsculas
     * @param progress consumidor opcional de progresso
     * @throws PluginUpdateException se o servidor responder algo diferente de
     *         200, exceder os limites, divergir em tamanho/hash ou houver
     *         timeout/erro de rede/interrupção
     */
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

    /**
     * Envia a requisição GET seguindo redirecionamentos manualmente e
     * validando cada URL, até {@link #MAX_REDIRECTS} saltos.
     *
     * <p>O corpo de respostas de redirecionamento ou de erro é fechado antes de
     * prosseguir. Redirecionamentos relativos são resolvidos contra a URI atual
     * e promovidos a HTTPS quando o host é permitido; a URI final da resposta
     * também é revalidada.</p>
     *
     * @param initialUri URI inicial validada
     * @param local {@code true} para permitir loopback HTTP em testes
     * @return resposta 200 com corpo aberto para leitura
     * @throws IOException em erro de transporte
     * @throws InterruptedException se o thread for interrompido
     * @throws PluginUpdateException se houver URL/host inválido,
     *         redirecionamento sem {@code Location}, saltos em excesso ou status
     *         diferente de 200
     */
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

    /**
     * Promove uma URI {@code http} para {@code https} quando o host pertence à
     * allowlist e a URI não contém credenciais; caso contrário devolve a URI
     * original sem alterações.
     *
     * @param uri URI candidata a promoção
     * @return URI promovida para HTTPS ou a própria URI
     */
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

    /**
     * Valida a URI de download: exige esquema e host, rejeita {@code userinfo}
     * e aplica a allowlist HTTPS (ou loopback HTTP quando {@code local}).
     *
     * @param uri URI a validar
     * @param local {@code true} para permitir loopback HTTP em testes
     * @throws PluginUpdateException com código
     *         {@link PluginUpdateErrorCode#DOWNLOAD_FAILED} se a URI não for
     *         permitida
     */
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

    /**
     * Normaliza e valida a URL inicial de download.
     *
     * @param downloadUrl URL declarada no release
     * @param local {@code true} para permitir loopback HTTP em testes
     * @return URI absoluta validada
     * @throws PluginUpdateException se a URL estiver ausente, for inválida ou
     *         apontar para host/esquema não permitido
     */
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

    /**
     * Valida o formato do SHA-256 esperado e o devolve normatizado em
     * minúsculas.
     *
     * @param value hash dos metadados
     * @return hash normalizado
     * @throws PluginUpdateException com código
     *         {@link PluginUpdateErrorCode#CHECKSUM_MISMATCH} se inválido
     */
    private static String requireExpectedHash(String value) {
        if (value == null || !SHA256.matcher(value.trim()).matches()) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CHECKSUM_MISMATCH,
                    "SHA-256 esperado inválido");
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Notifica o consumidor de progresso, isolando exceções do listener.
     *
     * @param progress consumidor opcional
     * @param bytesRead bytes lidos até o momento
     * @param totalBytes total esperado de bytes
     * @param percent percentual concluído entre 0 e 100
     */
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

    /**
     * Calcula o percentual concluído limitado ao intervalo [0, 100].
     *
     * @param bytesRead bytes lidos
     * @param totalBytes total esperado
     * @return percentual; 100 quando o total é inválido/não positivo
     */
    private static double percent(long bytesRead, long totalBytes) {
        if (totalBytes <= 0) {
            return 100.0;
        }
        double value = (bytesRead * 100.0) / totalBytes;
        return Math.max(0.0, Math.min(100.0, value));
    }

    /**
     * Cria uma instância de {@code MessageDigest} para SHA-256.
     *
     * @return digest inicializado
     * @throws IllegalStateException se o algoritmo SHA-256 não estiver
     *         disponível na JVM
     */
    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 não disponível", ex);
        }
    }

    /**
     * Indica se o status HTTP é um redirecionamento (301, 302, 303, 307, 308).
     *
     * @param status código HTTP
     * @return {@code true} para redirecionamentos
     */
    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    /**
     * Verifica se a URL é HTTP apontando para loopback sem credenciais.
     *
     * @param rawUrl URL a examinar
     * @return {@code true} se for HTTP em loopback; {@code false} caso
     *         contrário ou se a URL for inválida
     */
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

    /**
     * Identifica arquivos temporários de download por sufixo ou prefixo.
     *
     * @param path caminho a examinar
     * @return {@code true} para {@code .part}, {@code .tmp},
     *         {@code .tmp-*} e {@code .download-*}
     */
    private static boolean isTemporaryFile(Path path) {
        String name = path.getFileName().toString();
        return name.endsWith(".part")
                || name.endsWith(".tmp")
                || name.startsWith(".tmp-")
                || name.startsWith(".download-");
    }

    /**
     * Remove um arquivo ignorando falhas de I/O.
     *
     * @param path arquivo a remover
     */
    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.debug("Falha ao remover arquivo temporário de download: {}", path.getFileName());
        }
    }

    /**
     * Fecha um stream ignorando falhas de I/O.
     *
     * @param stream stream a fechar, possivelmente {@code null}
     */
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

    /**
     * Resultado imutável de um download concluído e validado.
     *
     * @param path caminho final do JAR no diretório de cache
     * @param sizeBytes tamanho baixado em bytes
     * @param sha256 hash SHA-256 calculado em hexadecimal minúsculo
     */
    public record DownloadedArtifact(Path path, long sizeBytes, String sha256) {
    }
}
