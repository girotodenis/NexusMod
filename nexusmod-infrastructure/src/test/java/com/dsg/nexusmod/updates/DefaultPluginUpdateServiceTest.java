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

/**
 * Testa de ponta a ponta {@link DefaultPluginUpdateService}, integrando
 * catálogo, downloader, validador, instalador, backups e armazenamento de
 * configurações contra um servidor HTTP local.
 *
 * Os cenários cobrem verificação de atualizações, instalação de plugins e de
 * dependências, atualização de plugins ativos e desabilitados, rollbacks, falhas
 * de download/validação, verificação automática vs. manual, troca de URL do
 * catálogo, concorrência de operações, agendamento periódico e catálogo schema
 * versão 2.
 */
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

    /**
     * Prepara o ambiente completo do teste: servidor HTTP local programável,
     * serviço de configurações em memória, adaptador PF4J/OSGi, caminhos, backup
     * store, validador, cliente de catálogo, downloader especializado, instalador e
     * mocks de hooks, watcher e scheduler.
     *
     * @throws IOException se não for possível criar diretórios ou iniciar o servidor
     */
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

    /**
     * Limpa propriedades do sistema, fecha o serviço sob teste e encerra o servidor
     * HTTP e seu executor ao final de cada teste.
     */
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

    /**
     * Remove as propriedades do sistema de URL do catálogo, verificação automática
     * e intervalo de verificação.
     */
    private void clearSystemProperties() {
        System.clearProperty(PluginUpdateSettings.KEY_CATALOG_URL);
        System.clearProperty(PluginUpdateSettings.KEY_UPDATE_AUTO_CHECK);
        System.clearProperty(PluginUpdateSettings.KEY_UPDATE_INTERVAL_HOURS);
    }

    /**
     * Cria o serviço de atualização usando o cliente de catálogo, o downloader e o
     * instalador padrão do teste.
     *
     * @return instância do serviço pronta para uso
     */
    private DefaultPluginUpdateService newService() {
        return newService(catalogClient, downloader, installer);
    }

    /**
     * Cria o serviço de atualização com colaboradores customizados e inicializa o
     * executor de trabalho e o scheduler de gravação.
     *
     * @param client cliente de catálogo a utilizar
     * @param dl downloader a utilizar
     * @param inst instalador a utilizar
     * @return instância do serviço pronta para uso
     */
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

    /**
     * Gera e instala diretamente pelo adaptador a versão informada do plugin de
     * teste na pasta de plugins.
     *
     * @param version versão a instalar
     * @return caminho do JAR instalado
     * @throws IOException se ocorrer erro ao gerar o JAR
     */
    private Path installInitial(String version) throws IOException {
        Path jar = PluginJarFixture.writeInstallableJar(paths.pluginsDir(),
                PLUGIN_ID + "-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
        assertTrue(adapter.install(jar).success());
        return jar;
    }

    /**
     * Gera um JAR instalável candidato do plugin de teste para a versão informada.
     *
     * @param version versão do candidato
     * @return caminho do JAR candidato
     * @throws IOException se ocorrer erro ao gerar o JAR
     */
    private Path candidateJar(String version) throws IOException {
        return PluginJarFixture.writeInstallableJar(tempDir.resolve("candidates"),
                PLUGIN_ID + "-" + version + ".jar", PLUGIN_ID, version, HOMEPAGE);
    }

    /**
     * Configura o servidor local para servir o XML de catálogo em
     * {@code /plugins.xml} e os bytes do JAR em qualquer rota sob
     * {@code /releases/}.
     *
     * @param catalogXml conteúdo XML do catálogo
     * @param jarBytes bytes do JAR a servir
     */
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

    /**
     * Configura o servidor local para servir o catálogo em {@code /plugins.xml} e
     * diferentes JARs de acordo com o caminho da requisição.
     *
     * @param catalogXml conteúdo XML do catálogo
     * @param jarsByPath mapa de rotas de download para os respectivos bytes do JAR
     */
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

    /**
     * Gera um JAR instalável candidato para um identificador, versão e expressão de
     * dependências arbitrários.
     *
     * @param pluginId identificador do plugin
     * @param version versão do plugin
     * @param dependencies expressão de dependências do PF4J, opcional
     * @return caminho do JAR candidato
     * @throws IOException se ocorrer erro ao gerar o JAR
     */
    private Path candidateJar(String pluginId, String version, String dependencies) throws IOException {
        return PluginJarFixture.writeInstallableJar(
                tempDir.resolve("candidates"),
                pluginId + "-" + version + ".jar",
                pluginId,
                version,
                "https://girotodenis.github.io/" + pluginId + "/",
                dependencies);
    }

    /**
     * Monta um catálogo schema versão 1 a partir de um mapa de JARs por
     * identificador, calculando hash e tamanho reais de cada arquivo.
     *
     * @param jarsById mapa de identificador do plugin para o caminho do JAR
     * @return documento XML do catálogo com todos os plugins informados
     * @throws IOException se ocorrer erro ao ler hash ou tamanho dos JARs
     */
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

    /**
     * Monta um catálogo schema versão 1 com um único plugin de teste usando os
     * valores informados.
     *
     * @param version versão oferecida no catálogo
     * @param minAppVersion versão mínima do aplicativo exigida
     * @param sha256 hash SHA-256 esperado do JAR
     * @param sizeBytes tamanho esperado do JAR em bytes
     * @return documento XML do catálogo
     */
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

    /**
     * Gera um catálogo com um único plugin cujo release corresponde ao JAR
     * informado, usando hash e tamanho reais do arquivo.
     *
     * @param jar JAR do plugin
     * @param version versão oferecida
     * @return documento XML do catálogo
     * @throws IOException se ocorrer erro ao ler hash ou tamanho do JAR
     */
    private static String catalogFor(Path jar, String version) throws IOException {
        return catalogXml(version, "0.0.1", PluginArtifactValidator.sha256(jar), Files.size(jar));
    }

    /**
     * Responde a uma requisição HTTP com status, corpo, tipo de conteúdo e ETag
     * opcionais.
     *
     * @param exchange troca HTTP a ser respondida
     * @param status código de status HTTP
     * @param body corpo da resposta
     * @param contentType tipo de conteúdo, ou {@code null} para omitir
     * @param etag valor do cabeçalho {@code ETag}, ou {@code null}
     * @throws IOException se ocorrer erro ao escrever a resposta
     */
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

    /**
     * Aguarda a conclusão de uma operação assíncrona dentro do timeout do teste.
     *
     * @param future operação a aguardar
     * @throws Exception se a operação falhar, for interrompida ou exceder o timeout
     */
    private static void awaitDone(CompletableFuture<Void> future) throws Exception {
        future.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
    }

    /**
     * Aguarda a falha de uma operação assíncrona, verificando que a causa é uma
     * {@link PluginUpdateException}.
     *
     * @param future operação que deve falhar
     * @return exceção de atualização capturada
     * @throws Exception se a operação concluir com sucesso ou ocorrer outro erro
     */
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

    /**
     * Aguarda até que a condição booleana se torne verdadeira ou o timeout expire.
     *
     * @param condition condição a ser verificada periodicamente
     * @param timeout tempo máximo de espera
     * @throws Exception se a thread for interrompida durante a espera
     */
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

    /**
     * Procura o plugin disponível no adaptador, carregado ou desabilitado.
     *
     * @param pluginId identificador do plugin
     * @return plugin disponível ou {@code null} se ausente
     */
    private Plugin available(String pluginId) {
        return adapter.availablePlugins().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    /**
     * Procura o bundle carregado no adaptador.
     *
     * @param pluginId identificador do plugin
     * @return plugin carregado ou {@code null} se ausente
     */
    private Plugin loaded(String pluginId) {
        return adapter.bundles().stream()
                .filter(plugin -> pluginId.equals(plugin.getPluginId()))
                .findFirst()
                .orElse(null);
    }

    /**
     * Verifica que a verificação de catálogo detecta uma versão nova, publica o
     * status atualizado e notifica os listeners mesmo quando um deles lança exceção.
     *
     * O cenário instala {@code 1.0.0}, publica no servidor um catálogo com
     * {@code 2.0.0} e registra dois listeners (um que falha e outro que coleta). A
     * ação executa {@code checkForUpdates(true)}. O resultado esperado é o status com
     * versão instalada, versão mais recente, atualização disponível e release, além
     * de notificação ao listener saudável e registro da última verificação.
     */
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

    /**
     * Verifica que um release que exige versão mínima do aplicativo maior que a
     * atual não é oferecido como atualização e que tentar atualizar resulta em
     * {@link PluginUpdateErrorCode#UPDATE_NOT_AVAILABLE}.
     */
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

    /**
     * Verifica que {@code update} é rejeitado com
     * {@link PluginUpdateErrorCode#UPDATE_NOT_AVAILABLE} antes de qualquer
     * verificação de catálogo e também quando o catálogo indica que não há versão
     * nova disponível.
     */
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

    /**
     * Verifica que um plugin ainda não instalado aparece no status a partir do
     * catálogo e pode ser instalado por {@code install}, com notificação, progresso
     * até 100% e atualização do status para instalado.
     */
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

    /**
     * Verifica as rejeições de {@code install}: antes de consultar o catálogo, para
     * versão incompatível com o aplicativo e para plugin já instalado. Em todos os
     * casos o resultado esperado é
     * {@link PluginUpdateErrorCode#INSTALL_NOT_AVAILABLE}.
     */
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

    /**
     * Verifica que a instalação de um plugin resolve e instala dependências
     * ausentes recursivamente, respeitando a ordem das dependências.
     *
     * O cenário possui três plugins: {@code plugin-a} depende de {@code plugin-b}, que
     * depende de {@code plugin-c}. A ação instala {@code plugin-a}. O resultado
     * esperado é a instalação de C, depois B, depois A, com hooks de UI na ordem
     * correspondente e status de cada um atualizado.
     */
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

    /**
     * Verifica que a instalação falha com
     * {@link PluginUpdateErrorCode#INSTALL_NOT_AVAILABLE} quando uma dependência
     * obrigatória não está presente no catálogo, sem instalar o plugin solicitante.
     */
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

    /**
     * Verifica que dependências circulares entre plugins fazem a instalação falhar
     * com {@link PluginUpdateErrorCode#INSTALL_FAILED} e mensagem indicando o ciclo,
     * sem instalar nenhum dos plugins envolvidos.
     */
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

    /**
     * Verifica que dependências marcadas como opcionais e ausentes no catálogo são
     * ignoradas, permitindo a instalação normal do plugin solicitante.
     */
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

    /**
     * Verifica a atualização de um plugin ativo: instala a nova versão, troca o JAR
     * na pasta de plugins, cria backup da versão anterior, atualiza o status com
     * rollback disponível e aciona hooks, watcher e progresso até 100%.
     */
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

    /**
     * Verifica que a atualização de um plugin desabilitado instala a nova versão sem
     * iniciá-lo, mantendo-o desabilitado e registrando a versão anterior como opção
     * de rollback.
     */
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

    /**
     * Verifica que uma atualização com hash SHA-256 divergente falha com
     * {@link PluginUpdateErrorCode#CHECKSUM_MISMATCH} e mantém intacta a versão
     * instalada anterior, sem backups ou resíduos no cache.
     */
    @Test
    void updateFailsOnInvalidHashAndKeepsInstalledPlugin() throws Exception {
        Path candidate = candidateJar("2.0.0");
        assertUpdateFailure(PluginUpdateErrorCode.CHECKSUM_MISMATCH, "2.0.0", "0".repeat(64),
                Files.size(candidate), 200, Files.readAllBytes(candidate));
    }

    /**
     * Verifica que uma atualização cujo download retorna HTTP 404 falha com
     * {@link PluginUpdateErrorCode#DOWNLOAD_FAILED} e preserva a versão instalada
     * anterior.
     */
    @Test
    void updateFailsOnHttp404AndKeepsInstalledPlugin() throws Exception {
        Path candidate = candidateJar("2.0.0");
        assertUpdateFailure(PluginUpdateErrorCode.DOWNLOAD_FAILED, "2.0.0",
                PluginArtifactValidator.sha256(candidate), Files.size(candidate),
                404, new byte[] { 1, 2, 3 });
    }

    /**
     * Verifica que uma atualização cujo conteúdo baixado não é um JAR válido falha
     * com {@link PluginUpdateErrorCode#INVALID_ARTIFACT} e preserva a versão
     * instalada anterior.
     */
    @Test
    void updateFailsOnInvalidJarAndKeepsInstalledPlugin() throws Exception {
        byte[] invalidJar = "isto não é um jar".getBytes(StandardCharsets.UTF_8);
        assertUpdateFailure(PluginUpdateErrorCode.INVALID_ARTIFACT, "2.0.0",
                PluginJarFixture.sha256Hex(invalidJar), invalidJar.length, 200, invalidJar);
    }

    /**
     * Executa um cenário de atualização que deve falhar na etapa de download ou
     * validação, verificando o código de erro e se o plugin instalado permanece na
     * versão {@code 1.0.0} sem resíduos de cache, backup ou alteração de status.
     *
     * @param expected código de erro esperado
     * @param version versão oferecida pelo catálogo
     * @param sha256 hash SHA-256 anunciado no catálogo
     * @param sizeBytes tamanho anunciado no catálogo
     * @param downloadStatus status HTTP da rota de download
     * @param downloadBody corpo retornado pela rota de download
     * @throws Exception se alguma operação assíncrona falhar inesperadamente
     */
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

    /**
     * Verifica o rollback de um plugin atualizado: rejeita versão desconhecida com
     * {@link PluginUpdateErrorCode#ROLLBACK_UNAVAILABLE}, restaura a versão anterior
     * oferecendo novamente a atualização e permite refazer o rollback para a versão
     * mais nova.
     */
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

    /**
     * Verifica o comportamento diante de falha do catálogo: uma verificação
     * automática ({@code checkForUpdates(false)}) preserva o status anterior sem
     * propagar erro, enquanto a verificação manual propaga
     * {@link PluginUpdateErrorCode#CATALOG_UNAVAILABLE} mantendo o status.
     */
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

    /**
     * Verifica que {@code setCatalogUrl} persiste a nova URL, limpa cache/ETag e
     * status, e dispara a busca no novo endereço; também verifica que uma URL
     * inválida é rejeitada sem alterar a configuração nem repetir a invalidação.
     *
     * O cenário usa um cliente de catálogo falso com controle de bloqueio para
     * observar a ordem das operações. A ação troca a URL, tenta uma URL inválida e
     * libera o fetch. O resultado esperado é persistência da URL válida, limpeza de
     * ETag e status, invalidação uma única vez, fetch do novo endereço e rejeição da
     * URL inválida com {@link IllegalArgumentException}.
     */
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

    /**
     * Verifica que duas verificações de catálogo concorrentes compartilham a mesma
     * execução: a segunda chamada retorna a mesma instância de
     * {@code CompletableFuture} e apenas uma requisição HTTP é feita.
     */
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

    /**
     * Verifica que uma segunda atualização concorrente para o mesmo plugin é
     * rejeitada com {@link PluginUpdateErrorCode#OPERATION_IN_PROGRESS}, enquanto a
     * primeira atualização conclui normalmente após a liberação do download.
     */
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

    /**
     * Verifica que {@code start} agenda a verificação periódica com o intervalo
     * configurado apenas uma vez e que {@code close} encerra o scheduler e o executor
     * de trabalho.
     *
     * O cenário chama {@code start} duas vezes, aguarda a verificação inicial e
     * chama {@code close} duas vezes. O resultado esperado é um único agendamento com
     * atraso inicial e intervalo corretos, status atualizado, encerramento dos
     * executores e impossibilidade de reagendar após o fechamento.
     */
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

    /**
     * Verifica que {@code start} não agenda verificações quando a verificação
     * automática está desabilitada nas configurações, mantendo o scheduler ativo até
     * o {@code close}.
     */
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

    /**
     * Verifica o fluxo completo com catálogo schema versão 2: carrega metadados do
     * {@code plugin.xml}, detecta a atualização {@code 2.0.0}, executa a atualização
     * e reflete o novo status sem atualização pendente.
     */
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

    /**
     * Downloader especializado que reescreve a URL de download do release para
     * apontar para o servidor HTTP local do teste, mantendo hash, tamanho e demais
     * campos originais.
     */
    private static final class LocalDownloader extends PluginDownloader {

        private final String baseUrl;

        /**
         * Cria o downloader local com configuração do downloader base e a URL base do
         * servidor de teste.
         *
         * @param paths caminhos de atualização usados pelo cache
         * @param httpClient cliente HTTP utilizado nas requisições
         * @param maxJarBytes tamanho máximo permitido do JAR
         * @param requestTimeout tempo limite das requisições
         * @param allowLocalHttp indica se HTTP local é permitido
         * @param baseUrl URL base do servidor HTTP de teste
         */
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

        /**
         * Reescreve a URL de download do release para o servidor local antes de delegar
         * o download ao downloader base.
         *
         * @param release release cujo download será realizado
         * @param progress consumidor opcional de eventos de progresso
         * @return artefato baixado e validado
         */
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

    /**
     * Cliente de catálogo falso que retorna um catálogo fixo, registra a URL
     * consultada e a quantidade de invalidações e permite bloquear o fetch para
     * testes de concorrência e de troca de URL.
     */
    private static final class RecordingCatalogClient extends PluginCatalogClient {

        private final PluginUpdateSettings settings;
        private final PluginCatalog catalog;
        private final AtomicInteger invalidations = new AtomicInteger();
        private final AtomicReference<String> fetchedUrl = new AtomicReference<>();
        private final AtomicBoolean block = new AtomicBoolean();
        private volatile CountDownLatch fetchStarted;
        private volatile CountDownLatch allowFetch;

        /**
         * Cria o cliente falso com as configurações informadas e o catálogo a ser
         * retornado.
         *
         * @param settings configurações de atualização usadas pelo cliente base
         * @param catalog catálogo fixo retornado pelos fetches
         */
        private RecordingCatalogClient(PluginUpdateSettings settings, PluginCatalog catalog) {
            super(settings);
            this.settings = settings;
            this.catalog = catalog;
        }

        /**
         * Prepara os latchs e ativa o modo de bloqueio do próximo {@code fetch}.
         */
        private void beginBlocking() {
            fetchStarted = new CountDownLatch(1);
            allowFetch = new CountDownLatch(1);
            block.set(true);
        }

        /**
         * Retorna o catálogo fixo, registrando a URL configurada e respeitando o
         * bloqueio quando ativado.
         *
         * @return catálogo fixo configurado no cliente falso
         */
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

        /**
         * Incrementa o contador de invalidações e limpa o cache no cliente base.
         */
        @Override
        public synchronized void invalidateCache() {
            invalidations.incrementAndGet();
            super.invalidateCache();
        }
    }

    /**
     * Scheduler de teste que registra os argumentos do agendamento periódico para
     * permitir inspeção do atraso inicial, intervalo e unidade.
     */
    private static final class RecordingScheduler extends ScheduledThreadPoolExecutor {

        private final AtomicInteger scheduleCalls = new AtomicInteger();
        private volatile long initialDelay = -1;
        private volatile long delay = -1;
        private volatile TimeUnit unit;

        /**
         * Cria o scheduler com um único thread de execução.
         */
        private RecordingScheduler() {
            super(1);
        }

        /**
         * Registra os parâmetros do agendamento e delega ao scheduler base.
         *
         * @param command tarefa a ser executada periodicamente
         * @param initialDelay atraso inicial em unidades informadas
         * @param delay intervalo entre execuções em unidades informadas
         * @param unit unidade de tempo dos atrasos
         * @return {@link ScheduledFuture} que representa a tarefa agendada
         */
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

    /**
     * Hooks de UI de teste que registram em memória os eventos de pré e
     * pós-substituição de plugins.
     */
    private static final class RecordingHooks implements PluginUiHooks {
        private final List<String> events = new CopyOnWriteArrayList<>();

        /**
         * Registra o evento anterior à substituição do plugin.
         *
         * @param pluginId identificador do plugin
         */
        @Override
        public void beforeReplace(String pluginId) {
            events.add("before:" + pluginId);
        }

        /**
         * Registra o evento posterior à substituição do plugin.
         *
         * @param pluginId identificador do plugin
         */
        @Override
        public void afterReplace(String pluginId) {
            events.add("after:" + pluginId);
        }
    }

    /**
     * Sincronização de teste com o watcher que registra os plugins instalados
     * externamente em um mapa concorrente.
     */
    private static final class RecordingWatcherSync implements PluginWatcherSync {
        private final Map<String, Path> installed = new ConcurrentHashMap<>();

        /**
         * Registra uma instalação externa de plugin notificada ao watcher.
         *
         * @param pluginId identificador do plugin instalado
         * @param jar caminho do JAR instalado
         */
        @Override
        public void onExternalInstall(String pluginId, Path jar) {
            installed.put(pluginId, jar);
        }

        /**
         * Retorna a lista de identificadores de plugins com instalação registrada.
         *
         * @return nova lista com os identificadores registrados
         */
        private List<String> installedPlugins() {
            return new ArrayList<>(installed.keySet());
        }
    }
}
