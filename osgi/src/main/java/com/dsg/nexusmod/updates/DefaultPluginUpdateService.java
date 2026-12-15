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
import com.dsg.nexusmod.osgi.OSGiFramework;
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

    private final OSGiFramework osgiService;
    private final PluginUpdatePaths paths;
    private final PluginUpdateSettings settings;
    private final PluginCatalogClient catalogClient;
    private final PluginDownloader downloader;
    private final PluginArtifactValidator validator;
    private final PluginInstaller installer;
    private final PluginBackupStore backupStore;
    private final ExecutorService workExecutor;
    private final ScheduledExecutorService scheduler;

    private final ConcurrentHashMap<String, PluginUpdateStatus> statuses = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<Consumer<PluginUpdateStatus>> listeners = new CopyOnWriteArrayList<>();
    private final AtomicReference<CompletableFuture<Void>> inFlightCheck = new AtomicReference<>();
    private final Set<String> activeOperations = ConcurrentHashMap.newKeySet();
    private final Object statusLock = new Object();
    private final Object lifecycleLock = new Object();
    private final AtomicBoolean closed = new AtomicBoolean();
    private boolean started;
    private ScheduledFuture<?> scheduledCheck;

    public DefaultPluginUpdateService(
            OSGiFramework osgiService,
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
            OSGiFramework osgiService,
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
        synchronized (statusLock) {
            statuses.clear();
        }
        checkForUpdates(false);
    }

    @Override
    public void start() {
        synchronized (lifecycleLock) {
            if (closed.get() || started) {
                return;
            }
            if (!settings.autoCheck()) {
                log.info("Verificação automática de atualizações desativada nas configurações");
                return;
            }
            started = true;
            int hours = settings.intervalHours();
            try {
                scheduledCheck = scheduler.scheduleWithFixedDelay(
                        this::runScheduledCheck,
                        INITIAL_CHECK_DELAY_SECONDS,
                        TimeUnit.HOURS.toSeconds(hours),
                        TimeUnit.SECONDS);
            } catch (RuntimeException ex) {
                started = false;
                scheduledCheck = null;
                log.warn("Não foi possível agendar a verificação automática de atualizações", ex);
            }
        }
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
        if (pluginId == null) {
            return null;
        }
        return statuses.get(pluginId);
    }

    @Override
    public Map<String, PluginUpdateStatus> statuses() {
        return Map.copyOf(statuses);
    }

    @Override
    public void addListener(Consumer<PluginUpdateStatus> listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    @Override
    public void removeListener(Consumer<PluginUpdateStatus> listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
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
        PluginUpdateStatus current = statuses.get(safeId);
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
        PluginUpdateStatus current = statuses.get(safeId);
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
        if (!isAppCompatible(release)) {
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
        List<String> backups = safeRollbackVersions(safeId);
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
        ScheduledFuture<?> scheduled;
        synchronized (lifecycleLock) {
            started = false;
            scheduled = scheduledCheck;
            scheduledCheck = null;
        }
        if (scheduled != null) {
            scheduled.cancel(false);
        }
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
            performCheck(manual);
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

    private void performCheck(boolean manual) {
        PluginCatalog catalog;
        try {
            catalog = catalogClient.fetch();
        } catch (PluginUpdateException ex) {
            if (manual) {
                throw ex;
            }
            log.warn("Verificação automática do catálogo falhou: {}", ex.getMessage());
            return;
        } catch (RuntimeException ex) {
            PluginUpdateException wrapped = new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_UNAVAILABLE,
                    "Falha ao buscar o catálogo de plugins: " + describe(ex),
                    ex);
            if (manual) {
                throw wrapped;
            }
            log.warn("Verificação automática do catálogo falhou: {}", wrapped.getMessage());
            return;
        }
        Instant checkedAt = Instant.now();
        try {
            settings.saveLastCheckedAt(checkedAt);
        } catch (RuntimeException ex) {
            log.warn("Não foi possível persistir a última verificação do catálogo", ex);
        }
        publishCatalogStatuses(catalog, checkedAt);
    }

    private void publishCatalogStatuses(PluginCatalog catalog, Instant checkedAt) {
        Map<String, String> installedVersions = new LinkedHashMap<>();
        List<Plugin> available = osgiService.availablePlugins();
        if (available != null) {
            for (Plugin plugin : available) {
                String pluginId = plugin.getPluginId();
                if (pluginId != null) {
                    installedVersions.put(pluginId, plugin.getVersao());
                }
            }
        }
        Map<String, PluginUpdateStatus> computed = new LinkedHashMap<>();
        for (PluginRelease release : catalog.releases()) {
            String pluginId = release.pluginId();
            if (installedVersions.containsKey(pluginId)) {
                computed.put(pluginId,
                        buildStatus(pluginId, installedVersions.get(pluginId), release, checkedAt));
            } else {
                computed.put(pluginId, buildCatalogOnlyStatus(release, checkedAt));
            }
        }
        List<PluginUpdateStatus> changed = new ArrayList<>();
        synchronized (statusLock) {
            statuses.keySet().removeIf(pluginId -> !computed.containsKey(pluginId));
            for (Map.Entry<String, PluginUpdateStatus> entry : computed.entrySet()) {
                statuses.put(entry.getKey(), entry.getValue());
                changed.add(entry.getValue());
            }
        }
        changed.forEach(this::notifyListeners);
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
            PluginUpdateStatus updated = buildStatus(
                    pluginId, installedVersion, release, effectiveCheckedAt(lastCheckedAt));
            publishStatus(updated);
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
                if (!isAppCompatible(dependencyRelease)) {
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
            publishStatus(buildStatus(
                    pluginId, installedVersion, release, effectiveCheckedAt(lastCheckedAt)));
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
        PluginUpdateStatus status = statuses.get(pluginId);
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
            installer.rollback(pluginId, targetVersion);
            PluginUpdateStatus previous = statuses.get(pluginId);
            PluginRelease release = resolveRelease(pluginId, previous == null ? null : previous.release());
            Instant lastCheckedAt = previous == null
                    ? settings.lastCheckedAt().orElse(null)
                    : previous.lastCheckedAt();
            String installedVersion = currentInstalledVersion(pluginId);
            if (installedVersion == null) {
                installedVersion = targetVersion;
            }
            PluginUpdateStatus updated = buildStatus(
                    pluginId, installedVersion, release, effectiveCheckedAt(lastCheckedAt));
            publishStatus(updated);
            future.complete(null);
        } catch (RuntimeException ex) {
            log.warn("Falha ao aplicar rollback do plugin {} para {}: {}",
                    pluginId, targetVersion, ex.getMessage());
            future.completeExceptionally(asUpdateException(
                    ex,
                    PluginUpdateErrorCode.ROLLBACK_FAILED,
                    "Falha ao aplicar rollback do plugin '" + pluginId + "'"));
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

    private PluginUpdateStatus buildStatus(
            String pluginId,
            String installedVersion,
            PluginRelease release,
            Instant lastCheckedAt) {
        List<String> rollback = safeRollbackVersions(pluginId).stream()
                .filter(version -> !version.equals(installedVersion))
                .toList();
        boolean updateAvailable = isUpdateAvailable(release, installedVersion);
        return new PluginUpdateStatus(
                pluginId,
                installedVersion,
                release == null ? null : release.version(),
                updateAvailable,
                !rollback.isEmpty(),
                rollback,
                release,
                lastCheckedAt,
                null);
    }

    private static PluginUpdateStatus buildCatalogOnlyStatus(PluginRelease release, Instant lastCheckedAt) {
        return new PluginUpdateStatus(
                release.pluginId(),
                null,
                release.version(),
                false,
                false,
                List.of(),
                release,
                lastCheckedAt,
                null);
    }

    private static boolean isUpdateAvailable(PluginRelease release, String installedVersion) {
        if (release == null) {
            return false;
        }
        Optional<PluginVersion> installed = PluginVersion.tryParse(installedVersion);
        Optional<PluginVersion> latest = PluginVersion.tryParse(release.version());
        if (installed.isEmpty() || latest.isEmpty()) {
            return false;
        }
        if (latest.get().compareTo(installed.get()) <= 0) {
            return false;
        }
        return isAppCompatible(release);
    }

    private static boolean isAppCompatible(PluginRelease release) {
        if (release == null) {
            return false;
        }
        String minAppVersion = release.minAppVersion() == null || release.minAppVersion().isBlank()
                ? "0.0.0"
                : release.minAppVersion();
        Optional<PluginVersion> minApp = PluginVersion.tryParse(minAppVersion);
        Optional<PluginVersion> app = PluginVersion.tryParse(AppInfo.VERSION);
        if (minApp.isEmpty() || app.isEmpty()) {
            return false;
        }
        return minApp.get().compareTo(app.get()) <= 0;
    }

    private void publishStatus(PluginUpdateStatus status) {
        synchronized (statusLock) {
            statuses.put(status.pluginId(), status);
        }
        notifyListeners(status);
    }

    private void notifyListeners(PluginUpdateStatus status) {
        for (Consumer<PluginUpdateStatus> listener : listeners) {
            try {
                listener.accept(status);
            } catch (RuntimeException ex) {
                log.warn("Listener de atualização de plugins lançou exceção", ex);
            }
        }
    }

    private String currentInstalledVersion(String pluginId) {
        List<Plugin> available = osgiService.availablePlugins();
        if (available == null) {
            return null;
        }
        for (Plugin plugin : available) {
            if (pluginId.equals(plugin.getPluginId())) {
                return plugin.getVersao();
            }
        }
        return null;
    }

    private PluginRelease resolveRelease(String pluginId, PluginRelease current) {
        if (current != null) {
            return current;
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

    private List<String> safeRollbackVersions(String pluginId) {
        try {
            return backupStore.versions(pluginId);
        } catch (RuntimeException ex) {
            log.warn("Não foi possível listar backups do plugin {}: {}", pluginId, ex.getMessage());
            return List.of();
        }
    }

    private Instant effectiveCheckedAt(Instant lastCheckedAt) {
        if (lastCheckedAt != null) {
            return lastCheckedAt;
        }
        try {
            return settings.lastCheckedAt().orElse(null);
        } catch (RuntimeException ex) {
            return null;
        }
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
