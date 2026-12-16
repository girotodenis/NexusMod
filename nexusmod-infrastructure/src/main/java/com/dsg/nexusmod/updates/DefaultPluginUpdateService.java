package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.pf4j.DefaultVersionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.AppInfo;
import com.dsg.nexusmod.osgi.PluginRuntime;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Orquestra verificação do catálogo, atualização, instalação, rollback e
 * agendamento das verificações automáticas de plugins.
 *
 * <p>Implementação real de {@link PluginUpdateService}, normalmente envolvida
 * pelos decorators {@link LoggingPluginUpdateService} e
 * {@link RetryingPluginUpdateService}. Colabora com:
 * <ul>
 *   <li>{@link PluginCatalogClient} e {@link PluginCatalogChecker} para
 *       verificar o catálogo;</li>
 *   <li>{@link PluginDownloader}, {@link PluginArtifactValidator} e
 *       {@link PluginInstaller} para baixar, validar e trocar JARs de forma
 *       transacional;</li>
 *   <li>{@link PluginBackupStore} e {@link PluginRollbackCoordinator} para
 *       rollback e listagem de versões;</li>
 *   <li>{@link PluginUpdateSettings}, {@link PluginUpdateStatusFactory} e
 *       {@link PluginUpdateNotifier} para configuração, cálculo de status e
 *       notificação de ouvintes;</li>
 *   <li>{@link PluginUpdateScheduler} para a verificação inicial atrasada e as
 *       verificações periódicas.</li>
 * </ul>
 *
 * <p>Concorrência e execução: nenhuma chamada de rede acontece no construtor ou
 * no thread chamador. O trabalho roda em um {@link ExecutorService} de threads
 * virtuais (por padrão,
 * {@code Executors.newThreadPerTaskExecutor(Thread.ofVirtual()...)}) e o
 * agendamento usa um {@link ScheduledExecutorService} de thread virtual única.
 * Uma verificação em andamento é compartilhada via {@code inFlightCheck}
 * ({@link AtomicReference} + {@link CompletableFuture}), evitando duplicidade; e
 * operações por plugin são controladas pelo conjunto concorrente
 * {@code activeOperations}, que rejeita operações simultâneas no mesmo plugin
 * com {@link PluginUpdateErrorCode#OPERATION_IN_PROGRESS}.</p>
 *
 * <p>Instalações de plugins ausentes resolvem antes as dependências
 * obrigatórias declaradas em {@code plugin.dependencies}, recursivamente,
 * rejeitando ciclos; dependências opcionais são ignoradas. Atualizações e
 * instalações só ocorrem se o status corrente indicar release disponível e
 * compatibilidade de {@code minAppVersion} com {@link AppInfo#VERSION}.</p>
 *
 * <p>Efeitos colaterais: persistência de configurações (URL do catálogo, ETag,
 * data de verificação), download para cache, escrita em {@code plugins/} e
 * {@code plugin-backups/}, marcadores de recuperação, além de notificações
 * assíncronas de status. Falhas são reportadas como
 * {@link PluginUpdateException} dentro dos futures retornados.</p>
 */
public class DefaultPluginUpdateService implements PluginUpdateService {

    /** Atraso inicial, em segundos, da primeira verificação automática após {@link #start()}. */
    static final long INITIAL_CHECK_DELAY_SECONDS = 2L;

    private static final Logger log = LoggerFactory.getLogger(DefaultPluginUpdateService.class);
    private static final DefaultVersionManager VERSION_MANAGER = new DefaultVersionManager();

    /** Runtime de plugins consultado para versões instaladas e updates de estado. */
    private final PluginRuntime osgiService;
    /** Resolvedor dos diretórios de plugins, cache e backups. */
    private final PluginUpdatePaths paths;
    /** Configurações persistidas do serviço. */
    private final PluginUpdateSettings settings;
    /** Cliente HTTP do catálogo e metadados. */
    private final PluginCatalogClient catalogClient;
    /** Downloader streaming de JARs. */
    private final PluginDownloader downloader;
    /** Validador criptográfico/estrutural de JARs. */
    private final PluginArtifactValidator validator;
    /** Instalador transacional com backup/rollback. */
    private final PluginInstaller installer;
    /** Repositório de backups locais. */
    private final PluginBackupStore backupStore;
    /** Executor de tarefas de verificação, download e instalação. */
    private final ExecutorService workExecutor;
    /** Agendador da verificação inicial e periódica. */
    private final ScheduledExecutorService scheduler;

    /** Publicador de status e ouvintes registrados. */
    private final PluginUpdateNotifier notifier = new PluginUpdateNotifier();
    /** Future da verificação de catálogo em andamento, compartilhado entre chamadas. */
    private final AtomicReference<CompletableFuture<Void>> inFlightCheck = new AtomicReference<>();
    /** Conjunto de pluginIds com operação (update/install/rollback) em andamento. */
    private final Set<String> activeOperations = ConcurrentHashMap.newKeySet();
    /** Garante que {@link #close()} execute seus efeitos uma única vez. */
    private final AtomicBoolean closed = new AtomicBoolean();
    /** Fábrica de status de atualização. */
    private final PluginUpdateStatusFactory statusFactory;
    /** Controlador do agendamento automático. */
    private final PluginUpdateScheduler schedulerController;
    /** Executor da verificação do catálogo. */
    private final PluginCatalogChecker catalogChecker;
    /** Coordenador do fluxo de rollback. */
    private final PluginRollbackCoordinator rollbackCoordinator;

    /**
     * Cria o serviço com os executores padrão: um executor de threads virtuais
     * por tarefa para trabalho e um agendador de thread virtual única.
     *
     * @param osgiService runtime de plugins
     * @param settingsService serviço de configurações da aplicação (validado
     *        como não nulo, usado na inicialização dos colaboradores)
     * @param paths resolvedor de diretórios
     * @param settings configurações do serviço de atualização
     * @param catalogClient cliente do catálogo
     * @param downloader downloader de JARs
     * @param validator validador de artefatos
     * @param installer instalador transacional
     * @param backupStore repositório de backups
     * @throws NullPointerException se qualquer parâmetro obrigatório for nulo
     */
    public DefaultPluginUpdateService(
            PluginRuntime osgiService,
            SettingsService settingsService,
            PluginUpdatePaths paths,
            PluginUpdateSettings settings,
            PluginCatalogClient catalogClient,
            PluginDownloader downloader,
            PluginArtifactValidator validator,
            PluginInstaller installer,
            PluginBackupStore backupStore) {
        this(osgiService, settingsService, paths, settings, catalogClient, downloader, validator, installer,
                backupStore,
                Executors.newThreadPerTaskExecutor(
                        Thread.ofVirtual().name("plugin-update-worker-", 0).factory()),
                Executors.newSingleThreadScheduledExecutor(
                        Thread.ofVirtual().name("plugin-update-scheduler-", 0).factory()));
    }

    /**
     * Construtor completo que permite injetar os executores de trabalho e de
     * agendamento (útil em testes e no bootstrap).
     *
     * <p>Quando {@code workExecutor} ou {@code scheduler} são nulos, são
     * criados executores padrão com threads virtuais.</p>
     *
     * @param osgiService runtime de plugins
     * @param settingsService serviço de configurações da aplicação (validado
     *        como não nulo)
     * @param paths resolvedor de diretórios
     * @param settings configurações do serviço de atualização
     * @param catalogClient cliente do catálogo
     * @param downloader downloader de JARs
     * @param validator validador de artefatos
     * @param installer instalador transacional
     * @param backupStore repositório de backups
     * @param workExecutor executor de tarefas assíncronas, ou {@code null}
     * @param scheduler agendador de verificações, ou {@code null}
     * @throws NullPointerException se qualquer parâmetro obrigatório for nulo
     */
    public DefaultPluginUpdateService(
            PluginRuntime osgiService,
            SettingsService settingsService,
            PluginUpdatePaths paths,
            PluginUpdateSettings settings,
            PluginCatalogClient catalogClient,
            PluginDownloader downloader,
            PluginArtifactValidator validator,
            PluginInstaller installer,
            PluginBackupStore backupStore,
            ExecutorService workExecutor,
            ScheduledExecutorService scheduler) {
        this.osgiService = Objects.requireNonNull(osgiService, "osgiService");
        Objects.requireNonNull(settingsService, "settingsService");
        this.paths = Objects.requireNonNull(paths, "paths");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.catalogClient = Objects.requireNonNull(catalogClient, "catalogClient");
        this.downloader = Objects.requireNonNull(downloader, "downloader");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.installer = Objects.requireNonNull(installer, "installer");
        this.backupStore = Objects.requireNonNull(backupStore, "backupStore");
        this.workExecutor = workExecutor != null
                ? workExecutor
                : Executors.newThreadPerTaskExecutor(
                        Thread.ofVirtual().name("plugin-update-worker-", 0).factory());
        this.scheduler = scheduler != null
                ? scheduler
                : Executors.newSingleThreadScheduledExecutor(
                        Thread.ofVirtual().name("plugin-update-scheduler-", 0).factory());
        this.statusFactory = new PluginUpdateStatusFactory(backupStore, settings);
        this.schedulerController = new PluginUpdateScheduler(settings, this.scheduler, this::runScheduledCheck,
                INITIAL_CHECK_DELAY_SECONDS);
        this.catalogChecker = new PluginCatalogChecker(osgiService, settings, catalogClient, notifier, statusFactory);
        this.rollbackCoordinator = new PluginRollbackCoordinator(osgiService, installer, settings, catalogClient,
                notifier, statusFactory);
    }

    /**
     * Retorna a URL padrão do catálogo definida nas configurações.
     *
     * @return URL padrão do catálogo
     */
    @Override
    public String defaultCatalogUrl() {
        return settings.defaultCatalogUrl();
    }

    /**
     * Retorna a URL do catálogo efetivamente em uso.
     *
     * @return URL ativa do catálogo
     */
    @Override
    public String getCatalogUrl() {
        return settings.catalogUrl();
    }

    /**
     * Valida, persiste e aplica uma nova URL de catálogo, limpa caches e dispara
     * uma verificação automática.
     *
     * <p>Efeitos colaterais: grava a URL em {@link PluginUpdateSettings},
     * invalida o cache do cliente, limpa o cache HTTP persistido, limpa os
     * status publicados no notificador e chama
     * {@link #checkForUpdates(boolean)} com {@code manual = false}.</p>
     *
     * @param url nova URL do catálogo
     * @throws IllegalArgumentException se a URL for inválida ou não puder ser
     *         persistida, envolvendo o {@link PluginUpdateException} original
     */
    @Override
    public void setCatalogUrl(String url) {
        String normalized;
        try {
            normalized = PluginUpdateUrls.validateCatalogUrl(url);
        } catch (PluginUpdateException ex) {
            throw new IllegalArgumentException(ex.getMessage(), ex);
        }
        try {
            settings.saveCatalogUrl(normalized);
        } catch (PluginUpdateException ex) {
            throw new IllegalArgumentException(ex.getMessage(), ex);
        }
        catalogClient.invalidateCache();
        settings.clearHttpCache();
        notifier.clear();
        checkForUpdates(false);
    }

    /**
     * Inicia o agendamento das verificações automáticas (primeira verificação
     * após {@link #INITIAL_CHECK_DELAY_SECONDS} segundos e depois periodicamente
     * conforme {@link PluginUpdateSettings}).
     */
    @Override
    public void start() {
        schedulerController.start();
    }

    /**
     * Solicita uma verificação do catálogo de forma assíncrona, compartilhando
     * o future se já houver uma verificação em andamento.
     *
     * <p>O trabalho é delegado ao executor de threads virtuais, que chama
     * {@link PluginCatalogChecker#performCheck(boolean)}. No modo manual, uma
     * falha completa o future excepcionalmente com
     * {@link PluginUpdateException}; no modo automático, a falha é registrada em
     * log e o future completa normalmente para não incomodar o usuário.</p>
     *
     * @param manual {@code true} quando disparada pelo usuário
     * @return future concluído quando a verificação termina; compartilhado
     *         entre chamadas concorrentes
     */
    @Override
    public CompletableFuture<Void> checkForUpdates(boolean manual) {
        while (true) {
            CompletableFuture<Void> existing = inFlightCheck.get();
            if (existing != null && !existing.isDone()) {
                return existing;
            }
            CompletableFuture<Void> created = new CompletableFuture<>();
            if (inFlightCheck.compareAndSet(existing, created)) {
                try {
                    workExecutor.execute(() -> executeCheck(manual, created));
                } catch (RuntimeException ex) {
                    inFlightCheck.compareAndSet(created, null);
                    created.completeExceptionally(new PluginUpdateException(
                            PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                            "Não foi possível agendar a verificação do catálogo",
                            ex));
                }
                return created;
            }
        }
    }

    /**
     * Consulta o último status conhecido de um plugin publicado pelo
     * notificador.
     *
     * @param pluginId identificador do plugin
     * @return status atual ou {@code null} se desconhecido
     */
    @Override
    public PluginUpdateStatus statusOf(String pluginId) {
        return notifier.statusOf(pluginId);
    }

    /**
     * Retorna uma cópia dos status conhecidos indexados por id de plugin.
     *
     * @return mapa de status
     */
    @Override
    public Map<String, PluginUpdateStatus> statuses() {
        return notifier.statuses();
    }

    /**
     * Registra um ouvinte de mudanças de status; as notificações devem ser
     * despachadas pelo notificador com {@code SwingUtilities.invokeLater}.
     *
     * @param listener consumidor de status
     */
    @Override
    public void addListener(Consumer<PluginUpdateStatus> listener) {
        notifier.addListener(listener);
    }

    /**
     * Remove um ouvinte previamente registrado.
     *
     * @param listener consumidor a remover
     */
    @Override
    public void removeListener(Consumer<PluginUpdateStatus> listener) {
        notifier.removeListener(listener);
    }

    /**
     * Agenda a atualização assíncrona de um plugin para a versão indicada no
     * status corrente.
     *
     * <p>Valida o id, recusa operação concorrente no mesmo plugin
     * ({@link PluginUpdateErrorCode#OPERATION_IN_PROGRESS}), exige status com
     * {@code updateAvailable} e release presente, e então executa
     * download &#x2192; validação &#x2192; {@link PluginInstaller#installUpdate}
     * em thread virtual. Em falha, limpa arquivos de cache do plugin.</p>
     *
     * @param pluginId identificador do plugin
     * @param progress consumidor opcional de progresso de download
     * @return future concluído ao término; falha com
     *         {@link PluginUpdateException} se indisponível ou em erro
     */
    @Override
    public CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress) {
        String safeId;
        try {
            safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        } catch (PluginUpdateException ex) {
            return CompletableFuture.failedFuture(ex);
        }
        if (activeOperations.contains(safeId)) {
            return operationInProgress(safeId);
        }
        PluginUpdateStatus current = notifier.statusOf(safeId);
        if (current == null || !current.updateAvailable() || current.release() == null) {
            return CompletableFuture.failedFuture(new PluginUpdateException(
                    PluginUpdateErrorCode.UPDATE_NOT_AVAILABLE,
                    "Não há atualização disponível para o plugin '" + safeId + "'"));
        }
        if (!activeOperations.add(safeId)) {
            return operationInProgress(safeId);
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            workExecutor.execute(() -> runUpdate(
                    safeId, current.release(), current.lastCheckedAt(), progress, future));
        } catch (RuntimeException ex) {
            activeOperations.remove(safeId);
            future.completeExceptionally(new PluginUpdateException(
                    PluginUpdateErrorCode.INSTALL_FAILED,
                    "Não foi possível agendar a atualização do plugin '" + safeId + "'",
                    ex));
        }
        return future;
    }

    /**
     * Agenda a instalação assíncrona de um plugin ainda não instalado,
     * incluindo dependências obrigatórias ausentes.
     *
     * <p>Recusa se o plugin já estiver instalado
     * ({@link PluginUpdateErrorCode#INSTALL_NOT_AVAILABLE}), se não houver
     * release no catálogo, se a versão mínima do app não for atendida ou se
     * houver operação em andamento. A execução ocorre em thread virtual por
     * {@link #installWithDependencies}.</p>
     *
     * @param pluginId identificador do plugin
     * @param progress consumidor opcional de progresso de download
     * @return future concluído ao término; falha com
     *         {@link PluginUpdateException} em caso de indisponibilidade ou erro
     */
    @Override
    public CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress) {
        String safeId;
        try {
            safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        } catch (PluginUpdateException ex) {
            return CompletableFuture.failedFuture(ex);
        }
        if (activeOperations.contains(safeId)) {
            return operationInProgress(safeId);
        }
        PluginUpdateStatus current = notifier.statusOf(safeId);
        if (current == null || current.release() == null) {
            return CompletableFuture.failedFuture(new PluginUpdateException(
                    PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE,
                    "Plugin '" + safeId + "' não está disponível no catálogo"));
        }
        if (currentInstalledVersion(safeId) != null) {
            return CompletableFuture.failedFuture(new PluginUpdateException(
                    PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE,
                    "Plugin '" + safeId + "' já está instalado"));
        }
        PluginRelease release = current.release();
        if (!PluginUpdateStatusFactory.isAppCompatible(release)) {
            return CompletableFuture.failedFuture(new PluginUpdateException(
                    PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE,
                    "Plugin '" + safeId + "' requer a versão mínima " + release.minAppVersion()
                            + " do aplicativo"));
        }
        if (!activeOperations.add(safeId)) {
            return operationInProgress(safeId);
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            workExecutor.execute(() -> runInstall(
                    safeId, release, current.lastCheckedAt(), progress, future));
        } catch (RuntimeException ex) {
            activeOperations.remove(safeId);
            future.completeExceptionally(new PluginUpdateException(
                    PluginUpdateErrorCode.INSTALL_FAILED,
                    "Não foi possível agendar a instalação do plugin '" + safeId + "'",
                    ex));
        }
        return future;
    }

    /**
     * Agenda o rollback assíncrono de um plugin para uma versão presente em
     * backup local.
     *
     * <p>Valida id e versão, recusa operação concorrente, exige que a versão
     * alvo conste entre os backups íntegros e difira da instalada, e então
     * delega ao {@link PluginRollbackCoordinator} em thread virtual.</p>
     *
     * @param pluginId identificador do plugin
     * @param targetVersion versão de backup a restaurar
     * @return future concluído ao término; falha com
     *         {@link PluginUpdateException} em caso de indisponibilidade ou erro
     */
    @Override
    public CompletableFuture<Void> rollback(String pluginId, String targetVersion) {
        String safeId;
        try {
            safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        } catch (PluginUpdateException ex) {
            return CompletableFuture.failedFuture(ex);
        }
        String safeTarget;
        try {
            safeTarget = PluginUpdatePaths.sanitizeVersion(targetVersion);
        } catch (PluginUpdateException ex) {
            return CompletableFuture.failedFuture(new PluginUpdateException(
                    PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE,
                    "Versão de rollback inválida: " + targetVersion,
                    ex));
        }
        if (activeOperations.contains(safeId)) {
            return operationInProgress(safeId);
        }
        String installedVersion = currentInstalledVersion(safeId);
        List<String> backups = statusFactory.safeRollbackVersions(safeId);
        if (!backups.contains(safeTarget) || safeTarget.equals(installedVersion)) {
            return CompletableFuture.failedFuture(new PluginUpdateException(
                    PluginUpdateErrorCode.ROLLBACK_UNAVAILABLE,
                    "Versão " + safeTarget + " não disponível para rollback do plugin '" + safeId + "'"));
        }
        if (!activeOperations.add(safeId)) {
            return operationInProgress(safeId);
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            workExecutor.execute(() -> runRollback(safeId, safeTarget, future));
        } catch (RuntimeException ex) {
            activeOperations.remove(safeId);
            future.completeExceptionally(new PluginUpdateException(
                    PluginUpdateErrorCode.ROLLBACK_FAILED,
                    "Não foi possível agendar o rollback do plugin '" + safeId + "'",
                    ex));
        }
        return future;
    }

    /**
     * Lista as versões de backup disponíveis para rollback.
     *
     * @param pluginId identificador do plugin
     * @return versões válidas em ordem decrescente de SemVer
     */
    @Override
    public List<String> rollbackVersions(String pluginId) {
        return backupStore.versions(pluginId);
    }

    /**
     * Encerra o serviço de forma idempotente: fecha o agendador, interrompe o
     * executor de trabalho e o agendador de verificações.
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        schedulerController.close();
        workExecutor.shutdownNow();
        scheduler.shutdownNow();
    }

    /**
     * Dispara uma verificação automática a partir do agendador, engolindo
     * exceções.
     */
    private void runScheduledCheck() {
        try {
            checkForUpdates(false);
        } catch (RuntimeException ex) {
            log.warn("Falha ao iniciar a verificação automática de atualizações", ex);
        }
    }

    /**
     * Executa a verificação do catálogo no executor de trabalho e completa o
     * future associado, limpando {@code inFlightCheck} no {@code finally}.
     *
     * <p>Em falha manual o future é completado excepcionalmente; em falha
     * automática o erro é logado e o future completa normalmente.</p>
     *
     * @param manual {@code true} para verificação manual
     * @param future future compartilhado a completar
     */
    private void executeCheck(boolean manual, CompletableFuture<Void> future) {
        try {
            catalogChecker.performCheck(manual);
            future.complete(null);
        } catch (RuntimeException ex) {
            PluginUpdateException error = asUpdateException(
                    ex,
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Falha ao verificar o catálogo de plugins");
            if (manual) {
                log.warn("Verificação manual do catálogo de plugins falhou: {}", error.getMessage());
                future.completeExceptionally(error);
            } else {
                log.warn("Verificação automática do catálogo de plugins falhou: {}", error.getMessage());
                future.complete(null);
            }
        } finally {
            inFlightCheck.compareAndSet(future, null);
        }
    }

    /**
     * Fluxo de trabalho da atualização: baixa o JAR, valida, instala a troca
     * transacional, remove o arquivo de cache e publica o novo status.
     *
     * <p>Em qualquer falha, registra aviso, limpa os artefatos de cache do
     * plugin e completa o future excepcionalmente. Sempre libera o id em
     * {@code activeOperations} no {@code finally}.</p>
     *
     * @param pluginId identificador sanitizado do plugin
     * @param release release alvo
     * @param lastCheckedAt instante da última verificação para compor o status
     * @param progress consumidor opcional de progresso
     * @param future future a completar
     */
    private void runUpdate(
            String pluginId,
            PluginRelease release,
            Instant lastCheckedAt,
            Consumer<DownloadProgress> progress,
            CompletableFuture<Void> future) {
        Path downloaded = null;
        try {
            PluginDownloader.DownloadedArtifact artifact = downloader.download(release, progress);
            downloaded = artifact.path();
            validator.validateDownloadedJar(artifact.path(), release);
            installer.installUpdate(pluginId, release.version(), artifact.path());
            deleteQuietly(downloaded);
            downloaded = null;

            String installedVersion = currentInstalledVersion(pluginId);
            if (installedVersion == null) {
                installedVersion = release.version();
            }
            PluginUpdateStatus updated = statusFactory.buildStatus(
                    pluginId, installedVersion, release, statusFactory.effectiveCheckedAt(lastCheckedAt));
            notifier.publishStatus(updated);
            future.complete(null);
        } catch (RuntimeException ex) {
            log.warn("Falha ao atualizar o plugin {} para {}: {}",
                    pluginId, release.version(), ex.getMessage());
            cleanupAfterUpdateFailure(pluginId, release, downloaded);
            future.completeExceptionally(asUpdateException(
                    ex,
                    PluginUpdateErrorCode.INSTALL_FAILED,
                    "Falha ao atualizar o plugin '" + pluginId + "'"));
        } finally {
            activeOperations.remove(pluginId);
        }
    }

    /**
     * Fluxo de trabalho da instalação: executa
     * {@link #installWithDependencies} e completa o future, garantindo a
     * liberação de todas as operações reivindicadas no {@code finally}.
     *
     * @param pluginId identificador sanitizado do plugin
     * @param release release a instalar
     * @param lastCheckedAt instante da última verificação para compor o status
     * @param progress consumidor opcional de progresso
     * @param future future a completar
     */
    private void runInstall(
            String pluginId,
            PluginRelease release,
            Instant lastCheckedAt,
            Consumer<DownloadProgress> progress,
            CompletableFuture<Void> future) {
        Set<String> claimedOperations = new LinkedHashSet<>();
        try {
            installWithDependencies(pluginId, release, lastCheckedAt, progress,
                    new ArrayDeque<>(), claimedOperations);
            future.complete(null);
        } catch (RuntimeException ex) {
            future.completeExceptionally(asUpdateException(
                    ex,
                    PluginUpdateErrorCode.INSTALL_FAILED,
                    "Falha ao instalar o plugin '" + pluginId + "'"));
        } finally {
            activeOperations.removeAll(claimedOperations);
            activeOperations.remove(pluginId);
        }
    }

    /**
     * Instala um plugin após baixar e validar seu JAR e instalar
     * recursivamente as dependências obrigatórias ausentes.
     *
     * <p>Detecta ciclos usando {@code chain}; para cada dependência
     * obrigatória: se já instalada, confere a restrição de versão; se ausente,
     * exige release no catálogo, confere restrição de versão e compatibilidade
     * de {@code minAppVersion}, reivindica o id em {@code activeOperations} e
     * recursa. Só então chama {@link PluginInstaller#installNew(String, String, Path)}
     * e publica o status. Falhas limpam o cache e são relançadas.</p>
     *
     * @param pluginId identificador sanitizado do plugin
     * @param release release do plugin no catálogo
     * @param lastCheckedAt instante da última verificação
     * @param progress consumidor opcional de progresso
     * @param chain pilha de ids em instalação para detecção de ciclo
     * @param claimedOperations ids de dependência reivindicados para liberar
     *        ao final
     * @throws PluginUpdateException se uma dependência faltar, for
     *         incompatível, houver ciclo ou a instalação falhar
     */
    private void installWithDependencies(
            String pluginId,
            PluginRelease release,
            Instant lastCheckedAt,
            Consumer<DownloadProgress> progress,
            Deque<String> chain,
            Set<String> claimedOperations) {
        if (chain.contains(pluginId)) {
            throw circularDependency(chain, pluginId);
        }
        chain.addLast(pluginId);
        Path downloaded = null;
        try {
            PluginDownloader.DownloadedArtifact artifact = downloader.download(release, progress);
            downloaded = artifact.path();
            PluginArtifactMetadata metadata = validator.validateDownloadedJar(artifact.path(), release);
            for (PluginArtifactMetadata.Dependency dependency : metadata.dependencies()) {
                if (dependency.optional()) {
                    continue;
                }
                String dependencyId = PluginUpdatePaths.sanitizePluginId(dependency.pluginId());
                if (chain.contains(dependencyId)) {
                    throw circularDependency(chain, dependencyId);
                }
                String installedDependencyVersion = currentInstalledVersion(dependencyId);
                if (installedDependencyVersion != null) {
                    checkDependencyVersion(pluginId, dependency, installedDependencyVersion);
                    continue;
                }
                PluginRelease dependencyRelease = findCatalogRelease(dependencyId);
                if (dependencyRelease == null) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE,
                            "Dependência obrigatória '" + dependencyId + "' do plugin '" + pluginId
                                    + "' não está disponível no catálogo");
                }
                checkDependencyVersion(pluginId, dependency, dependencyRelease.version());
                if (!PluginUpdateStatusFactory.isAppCompatible(dependencyRelease)) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE,
                            "Dependência '" + dependencyId + "' do plugin '" + pluginId
                                    + "' requer a versão mínima " + dependencyRelease.minAppVersion()
                                    + " do aplicativo");
                }
                if (!activeOperations.add(dependencyId)) {
                    throw new PluginUpdateException(
                            PluginUpdateErrorCode.OPERATION_IN_PROGRESS,
                            "Já existe uma operação em andamento para o plugin '" + dependencyId + "'");
                }
                claimedOperations.add(dependencyId);
                installWithDependencies(dependencyId, dependencyRelease, lastCheckedAt, progress,
                        chain, claimedOperations);
            }
            installer.installNew(pluginId, release.version(), artifact.path());
            deleteQuietly(downloaded);
            downloaded = null;

            String installedVersion = currentInstalledVersion(pluginId);
            if (installedVersion == null) {
                installedVersion = release.version();
            }
            notifier.publishStatus(statusFactory.buildStatus(
                    pluginId, installedVersion, release, statusFactory.effectiveCheckedAt(lastCheckedAt)));
        } catch (RuntimeException ex) {
            log.warn("Falha ao instalar o plugin {} na versão {}: {}",
                    pluginId, release.version(), ex.getMessage());
            cleanupAfterUpdateFailure(pluginId, release, downloaded);
            throw ex;
        } finally {
            chain.removeLast();
        }
    }

    /**
     * Valida que a versão disponível de uma dependência atende à restrição
     * PF4J declarada em {@code plugin.dependencies}.
     *
     * <p>Restrições vazias ou {@code *} aceitam qualquer versão. Usa o
     * {@code DefaultVersionManager} do PF4J para avaliar a restrição.</p>
     *
     * @param ownerPluginId plugin que declarou a dependência, para mensagens
     * @param dependency dependência declarada
     * @param availableVersion versão instalada ou candidata
     * @throws PluginUpdateException com
     *         {@link PluginUpdateErrorCode#INSTALL_NOT_AVAILABLE} se a versão
     *         não atender à restrição ou a restrição for inválida
     */
    private static void checkDependencyVersion(
            String ownerPluginId,
            PluginArtifactMetadata.Dependency dependency,
            String availableVersion) {
        String support = dependency.versionSupport();
        if (support == null || support.isBlank() || "*".equals(support.trim())) {
            return;
        }
        try {
            if (!VERSION_MANAGER.checkVersionConstraint(availableVersion, support.trim())) {
                throw new PluginUpdateException(
                        PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE,
                        "Dependência '" + dependency.pluginId() + "' do plugin '" + ownerPluginId
                                + "' exige a versão " + support.trim() + ", mas a versão disponível é "
                                + availableVersion);
            }
        } catch (PluginUpdateException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.INSTALL_NOT_AVAILABLE,
                    "Não foi possível validar a versão da dependência '" + dependency.pluginId()
                            + "' do plugin '" + ownerPluginId + "': " + describe(ex),
                    ex);
        }
    }

    /**
     * Localiza o release de um plugin no notificador ou, na falta dele, no
     * catálogo em cache do cliente.
     *
     * @param pluginId identificador do plugin
     * @return release encontrado, ou {@code null} se indisponível
     */
    private PluginRelease findCatalogRelease(String pluginId) {
        PluginUpdateStatus status = notifier.statusOf(pluginId);
        if (status != null && status.release() != null) {
            return status.release();
        }
        try {
            return catalogClient.cachedCatalog()
                    .flatMap(catalog -> catalog.releases().stream()
                            .filter(release -> pluginId.equals(release.pluginId()))
                            .findFirst())
                    .orElse(null);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * Monta uma exceção de dependência circular mostrando o caminho do ciclo.
     *
     * @param chain cadeia atual de ids em instalação
     * @param repeatedId id que seria inserido novamente
     * @return exceção com {@link PluginUpdateErrorCode#INSTALL_FAILED}
     */
    private static PluginUpdateException circularDependency(Deque<String> chain, String repeatedId) {
        List<String> cycle = new ArrayList<>(chain);
        cycle.add(repeatedId);
        return new PluginUpdateException(
                PluginUpdateErrorCode.INSTALL_FAILED,
                "Dependência circular detectada: " + String.join(" -> ", cycle));
    }

    /**
     * Executa o rollback delegando ao {@link PluginRollbackCoordinator} e
     * liberando o id do plugin no conjunto de operações ativas.
     *
     * @param pluginId identificador sanitizado do plugin
     * @param targetVersion versão de destino sanitizada
     * @param future future a ser completado pelo coordenador
     */
    private void runRollback(String pluginId, String targetVersion, CompletableFuture<Void> future) {
        try {
            rollbackCoordinator.runRollback(pluginId, targetVersion, future);
        } finally {
            activeOperations.remove(pluginId);
        }
    }

    /**
     * Remove o JAR baixado, temporários do cache e o arquivo final em cache do
     * plugin após uma falha de atualização/instalação, ignorando erros.
     *
     * @param pluginId identificador do plugin
     * @param release release envolvido na falha
     * @param downloaded caminho do artefato baixado, ou {@code null}
     */
    private void cleanupAfterUpdateFailure(String pluginId, PluginRelease release, Path downloaded) {
        if (downloaded != null) {
            deleteQuietly(downloaded);
        }
        try {
            downloader.cleanupCache();
        } catch (RuntimeException ex) {
            log.debug("Falha ao limpar temporários de download do plugin {}", pluginId, ex);
        }
        try {
            Path cached = paths.cacheDir().resolve(
                    PluginUpdatePaths.sanitizePluginId(pluginId) + "-"
                            + PluginUpdatePaths.sanitizeVersion(release.version()) + ".jar");
            deleteQuietly(cached);
        } catch (RuntimeException ex) {
            log.debug("Falha ao remover cache do plugin {}", pluginId, ex);
        }
    }

    /**
     * Consulta a versão instalada do plugin no runtime.
     *
     * @param pluginId identificador do plugin
     * @return versão instalada, ou {@code null} se não instalado
     */
    private String currentInstalledVersion(String pluginId) {
        return PluginUpdateStatusFactory.currentInstalledVersion(osgiService, pluginId);
    }

    /**
     * Cria um future já falho indicando que já existe operação em andamento
     * para o plugin.
     *
     * @param pluginId identificador do plugin
     * @return future falho com
     *         {@link PluginUpdateErrorCode#OPERATION_IN_PROGRESS}
     */
    private CompletableFuture<Void> operationInProgress(String pluginId) {
        return CompletableFuture.failedFuture(new PluginUpdateException(
                PluginUpdateErrorCode.OPERATION_IN_PROGRESS,
                "Já existe uma operação em andamento para o plugin '" + pluginId + "'"));
    }

    /**
     * Normaliza uma exceção em {@link PluginUpdateException}, preservando a
     * instância quando já for do tipo esperado.
     *
     * @param ex exceção original
     * @param fallbackCode código usado quando a exceção não é tipada
     * @param context prefixo de contexto para a mensagem
     * @return exceção tipada pronta para completar o future
     */
    private static PluginUpdateException asUpdateException(
            RuntimeException ex,
            PluginUpdateErrorCode fallbackCode,
            String context) {
        if (ex instanceof PluginUpdateException updateException) {
            return updateException;
        }
        return new PluginUpdateException(fallbackCode, context + ": " + describe(ex), ex);
    }

    /**
     * Extrai uma mensagem legível de uma exceção, usando o nome da classe se
     * não houver mensagem.
     *
     * @param throwable exceção, possivelmente {@code null}
     * @return descrição do erro
     */
    private static String describe(Throwable throwable) {
        if (throwable == null) {
            return "erro desconhecido";
        }
        String message = throwable.getMessage();
        if (message == null || message.isBlank()) {
            message = throwable.getClass().getSimpleName();
        }
        return message;
    }

    /**
     * Remove um arquivo ignorando falhas de I/O.
     *
     * @param path arquivo a remover, possivelmente {@code null}
     */
    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.debug("Falha ao remover arquivo de cache do plugin: {}", path.getFileName());
        }
    }
}
