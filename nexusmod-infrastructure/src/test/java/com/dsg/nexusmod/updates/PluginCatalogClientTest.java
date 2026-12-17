package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

/**
 * Testa {@link PluginCatalogClient} contra um servidor HTTP local, cobrindo o
 * parsing do catálogo XML (schema versão 1 e 2), validação de campos e URLs,
 * cache com ETag/If-None-Match, tratamento de respostas 304, erros HTTP, timeout,
 * XML malformado e XXE, limites de tamanho do corpo e redirecionamentos.
 */
class PluginCatalogClientTest {

    private static final String VALID_SHA = "3f2a8c1d4e5b6a7980c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3";

    private HttpServer server;
    private ExecutorService executor;
    private InMemorySettingsService settingsService;
    private PluginUpdateSettings settings;
    private String baseUrl;

    /**
     * Remove a propriedade do sistema referente à URL do catálogo antes de cada
     * teste, evitando interferência entre cenários.
     */
    @BeforeEach
    void clearSystemProperties() {
        System.clearProperty(PluginUpdateSettings.KEY_CATALOG_URL);
    }

    /**
     * Limpa a propriedade do sistema e encerra o servidor HTTP local e seu executor
     * ao final de cada teste.
     */
    @AfterEach
    void tearDown() {
        System.clearProperty(PluginUpdateSettings.KEY_CATALOG_URL);
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    /**
     * Sobe um servidor HTTP local com o handler informado, inicializa o serviço de
     * configurações em memória e configura a URL do catálogo apontando para o
     * servidor.
     *
     * @param handler manipulador das requisições HTTP
     * @throws IOException se não for possível criar ou iniciar o servidor
     */
    private void startServer(HttpHandler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newFixedThreadPool(4);
        server.setExecutor(executor);
        server.createContext("/", handler);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        settingsService = new InMemorySettingsService();
        settingsService.set(PluginUpdateSettings.NAMESPACE,
                PluginUpdateSettings.KEY_CATALOG_URL, baseUrl + "/plugins.xml");
        settings = new PluginUpdateSettings(settingsService);
    }

    /**
     * Cria um cliente de catálogo com timeout de requisição e limite de corpo
     * ajustáveis, permitindo HTTP local para os testes.
     *
     * @param requestTimeout tempo limite da requisição HTTP
     * @param maxBodyBytes tamanho máximo permitido para o corpo XML
     * @return cliente de catálogo configurado
     */
    private PluginCatalogClient newClient(Duration requestTimeout, int maxBodyBytes) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        return new PluginCatalogClient(settings, httpClient, requestTimeout, maxBodyBytes, true);
    }

    /**
     * Cria um cliente de catálogo com os valores padrão de timeout e limite de
     * corpo.
     *
     * @return cliente de catálogo configurado
     */
    private PluginCatalogClient newClient() {
        return newClient(Duration.ofSeconds(5), PluginUpdateSettings.MAX_CATALOG_XML_BYTES);
    }

