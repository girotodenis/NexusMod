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
 * Orquestra verificação do catálogo, atualização, rollback e agendamento.
 * Nenhuma chamada de rede acontece no construtor ou no thread chamador.
 */
public class DefaultPluginUpdateService implements PluginUpdateService {

    static final long INITIAL_CHECK_DELAY_SECONDS = 2L;

    private static final Logger log = LoggerFactory.getLogger(DefaultPluginUpdateService.class);
    private static final DefaultVersionManager VERSION_MANAGER = new DefaultVersionManager();

    private final PluginRuntime osgiService;
    private final PluginUpdatePaths paths;
    private final PluginUpdateSettings settings;
    private final PluginCatalogClient catalogClient;
    private final PluginDownloader downloader;
    private final PluginArtifactValidator validator;
    private final PluginInstaller installer;
    private final PluginBackupStore backupStore;
    private final ExecutorService workExecutor;
    private final ScheduledExecutorService scheduler;

    private final PluginUpdateNotifier notifier = new PluginUpdateNotifier();
    private final AtomicReference<CompletableFuture<Void>> inFlightCheck = new AtomicReference<>();
    private final Set<String> activeOperations = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final PluginUpdateStatusFactory statusFactory;
    private final PluginUpdateScheduler schedulerController;
    private final PluginCatalogChecker catalogChecker;
    private final PluginRollbackCoordinator rollbackCoordinator;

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

    @Override
    public String defaultCatalogUrl() {
        return settings.defaultCatalogUrl();
    }

    @Override
    public String getCatalogUrl() {
        return settings.catalogUrl();
    }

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

    @Override
    public void start() {
        schedulerController.start();
    }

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

    @Override
    public PluginUpdateStatus statusOf(String pluginId) {
        return notifier.statusOf(pluginId);
    }

    @Override
    public Map<String, PluginUpdateStatus> statuses() {
        return notifier.statuses();
    }

    @Override
    public void addListener(Consumer<PluginUpdateStatus> listener) {
        notifier.addListener(listener);
    }

    @Override
    public void removeListener(Consumer<PluginUpdateStatus> listener) {
        notifier.removeListener(listener);
    }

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

    @Override
    public List<String> rollbackVersions(String pluginId) {
        return backupStore.versions(pluginId);
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        schedulerController.close();
        workExecutor.shutdownNow();
        scheduler.shutdownNow();
    }

    private void runScheduledCheck() {
        try {
            checkForUpdates(false);
        } catch (RuntimeException ex) {
            log.warn("Falha ao iniciar a verificação automática de atualizações", ex);
        }
    }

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

    private static PluginUpdateException circularDependency(Deque<String> chain, String repeatedId) {
        List<String> cycle = new ArrayList<>(chain);
        cycle.add(repeatedId);
        return new PluginUpdateException(
                PluginUpdateErrorCode.INSTALL_FAILED,
                "Dependência circular detectada: " + String.join(" -> ", cycle));
    }

    private void runRollback(String pluginId, String targetVersion, CompletableFuture<Void> future) {
        try {
            rollbackCoordinator.runRollback(pluginId, targetVersion, future);
        } finally {
            activeOperations.remove(pluginId);
        }
    }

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

    private String currentInstalledVersion(String pluginId) {
        return PluginUpdateStatusFactory.currentInstalledVersion(osgiService, pluginId);
    }

    private CompletableFuture<Void> operationInProgress(String pluginId) {
        return CompletableFuture.failedFuture(new PluginUpdateException(
                PluginUpdateErrorCode.OPERATION_IN_PROGRESS,
                "Já existe uma operação em andamento para o plugin '" + pluginId + "'"));
    }

    private static PluginUpdateException asUpdateException(
            RuntimeException ex,
            PluginUpdateErrorCode fallbackCode,
            String context) {
        if (ex instanceof PluginUpdateException updateException) {
            return updateException;
        }
        return new PluginUpdateException(fallbackCode, context + ": " + describe(ex), ex);
    }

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