    /**
     * Responde a uma requisição HTTP com corpo XML e ETag opcional.
     *
     * @param exchange troca HTTP a ser respondida
     * @param status código de status HTTP
     * @param body corpo XML da resposta
     * @param etag valor do cabeçalho {@code ETag}, ou {@code null}
     * @throws IOException se ocorrer erro ao escrever a resposta
     */
    private static void respond(HttpExchange exchange, int status, String body, String etag) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        if (etag != null) {
            exchange.getResponseHeaders().add("ETag", etag);
        }
        exchange.getResponseHeaders().add("Content-Type", "application/xml; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    /**
     * Monta um documento de catálogo schema versão 1 contendo o bloco de plugins
     * informado.
     *
     * @param pluginBlock fragmento XML com um ou mais elementos {@code plugin}
     * @return documento XML completo do catálogo
     */
    private static String catalogXml(String pluginBlock) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <plugins schemaVersion="1">
                  <updatedAt>2026-12-15T12:00:00Z</updatedAt>
                  %s
                </plugins>
                """.formatted(pluginBlock);
    }

    /**
     * Monta o bloco XML de um plugin schema versão 1 com todos os campos válidos.
     *
     * @param id identificador do plugin
     * @param version versão do plugin
     * @return fragmento XML do plugin
     */
    private static String pluginXml(String id, String version) {
        return """
                <plugin id="%s">
                  <name>Renda</name>
                  <version>%s</version>
                  <description>Módulo de controle de investimentos</description>
                  <url>https://girotodenis.github.io/nexusmod-plugin-renda/</url>
                  <sha256>%s</sha256>
                  <sizeBytes>48213</sizeBytes>
                  <minAppVersion>0.0.1</minAppVersion>
                  <releaseNotes>Correções e novo painel de ativos.</releaseNotes>
                  <publishedAt>2026-12-15T12:00:00Z</publishedAt>
                </plugin>
                """.formatted(id, version, VALID_SHA);
    }

    /**
     * Verifica que um XML de catálogo válido gera os releases com metadados
     * completos e que a URL de download é derivada por fallback quando ausente.
     *
     * O cenário sobe um catálogo schema versão 1 com um plugin e executa
     * {@code fetch}. O resultado esperado inclui versão do schema, data de
     * atualização, todos os campos do release (incluindo URL de download calculada a
     * partir da página), cabeçalhos {@code Accept} e {@code If-None-Match} iniciais,
     * persistência do ETag e registro da última verificação.
     */
    @Test
    void xmlValidoGeraCatalogoEFallbackDeDownload() throws IOException {
        List<String> acceptHeaders = new CopyOnWriteArrayList<>();
        List<String> ifNoneMatchHeaders = new CopyOnWriteArrayList<>();
        startServer(exchange -> {
            acceptHeaders.add(exchange.getRequestHeaders().getFirst("Accept"));
            ifNoneMatchHeaders.add(exchange.getRequestHeaders().getFirst("If-None-Match"));
            respond(exchange, 200, catalogXml(pluginXml("renda-plugin", "1.2.0")), "\"etag-1\"");
        });

        PluginCatalog catalog = newClient().fetch();

        assertEquals(1, catalog.schemaVersion());
        assertEquals(Instant.parse("2026-12-15T12:00:00Z"), catalog.updatedAt());
        assertEquals(1, catalog.releases().size());
        PluginRelease release = catalog.releases().get(0);
        assertEquals("renda-plugin", release.pluginId());
        assertEquals("Renda", release.name());
        assertEquals("Módulo de controle de investimentos", release.description());
        assertEquals("1.2.0", release.version());
        assertEquals("0.0.1", release.minAppVersion());
        assertEquals("https://girotodenis.github.io/nexusmod-plugin-renda/", release.pageUrl());
        assertEquals(
                "https://girotodenis.github.io/nexusmod-plugin-renda/releases/renda-plugin-1.2.0.jar",
                release.downloadUrl());
        assertEquals(VALID_SHA, release.sha256());
        assertEquals(48213L, release.sizeBytes());
        assertEquals("Correções e novo painel de ativos.", release.notes());
        assertEquals(Instant.parse("2026-12-15T12:00:00Z"), release.publishedAt());

        assertEquals("application/xml", acceptHeaders.get(0));
        assertNull(ifNoneMatchHeaders.get(0));
        assertEquals("\"etag-1\"", settings.etag());
        assertTrue(settings.lastCheckedAt().isPresent());
    }

    /**
     * Verifica que campos opcionais ausentes no XML assumem padrões: versão mínima
     * {@code 0.0.0}, notas vazias, data de publicação {@code null} e normalização da
     * URL da página com barra final.
     */
    @Test
    void camposOpcionaisUsamPadroes() throws IOException {
        String xml = catalogXml("""
                <plugin id="renda-plugin">
                  <name>Renda</name>
                  <version>1.0.0</version>
                  <description></description>
                  <url>https://girotodenis.github.io/nexusmod-plugin-renda</url>
                  <sha256>%s</sha256>
                  <sizeBytes>1024</sizeBytes>
                </plugin>
                """.formatted(VALID_SHA));
        startServer(exchange -> respond(exchange, 200, xml, null));

        PluginRelease release = newClient().fetch().releases().get(0);
        assertEquals("0.0.0", release.minAppVersion());
        assertEquals("", release.notes());
        assertNull(release.publishedAt());
        assertEquals("https://girotodenis.github.io/nexusmod-plugin-renda/", release.pageUrl());
        assertEquals(
                "https://girotodenis.github.io/nexusmod-plugin-renda/releases/renda-plugin-1.0.0.jar",
                release.downloadUrl());
    }

    /**
     * Verifica que um elemento {@code downloadUrl} explícito no XML do plugin é
     * utilizado como URL de download do release.
     */
    @Test
    void usaDownloadUrlExplicito() throws IOException {
        String explicit = "https://github.com/girotodenis/plugin-renda/releases/download/v1.2.0/renda.jar";
        String xml = catalogXml(pluginXml("renda-plugin", "1.2.0")
                .replace("</url>", "</url><downloadUrl>" + explicit + "</downloadUrl>"));
        startServer(exchange -> respond(exchange, 200, xml, null));

        PluginRelease release = newClient().fetch().releases().get(0);
        assertEquals(explicit, release.downloadUrl());
    }

    /**
     * Verifica que uma resposta HTTP 304 (Not Modified) reaproveita o catálogo em
     * cache, mantendo a mesma instância e reportando {@code notModified}.
     *
     * O cenário realiza dois fetches sequenciais: o primeiro recebe 200 com ETag e o
     * segundo envia {@code If-None-Match} e recebe 304. O resultado esperado é que o
     * segundo resultado indique cache mantido, com a mesma instância de catálogo e o
     * ETag persistido.
     */
    @Test
    void retorna304MantendoUltimoCatalogoComCache() throws IOException {
        List<String> ifNoneMatchHeaders = new CopyOnWriteArrayList<>();
        String xml = catalogXml(pluginXml("renda-plugin", "1.2.0"));
        startServer(exchange -> {
            String header = exchange.getRequestHeaders().getFirst("If-None-Match");
            ifNoneMatchHeaders.add(header);
            if ("\"v1\"".equals(header)) {
                exchange.sendResponseHeaders(304, -1);
            } else {
                respond(exchange, 200, xml, "\"v1\"");
            }
        });

        PluginCatalogClient client = newClient();
        PluginCatalog first = client.fetch();
        CatalogFetchResult second = client.fetchResult();

        assertTrue(second.notModified());
        assertSame(first, second.catalog());
        assertEquals(2, ifNoneMatchHeaders.size());
        assertNull(ifNoneMatchHeaders.get(0));
        assertEquals("\"v1\"", ifNoneMatchHeaders.get(1));
        assertEquals("\"v1\"", settings.etag());
    }

    /**
     * Verifica que, após reinício (ETag persistido mas sem cache em memória), o
     * cliente faz uma requisição completa sem {@code If-None-Match} para obter o
     * catálogo relevante.
     */
    @Test
    void reinicioComEtagPersistidoSemCacheFazGetCompleto() throws IOException {
        List<String> ifNoneMatchHeaders = new CopyOnWriteArrayList<>();
        String xml = catalogXml(pluginXml("renda-plugin", "1.2.0"));
        startServer(exchange -> {
            ifNoneMatchHeaders.add(exchange.getRequestHeaders().getFirst("If-None-Match"));
            respond(exchange, 200, xml, "\"v1\"");
        });
        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_CATALOG_ETAG, "\"v1\"");

        PluginCatalog catalog = newClient().fetch();

        assertEquals(1, catalog.releases().size());
        assertEquals(1, ifNoneMatchHeaders.size());
        assertNull(ifNoneMatchHeaders.get(0));
    }

    /**
     * Verifica que uma resposta 304 sem catálogo em cache em memória faz o cliente
     * refazer a requisição sem {@code If-None-Match}, obtendo o corpo completo.
     *
     * O cenário responde 304 na primeira chamada e 200 na segunda. O resultado
     * esperado é o catálogo populado e duas requisições sem cabeçalho
     * {@code If-None-Match}.
     */
    @Test
    void retorna304SemCacheEmMemoriaRefazSemIfNoneMatch() throws IOException {
        List<String> ifNoneMatchHeaders = new CopyOnWriteArrayList<>();
        AtomicInteger calls = new AtomicInteger();
        String xml = catalogXml(pluginXml("renda-plugin", "1.2.0"));
        startServer(exchange -> {
            ifNoneMatchHeaders.add(exchange.getRequestHeaders().getFirst("If-None-Match"));
            if (calls.getAndIncrement() == 0) {
                exchange.sendResponseHeaders(304, -1);
            } else {
                respond(exchange, 200, xml, "\"v2\"");
            }
        });

        PluginCatalog catalog = newClient().fetch();

        assertEquals(1, catalog.releases().size());
        assertEquals(2, ifNoneMatchHeaders.size());
        assertNull(ifNoneMatchHeaders.get(0));
        assertNull(ifNoneMatchHeaders.get(1));
    }

    /**
     * Verifica que respostas HTTP 404 e 500 resultam em
     * {@link PluginUpdateErrorCode#CATALOG_UNAVAILABLE}.
     */
    @Test
    void erro404E500RetornamCatalogUnavailable() throws IOException {
        startServer(exchange -> exchange.sendResponseHeaders(404, -1));
        PluginUpdateException notFound = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_UNAVAILABLE, notFound.getErrorCode());

        server.stop(0);
        server = null;
        startServer(exchange -> exchange.sendResponseHeaders(500, -1));
        PluginUpdateException serverError = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_UNAVAILABLE, serverError.getErrorCode());
    }

    /**
     * Verifica que o estouro do timeout de requisição resulta em
     * {@link PluginUpdateErrorCode#CATALOG_UNAVAILABLE}.
     */
    @Test
    void timeoutRetornaCatalogUnavailable() throws IOException {
        startServer(exchange -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });

        PluginUpdateException error = assertThrows(PluginUpdateException.class,
                () -> newClient(Duration.ofMillis(200), PluginUpdateSettings.MAX_CATALOG_XML_BYTES).fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_UNAVAILABLE, error.getErrorCode());
    }

    /**
     * Verifica que um XML malformado resulta em
     * {@link PluginUpdateErrorCode#CATALOG_INVALID}.
     */
    @Test
    void xmlMalformadoRetornaCatalogInvalid() throws IOException {
        startServer(exchange -> respond(exchange, 200, "<plugins schemaVersion=\"1\"><plugin>", null));

        PluginUpdateException error = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_INVALID, error.getErrorCode());
    }

    /**
     * Verifica que documentos XML com {@code DOCTYPE} e entidades externas (XXE)
     * são rejeitados com {@link PluginUpdateErrorCode#CATALOG_INVALID}, evitando
     * leitura de arquivos locais.
     */
    @Test
    void doctypeEXXESaoRejeitados() throws IOException {
        String xxe = """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plugins [
                  <!ENTITY xxe SYSTEM "file:///etc/hostname">
                ]>
                <plugins schemaVersion="1">
                  <plugin id="renda-plugin">
                    <name>&xxe;</name>
                    <version>1.0.0</version>
                    <description>x</description>
                    <url>https://girotodenis.github.io/nexusmod-plugin-renda/</url>
                    <sha256>%s</sha256>
                    <sizeBytes>1024</sizeBytes>
                  </plugin>
                </plugins>
                """.formatted(VALID_SHA);
        startServer(exchange -> respond(exchange, 200, xxe, null));

        PluginUpdateException error = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_INVALID, error.getErrorCode());
    }

    /**
     * Verifica que versões de schema desconhecidas ou ausentes resultam em
     * {@link PluginUpdateErrorCode#CATALOG_INVALID}.
     */
    @Test
    void schemaVersionDesconhecidoOuAusenteRetornaCatalogInvalid() throws IOException {
        startServer(exchange -> respond(exchange, 200,
                "<plugins schemaVersion=\"3\"><updatedAt>2026-12-15T12:00:00Z</updatedAt></plugins>", null));
        PluginUpdateException unknown = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_INVALID, unknown.getErrorCode());

        server.stop(0);
        server = null;
        startServer(exchange -> respond(exchange, 200, "<plugins></plugins>", null));
        PluginUpdateException missing = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_INVALID, missing.getErrorCode());
    }

    /**
     * Verifica que a ausência de campos obrigatórios ({@code name}, {@code sha256} e
     * {@code sizeBytes}) produz {@link PluginUpdateErrorCode#CATALOG_INVALID} com
     * mensagem identificando o plugin e o campo ausente.
     */
    @Test
    void camposObrigatoriosAusentesRetornamCatalogInvalidComNomeDoCampo() throws IOException {
        String missingName = catalogXml(pluginXml("renda-plugin", "1.0.0")
                .replace("<name>Renda</name>", ""));
        startServer(exchange -> respond(exchange, 200, missingName, null));
        PluginUpdateException error = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_INVALID, error.getErrorCode());
        assertTrue(error.getMessage().contains("renda-plugin"));
        assertTrue(error.getMessage().contains("name"));

        server.stop(0);
        server = null;
        String missingSha = catalogXml(pluginXml("renda-plugin", "1.0.0")
                .replace("<sha256>" + VALID_SHA + "</sha256>", ""));
        startServer(exchange -> respond(exchange, 200, missingSha, null));
        PluginUpdateException shaError = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_INVALID, shaError.getErrorCode());
        assertTrue(shaError.getMessage().contains("sha256"));

        server.stop(0);
        server = null;
        String missingSize = catalogXml(pluginXml("renda-plugin", "1.0.0")
                .replace("<sizeBytes>48213</sizeBytes>", ""));
        startServer(exchange -> respond(exchange, 200, missingSize, null));
        PluginUpdateException sizeError = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_INVALID, sizeError.getErrorCode());
        assertTrue(sizeError.getMessage().contains("sizeBytes"));
    }

    /**
     * Verifica que valores inválidos de hash (formato ou maiúsculas), versão fora do
     * padrão semântico, tamanho zero ou acima do máximo, identificador com caracteres
     * inválidos, URLs HTTP ou de host proibido, {@code downloadUrl} proibida, versão
     * mínima inválida e data de publicação malformada resultam em
     * {@link PluginUpdateErrorCode#CATALOG_INVALID}.
     */
    @Test
    void hashVersaoTamanhoEIdInvalidosRetornamCatalogInvalid() throws IOException {
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace(VALID_SHA, "abc"));
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace(VALID_SHA, VALID_SHA.toUpperCase()));
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace("<version>1.0.0</version>", "<version>v1</version>"));
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace("<sizeBytes>48213</sizeBytes>", "<sizeBytes>0</sizeBytes>"));
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace("<sizeBytes>48213</sizeBytes>", "<sizeBytes>" + (PluginUpdateSettings.MAX_JAR_BYTES + 1) + "</sizeBytes>"));
        assertInvalidCatalog(pluginXml("Renda_Plugin", "1.0.0"));
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace("https://girotodenis.github.io/nexusmod-plugin-renda/",
                        "http://girotodenis.github.io/nexusmod-plugin-renda/"));
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace("https://girotodenis.github.io/nexusmod-plugin-renda/",
                        "https://evil.example.com/plugin/"));
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace("</url>", "</url><downloadUrl>https://evil.example.com/renda.jar</downloadUrl>"));
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace("<minAppVersion>0.0.1</minAppVersion>", "<minAppVersion>zero</minAppVersion>"));
        assertInvalidCatalog(pluginXml("renda-plugin", "1.0.0")
                .replace("<publishedAt>2026-12-15T12:00:00Z</publishedAt>", "<publishedAt>ontem</publishedAt>"));
    }

    /**
     * Sobe um catálogo contendo o bloco de plugin informado e verifica que o fetch
     * falha com {@link PluginUpdateErrorCode#CATALOG_INVALID}.
     *
     * @param pluginBlock fragmento XML do plugin a ser validado
     * @throws IOException se ocorrer erro ao iniciar o servidor ou responder
     */
    private void assertInvalidCatalog(String pluginBlock) throws IOException {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        startServer(exchange -> respond(exchange, 200, catalogXml(pluginBlock), null));
        PluginUpdateException error = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_INVALID, error.getErrorCode());
    }

    /**
     * Verifica que identificadores de plugin duplicados no catálogo resultam em
     * {@link PluginUpdateErrorCode#CATALOG_INVALID} com menção a duplicidade.
     */
    @Test
    void idsDuplicadosRetornamCatalogInvalid() throws IOException {
        String xml = catalogXml(pluginXml("renda-plugin", "1.0.0") + pluginXml("renda-plugin", "1.1.0"));
        startServer(exchange -> respond(exchange, 200, xml, null));

        PluginUpdateException error = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_INVALID, error.getErrorCode());
        assertTrue(error.getMessage().contains("duplicado"));
    }

    /**
     * Verifica que um corpo de resposta maior que o limite de 256 KiB resulta em
     * {@link PluginUpdateErrorCode#CATALOG_TOO_LARGE}.
     */
    @Test
    void corpoMaiorQue256KbRetornaCatalogTooLarge() throws IOException {
        String padding = " ".repeat(PluginUpdateSettings.MAX_CATALOG_XML_BYTES);
        String xml = catalogXml(pluginXml("renda-plugin", "1.0.0") + padding);
        startServer(exchange -> respond(exchange, 200, xml, null));

        PluginUpdateException error = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_TOO_LARGE, error.getErrorCode());
    }

    /**
     * Verifica que um corpo que excede o limite configurado é rejeitado mesmo quando
     * a resposta não declara {@code Content-Length}.
     */
    @Test
    void corpoGrandeSemContentLengthRetornaCatalogTooLarge() throws IOException {
        byte[] bytes = catalogXml(pluginXml("renda-plugin", "1.0.0"))
                .getBytes(StandardCharsets.UTF_8);
        startServer(exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });

        PluginUpdateException error = assertThrows(PluginUpdateException.class,
                () -> newClient(Duration.ofSeconds(5), 64).fetch());
        assertEquals(PluginUpdateErrorCode.CATALOG_TOO_LARGE, error.getErrorCode());
    }

    /**
     * Verifica que a troca da URL do catálogo invalida o cache em memória e o ETag,
     * fazendo a próxima requisição ocorrer sem {@code If-None-Match} e retornar o
     * catálogo do novo endereço.
     */
    @Test
    void trocaDeUrlInvalidaCacheEhEtag() throws IOException {
        List<String> ifNoneMatchHeaders = new CopyOnWriteArrayList<>();
        String xmlV1 = catalogXml(pluginXml("renda-plugin", "1.0.0"));
        String xmlV2 = catalogXml(pluginXml("renda-plugin", "2.0.0"));
        startServer(exchange -> {
            ifNoneMatchHeaders.add(exchange.getRequestHeaders().getFirst("If-None-Match"));
            if ("/outro.xml".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, xmlV2, "\"etag-2\"");
            } else {
                respond(exchange, 200, xmlV1, "\"etag-1\"");
            }
        });

        PluginCatalogClient client = newClient();
        assertEquals("1.0.0", client.fetch().releases().get(0).version());
        assertEquals("\"etag-1\"", settings.etag());

        settingsService.set(PluginUpdateSettings.NAMESPACE,
                PluginUpdateSettings.KEY_CATALOG_URL, baseUrl + "/outro.xml");
        PluginCatalog catalog = client.fetch();

        assertEquals("2.0.0", catalog.releases().get(0).version());
        assertEquals("\"etag-2\"", settings.etag());
        assertEquals(2, ifNoneMatchHeaders.size());
        assertNull(ifNoneMatchHeaders.get(1));
    }

    /**
     * Verifica que {@code invalidateCache} limpa o catálogo em cache e o ETag
     * persistido, fazendo o próximo fetch ser uma requisição completa sem
     * {@code If-None-Match}.
     */
    @Test
    void invalidateCacheLimpaCatalogoEEtag() throws IOException {
        List<String> ifNoneMatchHeaders = new CopyOnWriteArrayList<>();
        String xml = catalogXml(pluginXml("renda-plugin", "1.0.0"));
        startServer(exchange -> {
            ifNoneMatchHeaders.add(exchange.getRequestHeaders().getFirst("If-None-Match"));
            respond(exchange, 200, xml, "\"etag-1\"");
        });

        PluginCatalogClient client = newClient();
        client.fetch();
        assertTrue(client.cachedCatalog().isPresent());
        assertEquals("\"etag-1\"", settings.etag());

        client.invalidateCache();

        assertTrue(client.cachedCatalog().isEmpty());
        assertEquals("", settings.etag());
        client.fetch();
        assertEquals(2, ifNoneMatchHeaders.size());
        assertNull(ifNoneMatchHeaders.get(1));
    }

    /**
     * Verifica que a construção do cliente não realiza nenhuma chamada de rede e
     * que o catálogo em cache permanece vazio até o primeiro fetch.
     */
    @Test
    void construtorNaoFazRede() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        startServer(exchange -> {
            calls.incrementAndGet();
            respond(exchange, 200, catalogXml(pluginXml("renda-plugin", "1.0.0")), null);
        });

        PluginUpdateSettings settings1 = new PluginUpdateSettings(settingsService);
        PluginCatalogClient client = new PluginCatalogClient(settings1);
        newClient();

        assertEquals(0, calls.get());
        assertTrue(client.cachedCatalog().isEmpty());
        assertNotNull(settings1.catalogUrl());
    }

    /**
     * Verifica que o cliente segue redirecionamentos HTTP locais e persiste o ETag
     * da resposta final.
     */
    @Test
    void segueRedirecionamentoLocal() throws IOException {
        String xml = catalogXml(pluginXml("renda-plugin", "1.0.0"));
        startServer(exchange -> {
            if ("/plugins.xml".equals(exchange.getRequestURI().getPath())) {
                exchange.getResponseHeaders().add("Location", "/real.xml");
                exchange.sendResponseHeaders(302, -1);
            } else {
                respond(exchange, 200, xml, "\"etag-real\"");
            }
        });

        PluginCatalog catalog = newClient().fetch();

        assertEquals(1, catalog.releases().size());
        assertEquals("\"etag-real\"", settings.etag());
    }

    /**
     * Verifica que uma URL de catálogo inválida, configurada no serviço ou como
     * propriedade do sistema, resulta em
     * {@link PluginUpdateErrorCode#INVALID_CONFIGURATION}.
     */
    @Test
    void erroDeConfiguracaoDeUrlRetornaInvalidConfiguration() throws IOException {
        startServer(exchange -> respond(exchange, 200, catalogXml(""), null));
        settingsService.set(PluginUpdateSettings.NAMESPACE,
                PluginUpdateSettings.KEY_CATALOG_URL, "ftp://invalido/catalogo.xml");
        System.setProperty(PluginUpdateSettings.KEY_CATALOG_URL, "http://example.com/plugins.xml");

        PluginUpdateException error = assertThrows(PluginUpdateException.class, () -> newClient().fetch());
        assertEquals(PluginUpdateErrorCode.INVALID_CONFIGURATION, error.getErrorCode());
    }

    /**
     * Verifica que um catálogo válido sem plugins é aceito, gerando um catálogo com
     * lista de releases vazia e schema versão 1.
     */
    @Test
    void catalogoSemPluginsEhValido() throws IOException {
        startServer(exchange -> respond(exchange, 200, catalogXml(""), null));

        PluginCatalog catalog = newClient().fetch();

        assertEquals(0, catalog.releases().size());
        assertEquals(1, catalog.schemaVersion());
    }

    /**
     * Verifica o fluxo do catálogo schema versão 2: o catálogo lista metadados
     * mínimos e o cliente busca o {@code plugin.xml} de cada plugin para obter a
     * versão, o release, o hash, o tamanho e os demais campos.
     *
     * O cenário serve um catálogo v2 e o metadado do plugin em rotas distintas. O
     * resultado esperado é um release completo, na ordem das requisições esperada
     * ({@code /plugins.xml} e {@code /plugin-renda/plugin.xml}).
     */
    @Test
    void catalogoMinimoV2LeMetadadosDoPluginXml() throws IOException {
        List<String> paths = new CopyOnWriteArrayList<>();
        String minimal = """
                <?xml version="1.0" encoding="UTF-8"?>
                <plugins schemaVersion="2">
                  <updatedAt>2026-12-15T12:00:00Z</updatedAt>
                  <plugin id="renda-plugin">
                    <name>Renda</name>
                    <description>Módulo de controle de investimentos</description>
                    <url>%s/plugin-renda/</url>
                  </plugin>
                </plugins>
                """;
        String metadata = """
                <?xml version="1.0" encoding="UTF-8"?>
                <plugin id="renda-plugin">
                  <name>Renda</name>
                  <version>1.2.0</version>
                  <description>Módulo de controle de investimentos</description>
                  <release version="1.2.0" publishedAt="2026-12-15T12:00:00Z">
                    <downloadUrl>https://github.com/girotodenis/plugin-renda/releases/download/v1.2.0/renda.jar</downloadUrl>
                    <sha256>%s</sha256>
                    <sizeBytes>48213</sizeBytes>
                    <minAppVersion>0.0.1</minAppVersion>
                    <notes>Correções e novo painel de ativos.</notes>
                  </release>
                </plugin>
                """.formatted(VALID_SHA);
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            paths.add(path);
            if ("/plugins.xml".equals(path)) {
                respond(exchange, 200, minimal.formatted(baseUrl), "\"cat-1\"");
            } else if ("/plugin-renda/plugin.xml".equals(path)) {
                respond(exchange, 200, metadata, "\"meta-1\"");
            } else {
                respond(exchange, 404, "{}", null);
            }
        });

        PluginCatalog catalog = newClient().fetch();

        assertEquals(2, catalog.schemaVersion());
        assertEquals(1, catalog.releases().size());
        PluginRelease release = catalog.releases().get(0);
        assertEquals("renda-plugin", release.pluginId());
        assertEquals("Renda", release.name());
        assertEquals("Módulo de controle de investimentos", release.description());
        assertEquals("1.2.0", release.version());
        assertEquals("0.0.1", release.minAppVersion());
        assertEquals("https://github.com/girotodenis/plugin-renda/releases/download/v1.2.0/renda.jar",
                release.downloadUrl());
        assertEquals(VALID_SHA, release.sha256());
        assertEquals(48213L, release.sizeBytes());
        assertEquals("Correções e novo painel de ativos.", release.notes());
        assertEquals(Instant.parse("2026-12-15T12:00:00Z"), release.publishedAt());
        assertEquals(List.of("/plugins.xml", "/plugin-renda/plugin.xml"), paths);
    }

    @Test
    void catalogoLatin1DeclaradoAceitaBytesUtf8OuLatin1() throws IOException {
        String catalog = """
                <?xml version="1.0" encoding="ISO-8859-1"?>
                <plugins schemaVersion="2">
                  <plugin id="renda-plugin">
                    <name>Gestão</name>
                    <description>Validação e gráficos</description>
                    <url>%s/plugin-renda/</url>
                  </plugin>
                </plugins>
                """;
        String metadata = """
                <?xml version="1.0" encoding="ISO-8859-1"?>
                <plugin id="renda-plugin">
                  <release version="1.2.0">
                    <sha256>%s</sha256>
                    <sizeBytes>1024</sizeBytes>
                    <notes>Correções</notes>
                  </release>
                </plugin>
                """.formatted(VALID_SHA);
        AtomicInteger encoding = new AtomicInteger();
        startServer(exchange -> {
            String xml = exchange.getRequestURI().getPath().equals("/plugins.xml")
                    ? catalog.formatted(baseUrl) : metadata;
            byte[] bytes = xml.getBytes(encoding.get() == 0
                    ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1);
            exchange.getResponseHeaders().add("Content-Type", "application/xml");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });

        for (int i = 0; i < 2; i++) {
            encoding.set(i);
            PluginRelease release = newClient().fetch().releases().get(0);
            assertEquals("Gestão", release.name());
            assertEquals("Validação e gráficos", release.description());
            assertEquals("Correções", release.notes());
        }
    }

    /**
     * Verifica que, mesmo quando o catálogo v2 responde 304, os {@code plugin.xml}
     * são revalidados, enviando {@code If-None-Match} e atualizando o catálogo em
     * cache com versões mais recentes.
     *
     * O cenário realiza dois fetches; o segundo recebe 304 para o catálogo e 200 com
     * nova versão para os metadados. O resultado esperado é {@code notModified} com a
     * versão atualizada retornada e armazenada em cache.
     */
    @Test
    void catalogoV2RevalidaPluginXmlMesmoCom304DoCatalogo() throws IOException {
        List<String> metadataIfNoneMatch = new CopyOnWriteArrayList<>();
        AtomicInteger metadataCalls = new AtomicInteger();
        String minimal = """
                <?xml version="1.0" encoding="UTF-8"?>
                <plugins schemaVersion="2">
                  <plugin id="renda-plugin">
                    <name>Renda</name>
                    <description>Descrição</description>
                    <url>%s/plugin-renda/</url>
                  </plugin>
                </plugins>
                """;
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/plugins.xml".equals(path)) {
                String header = exchange.getRequestHeaders().getFirst("If-None-Match");
                if ("\"cat-1\"".equals(header)) {
                    exchange.sendResponseHeaders(304, -1);
                } else {
                    respond(exchange, 200, minimal.formatted(baseUrl), "\"cat-1\"");
                }
                return;
            }
            if ("/plugin-renda/plugin.xml".equals(path)) {
                metadataIfNoneMatch.add(exchange.getRequestHeaders().getFirst("If-None-Match"));
                String version = metadataCalls.getAndIncrement() == 0 ? "1.2.0" : "1.3.0";
                String metadata = """
                        <plugin id="renda-plugin">
                          <version>%s</version>
                          <release version="%s">
                            <sha256>%s</sha256>
                            <sizeBytes>1024</sizeBytes>
                          </release>
                        </plugin>
                        """.formatted(version, version, VALID_SHA);
                respond(exchange, 200, metadata, "\"meta-" + metadataCalls.get() + "\"");
                return;
            }
            respond(exchange, 404, "{}", null);
        });

        PluginCatalogClient client = newClient();
        assertEquals("1.2.0", client.fetch().releases().get(0).version());
        CatalogFetchResult second = client.fetchResult();

        assertTrue(second.notModified());
        assertEquals("1.3.0", second.catalog().releases().get(0).version());
        assertEquals("1.3.0", client.cachedCatalog().orElseThrow().releases().get(0).version());
        assertEquals(2, metadataIfNoneMatch.size());
        assertNull(metadataIfNoneMatch.get(0));
        assertEquals("\"meta-1\"", metadataIfNoneMatch.get(1));
    }

    /**
     * Verifica que a falha na obtenção do {@code plugin.xml} de um plugin (por
     * exemplo, 404) não impede o processamento dos demais plugins do catálogo v2.
     */
    @Test
    void falhaDeMetadadosDeUmPluginNaoImpedeOsDemais() throws IOException {
        String minimal = """
                <?xml version="1.0" encoding="UTF-8"?>
                <plugins schemaVersion="2">
                  <plugin id="plugin-a">
                    <name>A</name>
                    <description>A</description>
                    <url>%s/plugin-a/</url>
                  </plugin>
                  <plugin id="plugin-b">
                    <name>B</name>
                    <description>B</description>
                    <url>%s/plugin-b/</url>
                  </plugin>
                </plugins>
                """;
        String metadata = """
                <plugin id="plugin-b">
                  <version>1.0.0</version>
                  <release version="1.0.0">
                    <sha256>%s</sha256>
                    <sizeBytes>1024</sizeBytes>
                  </release>
                </plugin>
                """.formatted(VALID_SHA);
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/plugins.xml".equals(path)) {
                respond(exchange, 200, minimal.formatted(baseUrl, baseUrl), null);
            } else if ("/plugin-b/plugin.xml".equals(path)) {
                respond(exchange, 200, metadata, null);
            } else {
                exchange.sendResponseHeaders(404, -1);
            }
        });

        PluginCatalog catalog = newClient().fetch();

        assertEquals(1, catalog.releases().size());
        assertEquals("plugin-b", catalog.releases().get(0).pluginId());
    }

    /**
     * Verifica que o cliente segue redirecionamentos manualmente tanto para o
     * catálogo quanto para o {@code plugin.xml}, mesmo quando o {@link HttpClient}
     * está configurado para não seguir redirecionamentos automaticamente.
     */
    @Test
    void segueRedirecionamentosManualmenteInclusiveMetadados() throws IOException {
        String catalog = """
                <?xml version="1.0" encoding="UTF-8"?>
                <plugins schemaVersion="2">
                  <plugin id="renda-plugin">
                    <name>Renda</name>
                    <description>Descrição</description>
                    <url>%s/plugin-renda/</url>
                  </plugin>
                </plugins>
                """;
        String metadata = """
                <plugin id="renda-plugin">
                  <version>1.2.0</version>
                  <release version="1.2.0">
                    <sha256>%s</sha256>
                    <sizeBytes>1024</sizeBytes>
                  </release>
                </plugin>
                """.formatted(VALID_SHA);
        List<String> paths = new CopyOnWriteArrayList<>();
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            paths.add(path);
            if ("/plugins.xml".equals(path)) {
                exchange.getResponseHeaders().add("Location", "/catalog-real.xml");
                exchange.sendResponseHeaders(302, -1);
            } else if ("/catalog-real.xml".equals(path)) {
                respond(exchange, 200, catalog.formatted(baseUrl), null);
            } else if ("/plugin-renda/plugin.xml".equals(path)) {
                exchange.getResponseHeaders().add("Location", "/metadata-real.xml");
                exchange.sendResponseHeaders(302, -1);
            } else if ("/metadata-real.xml".equals(path)) {
                respond(exchange, 200, metadata, null);
            } else {
                exchange.sendResponseHeaders(404, -1);
            }
        });
        HttpClient noRedirect = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        PluginCatalogClient client = new PluginCatalogClient(
                settings, noRedirect, Duration.ofSeconds(5),
                PluginUpdateSettings.MAX_CATALOG_XML_BYTES, true);

        PluginCatalog result = client.fetch();

        assertEquals(2, result.schemaVersion());
        assertEquals("1.2.0", result.releases().get(0).version());
        assertEquals(List.of(
                "/plugins.xml", "/catalog-real.xml",
                "/plugin-renda/plugin.xml", "/metadata-real.xml"), paths);
    }
}


