package com.dsg.nexusmod.updates;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginManagementService;
import com.dsg.nexusmod.osgi.PluginUninstallResult;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.ThemeContributor;
import com.dsg.nexusmod.ui.ThemeRegistry;

/**
 * Implementação base do gerenciamento coordenado de plugins: publica/remove
 * JARs em {@code pluginsDir} sob o mesmo {@link PluginOperationLock} do
 * subsistema de atualização, sincroniza watcher/UI e limpa contribuições
 * registradas pelo plugin.
 */
public class DefaultPluginManagementService implements PluginManagementService {

    private static final Logger log = LoggerFactory.getLogger(DefaultPluginManagementService.class);

    private final OSGiFramework osgi;
    private final PluginInstallService installService;
    private final PluginOperationLock operationLock;
    private final PluginUpdatePaths paths;
    private final PluginArtifactValidator validator;
    private final PluginUiHooks uiHooks;
    private final PluginWatcherSync watcherSync;
    private final SettingsService settingsService;
    private final ThemeRegistry themeRegistry;

    public DefaultPluginManagementService(
            OSGiFramework osgi,
            PluginInstallService installService,
            PluginOperationLock operationLock,
            PluginUpdatePaths paths,
            PluginArtifactValidator validator,
            PluginUiHooks uiHooks,
            PluginWatcherSync watcherSync) {
        this(osgi, installService, operationLock, paths, validator, uiHooks, watcherSync, null, null);
    }

    public DefaultPluginManagementService(
            OSGiFramework osgi,
            PluginInstallService installService,
            PluginOperationLock operationLock,
            PluginUpdatePaths paths,
            PluginArtifactValidator validator,
            PluginUiHooks uiHooks,
            PluginWatcherSync watcherSync,
            SettingsService settingsService,
            ThemeRegistry themeRegistry) {
        if (osgi == null) {
            throw new IllegalArgumentException("osgi não pode ser nulo");
        }
        if (installService == null) {
            throw new IllegalArgumentException("installService não pode ser nulo");
        }
        if (paths == null) {
            throw new IllegalArgumentException("paths não pode ser nulo");
        }
        if (validator == null) {
            throw new IllegalArgumentException("validator não pode ser nulo");
        }
        this.osgi = osgi;
        this.installService = installService;
        this.operationLock = operationLock != null ? operationLock : new PluginOperationLock();
        this.paths = paths;
        this.validator = validator;
        this.uiHooks = uiHooks != null ? uiHooks : PluginUiHooks.NOOP;
        this.watcherSync = watcherSync != null ? watcherSync : PluginWatcherSync.NOOP;
        this.settingsService = settingsService;
        this.themeRegistry = themeRegistry;
    }

    @Override
    public PluginInspection inspect(Path jarPath) {
        Path normalized = jarPath == null ? null : jarPath.toAbsolutePath().normalize();
        try {
            validator.validatePluginJar(jarPath);
        } catch (PluginUpdateException ex) {
            PluginInstallErrorCode code = ex.getErrorCode() == PluginUpdateErrorCode.IO_ERROR
                    ? PluginInstallErrorCode.IO_ERROR
                    : PluginInstallErrorCode.INVALID_DESCRIPTOR;
            return PluginInspection.invalid(normalized, new PluginInspection.Issue(code, ex.getMessage()));
        } catch (RuntimeException ex) {
            return PluginInspection.invalid(normalized,
                    new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR, describe(ex)));
        }
        return installService.inspect(normalized);
    }

    @Override
    public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
        PluginInstallOptions effective = options == null ? PluginInstallOptions.defaults() : options;
        PluginInspection inspection = inspect(jarPath);
        if (!inspection.isValid()) {
            PluginInspection replaceable = filterReplaceableDuplicate(inspection);
            if (!replaceable.isValid()) {
                PluginInspection.Issue primary = replaceable.issues().get(0);
                String message = replaceable.issues().stream()
                        .map(issue -> issue.code() + ": " + issue.message())
                        .collect(Collectors.joining("; "));
                return PluginInstallResult.failure(replaceable.jarPath(), replaceable.pluginId(),
                        replaceable.version(), null, primary.code(), message, null);
            }
            inspection = replaceable;
        }

        String safeId;
        String safeVersion;
        try {
            safeId = PluginUpdatePaths.sanitizePluginId(inspection.pluginId());
            safeVersion = PluginUpdatePaths.sanitizeVersion(inspection.version());
        } catch (RuntimeException ex) {
            return PluginInstallResult.failure(inspection.jarPath(), inspection.pluginId(), inspection.version(),
                    null, PluginInstallErrorCode.INVALID_DESCRIPTOR, describe(ex), ex);
        }

        try (PluginOperationLock.Lease ignored = operationLock.acquireWrite()) {
            return doInstall(inspection, safeId, safeVersion, effective);
        } catch (RuntimeException ex) {
            return PluginInstallResult.failure(inspection.jarPath(), safeId, safeVersion, null,
                    PluginInstallErrorCode.UNKNOWN, describe(ex), ex);
        }
    }

    private PluginInstallResult doInstall(
            PluginInspection inspection,
            String safeId,
            String safeVersion,
            PluginInstallOptions options) {
        Path sourceJar = inspection.jarPath();
        Path targetJar = paths.pluginsDir().resolve(safeId + "-" + safeVersion + ".jar")
                .toAbsolutePath().normalize();
        boolean targetExisted = Files.isRegularFile(targetJar);
        Path targetBackup = null;
        Set<SettingsContributor> settingsBefore = identitySet(
                settingsService == null ? List.of() : settingsService.getContributors());
        Set<ThemeContributor> themesBefore = identitySet(
                themeRegistry == null ? List.of() : themeRegistry.getContributors());
        List<SettingsContributor> oldSettings = getExtensions(SettingsContributor.class, safeId);
        List<ThemeContributor> oldThemes = getExtensions(ThemeContributor.class, safeId);

        try {
            if (targetExisted) {
                targetBackup = Files.createTempFile("nexusmod-plugin-target-", ".jar");
                Files.copy(targetJar, targetBackup, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            return PluginInstallResult.failure(sourceJar, safeId, safeVersion, null,
                    PluginInstallErrorCode.IO_ERROR,
                    "Não foi possível preservar o JAR anterior de '" + safeId + "': " + describe(ex), ex);
        }

        boolean published = false;
        boolean beforeHookCalled = false;
        try {
            Files.createDirectories(paths.pluginsDir());
            publishJar(sourceJar, targetJar);
            published = true;

            safeBefore(safeId);
            beforeHookCalled = true;

            PluginInstallResult result;
            try {
                result = installService.install(targetJar, options);
            } catch (RuntimeException ex) {
                result = PluginInstallResult.failure(targetJar, safeId, safeVersion, null,
                        PluginInstallErrorCode.UNKNOWN, describe(ex), ex);
            }

            if (result != null && result.success()) {
                removeStaleJars(safeId, targetJar);
                if (sourceJar.startsWith(paths.pluginsDir()) && !sourceJar.equals(targetJar)) {
                    deleteJarInsidePlugins(sourceJar);
                }
                safeWatcherInstall(safeId, targetJar);
                removeStaleContributors(safeId, oldSettings, oldThemes);
                safeAfter(safeId);
                return result;
            }

            restoreTargetOnFailure(targetJar, targetExisted, targetBackup);
            reconcileAfterFailure(settingsBefore, themesBefore, oldSettings, oldThemes, safeId);
            boolean rollbackOk = result != null && result.rollbackAttempted() && result.rollbackSucceeded();
            if (!rollbackOk) {
                safeBefore(safeId);
            }
            safeAfter(safeId);
            if (result == null) {
                return PluginInstallResult.failure(targetJar, safeId, safeVersion, null,
                        PluginInstallErrorCode.UNKNOWN, "Instalação não retornou resultado", null);
            }
            return result;
        } catch (Throwable t) {
            if (published) {
                restoreTargetOnFailure(targetJar, targetExisted, targetBackup);
            }
            reconcileAfterFailure(settingsBefore, themesBefore, oldSettings, oldThemes, safeId);
            if (beforeHookCalled) {
                safeBefore(safeId);
            }
            safeAfter(safeId);
            if (t instanceof IOException io) {
                return PluginInstallResult.failure(targetJar, safeId, safeVersion, null,
                        PluginInstallErrorCode.IO_ERROR,
                        "Falha ao publicar o JAR do plugin '" + safeId + "': " + describe(io), io);
            }
            return PluginInstallResult.failure(targetJar, safeId, safeVersion, null,
                    PluginInstallErrorCode.UNKNOWN, describe(t), t);
        } finally {
            deleteQuietly(targetBackup);
        }
    }

    @Override
    public PluginUninstallResult uninstall(String pluginId) {
        String safeId;
        try {
            safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        } catch (RuntimeException ex) {
            return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.INVALID_DESCRIPTOR,
                    describe(ex), ex);
        }

        try (PluginOperationLock.Lease ignored = operationLock.acquireWrite()) {
            Plugin loaded = findBundle(safeId);
            List<Path> jars = jarsForPlugin(safeId);
            if (loaded == null && jars.isEmpty()) {
                return PluginUninstallResult.failure(safeId, PluginInstallErrorCode.NOT_INSTALLED,
                        "Plugin '" + safeId + "' não está instalado.", null);
            }

            List<SettingsContributor> oldSettings = getExtensions(SettingsContributor.class, safeId);
            List<ThemeContributor> oldThemes = getExtensions(ThemeContributor.class, safeId);

            safeBefore(safeId);
            PluginUninstallResult result = null;
            if (loaded != null) {
                result = installService.uninstall(safeId);
                if (result == null) {
                    result = PluginUninstallResult.failure(safeId, PluginInstallErrorCode.UNKNOWN,
                            "Desinstalação não retornou resultado", null);
                }
                if (!result.success() && result.errorCode() != PluginInstallErrorCode.NOT_INSTALLED) {
                    safeAfter(safeId);
                    return result;
                }
            }

            boolean deleteFailed = false;
            String deleteMessage = null;
            for (Path jar : jars) {
                try {
                    if (!deleteJar(jar)) {
                        deleteFailed = true;
                        deleteMessage = "Não foi possível remover o JAR do plugin: " + jar;
                    }
                } catch (IOException ex) {
                    deleteFailed = true;
                    deleteMessage = "Não foi possível remover o JAR do plugin: " + ex.getMessage();
                    log.warn("Falha ao remover o JAR do plugin {}: {}", jar, ex.getMessage());
                }
            }

            safeWatcherRemove(safeId, null);
            unregisterAll(oldSettings, oldThemes);
            safeAfter(safeId);

            if (deleteFailed) {
                return PluginUninstallResult.failure(safeId, PluginInstallErrorCode.UNINSTALL_FAILED,
                        deleteMessage, null);
            }
            if (result != null && result.success()) {
                return PluginUninstallResult.success(safeId);
            }
            if (!jars.isEmpty()) {
                return PluginUninstallResult.success(safeId);
            }
            return result != null ? result : PluginUninstallResult.success(safeId);
        } catch (RuntimeException ex) {
            safeAfter(safeId);
            return PluginUninstallResult.failure(safeId, PluginInstallErrorCode.UNKNOWN, describe(ex), ex);
        }
    }

    @Override
    public Optional<Path> findInstalledJar(String pluginId) {
        String safeId;
        try {
            safeId = PluginUpdatePaths.sanitizePluginId(pluginId);
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
        List<Path> jars = jarsForPlugin(safeId);
        if (jars.isEmpty()) {
            return Optional.empty();
        }
        Plugin loaded = findBundle(safeId);
        if (loaded != null && loaded.getVersao() != null) {
            for (Path jar : jars) {
                Properties props = readPropertiesQuietly(jar);
                if (props != null && loaded.getVersao().equals(trimToNull(props.getProperty("plugin.version")))) {
                    return Optional.of(jar);
                }
            }
        }
        return Optional.of(jars.get(0));
    }

    /**
     * Permite reinstalar a mesma versão a partir de um JAR de staging quando o
     * plugin já está publicado no alvo determinístico deste serviço (mesmo
     * caminho em {@code pluginsDir}); a publicação substitui o arquivo com
     * backup/rollback. Conflitos de mesma versão em caminho diferente são
     * preservados.
     */
    private PluginInspection filterReplaceableDuplicate(PluginInspection inspection) {
        if (inspection == null || inspection.issues().isEmpty()) {
            return inspection;
        }
        boolean onlyDuplicate = inspection.issues().stream()
                .allMatch(issue -> issue.code() == PluginInstallErrorCode.DUPLICATE_VERSION);
        if (!onlyDuplicate) {
            return inspection;
        }
        String safeId;
        String safeVersion;
        try {
            safeId = PluginUpdatePaths.sanitizePluginId(inspection.pluginId());
            safeVersion = PluginUpdatePaths.sanitizeVersion(inspection.version());
        } catch (RuntimeException ex) {
            return inspection;
        }
        Path target = paths.pluginsDir().resolve(safeId + "-" + safeVersion + ".jar")
                .toAbsolutePath().normalize();
        if (!Files.isRegularFile(target) || !jarsForPlugin(safeId).contains(target)) {
            return inspection;
        }
        Properties props = readPropertiesQuietly(target);
        if (props == null
                || !safeId.equals(trimToNull(props.getProperty("plugin.id")))
                || !safeVersion.equals(trimToNull(props.getProperty("plugin.version")))) {
            return inspection;
        }
        Plugin loaded = findBundle(safeId);
        if (loaded == null || loaded.getVersao() == null || !safeVersion.equals(loaded.getVersao())) {
            return inspection;
        }
        return new PluginInspection(inspection.jarPath(), inspection.pluginId(), inspection.version(),
                inspection.pluginClass(), inspection.description(), inspection.provider(),
                inspection.requires(), inspection.dependencies(), List.of());
    }

    private void publishJar(Path source, Path target) throws IOException {
        Path normalizedSource = source.toAbsolutePath().normalize();
        Path normalizedTarget = target.toAbsolutePath().normalize();
        if (normalizedSource.equals(normalizedTarget)) {
            return;
        }
        if (Files.exists(normalizedTarget) && Files.isSameFile(normalizedSource, normalizedTarget)) {
            return;
        }
        Files.createDirectories(normalizedTarget.getParent());
        Path temp = Files.createTempFile(normalizedTarget.getParent(), ".publish-", ".tmp");
        try {
            Files.copy(normalizedSource, temp, StandardCopyOption.REPLACE_EXISTING);
            PluginUpdatePaths.moveAtomically(temp, normalizedTarget);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private void restoreTargetOnFailure(Path targetJar, boolean targetExisted, Path targetBackup) {
        if (targetExisted && targetBackup != null && Files.isRegularFile(targetBackup)) {
            try {
                Files.createDirectories(targetJar.getParent());
                Path temp = Files.createTempFile(targetJar.getParent(), ".restore-", ".tmp");
                try {
                    Files.copy(targetBackup, temp, StandardCopyOption.REPLACE_EXISTING);
                    PluginUpdatePaths.moveAtomically(temp, targetJar);
                } finally {
                    Files.deleteIfExists(temp);
                }
                return;
            } catch (IOException ex) {
                log.warn("Falha ao restaurar o JAR anterior do plugin {}: {}", targetJar, ex.getMessage());
            }
        }
        if (!targetExisted) {
            try {
                deleteJar(targetJar);
            } catch (IOException ex) {
                log.warn("Falha ao remover o JAR temporário do plugin {}: {}", targetJar, ex.getMessage());
            }
        }
    }

    private void removeStaleJars(String pluginId, Path targetJar) {
        for (Path jar : jarsForPlugin(pluginId)) {
            if (!jar.equals(targetJar)) {
                deleteJarInsidePlugins(jar);
            }
        }
    }

    private List<Path> jarsForPlugin(String pluginId) {
        Path pluginsDir = paths.pluginsDir();
        if (!Files.isDirectory(pluginsDir)) {
            return List.of();
        }
        List<Path> result = new ArrayList<>();
        try (Stream<Path> entries = Files.list(pluginsDir)) {
            List<Path> sorted = entries
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .sorted()
                    .toList();
            for (Path entry : sorted) {
                Properties props = readPropertiesQuietly(entry);
                if (props == null) {
                    continue;
                }
                if (pluginId.equals(trimToNull(props.getProperty("plugin.id")))) {
                    result.add(entry.toAbsolutePath().normalize());
                }
            }
        } catch (IOException ex) {
            log.warn("Não foi possível listar os JARs de plugins em {}", pluginsDir, ex);
        }
        return result;
    }

    private Plugin findBundle(String pluginId) {
        List<Plugin> bundles = osgi.bundles();
        if (bundles == null) {
            return null;
        }
        for (Plugin plugin : bundles) {
            if (pluginId.equals(plugin.getPluginId())) {
                return plugin;
            }
        }
        return null;
    }

    private boolean deleteJarInsidePlugins(Path jar) {
        if (jar == null) {
            return false;
        }
        Path normalized = jar.toAbsolutePath().normalize();
        if (!normalized.startsWith(paths.pluginsDir()) || normalized.equals(paths.pluginsDir())) {
            return false;
        }
        try {
            return deleteJar(normalized);
        } catch (IOException ex) {
            log.warn("Não foi possível remover o JAR do plugin {}: {}", normalized, ex.getMessage());
            return false;
        }
    }

    private static boolean deleteJar(Path jar) throws IOException {
        if (jar == null || !Files.isRegularFile(jar)) {
            return true;
        }
        return Files.deleteIfExists(jar);
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.debug("Não foi possível remover arquivo temporário {}", path, ex);
        }
    }

    private <T> List<T> getExtensions(Class<T> extensionPoint, String pluginId) {
        try {
            List<T> extensions = osgi.getExtensions(extensionPoint, pluginId);
            return extensions == null ? List.of() : extensions;
        } catch (RuntimeException ex) {
            log.debug("Não foi possível obter extensions de {} para {}: {}", extensionPoint.getSimpleName(),
                    pluginId, ex.getMessage());
            return List.of();
        }
    }

    private void removeStaleContributors(String pluginId, List<SettingsContributor> oldSettings,
            List<ThemeContributor> oldThemes) {
        Set<SettingsContributor> currentSettings = identitySet(getExtensions(SettingsContributor.class, pluginId));
        for (SettingsContributor old : oldSettings) {
            if (!currentSettings.contains(old)) {
                unregisterSettings(old);
            }
        }
        Set<ThemeContributor> currentThemes = identitySet(getExtensions(ThemeContributor.class, pluginId));
        for (ThemeContributor old : oldThemes) {
            if (!currentThemes.contains(old)) {
                unregisterTheme(old);
            }
        }
    }

    private void reconcileAfterFailure(Set<SettingsContributor> settingsBefore,
            Set<ThemeContributor> themesBefore, List<SettingsContributor> oldSettings,
            List<ThemeContributor> oldThemes, String pluginId) {
        if (settingsService != null) {
            Set<SettingsContributor> keep = identitySet(settingsBefore);
            keep.removeAll(oldSettings);
            keep.addAll(getExtensions(SettingsContributor.class, pluginId));
            for (SettingsContributor contributor : new ArrayList<>(settingsService.getContributors())) {
                if (!keep.contains(contributor)) {
                    unregisterSettings(contributor);
                }
            }
        }
        if (themeRegistry != null) {
            Set<ThemeContributor> keep = identitySet(themesBefore);
            keep.removeAll(oldThemes);
            keep.addAll(getExtensions(ThemeContributor.class, pluginId));
            for (ThemeContributor contributor : new ArrayList<>(themeRegistry.getContributors())) {
                if (!keep.contains(contributor)) {
                    unregisterTheme(contributor);
                }
            }
        }
    }

    private void unregisterAll(List<SettingsContributor> settings, List<ThemeContributor> themes) {
        for (SettingsContributor contributor : settings) {
            unregisterSettings(contributor);
        }
        for (ThemeContributor contributor : themes) {
            unregisterTheme(contributor);
        }
    }

    private void unregisterSettings(SettingsContributor contributor) {
        if (settingsService == null || contributor == null) {
            return;
        }
        try {
            settingsService.unregister(contributor);
        } catch (RuntimeException ex) {
            log.warn("Falha ao remover contribuição de configurações do plugin: {}", ex.getMessage());
        }
    }

    private void unregisterTheme(ThemeContributor contributor) {
        if (themeRegistry == null || contributor == null) {
            return;
        }
        try {
            themeRegistry.unregister(contributor);
        } catch (RuntimeException ex) {
            log.warn("Falha ao remover contribuição de tema do plugin: {}", ex.getMessage());
        }
    }

    private void safeBefore(String pluginId) {
        try {
            uiHooks.beforeReplace(pluginId);
        } catch (Throwable t) {
            log.warn("Falha ao preparar a UI para o plugin {}: {}", pluginId, t.getMessage());
        }
    }

    private void safeAfter(String pluginId) {
        try {
            uiHooks.afterReplace(pluginId);
        } catch (Throwable t) {
            log.warn("Falha ao atualizar a UI após operação no plugin {}: {}", pluginId, t.getMessage());
        }
    }

    private void safeWatcherInstall(String pluginId, Path jar) {
        try {
            watcherSync.onExternalInstall(pluginId, jar);
        } catch (Throwable t) {
            log.warn("Falha ao sincronizar o watcher após instalar o plugin {}: {}", pluginId, t.getMessage());
        }
    }

    private void safeWatcherRemove(String pluginId, Path jar) {
        try {
            watcherSync.onExternalRemove(pluginId, jar);
        } catch (Throwable t) {
            log.warn("Falha ao sincronizar o watcher após remover o plugin {}: {}", pluginId, t.getMessage());
        }
    }

    private static <T> Set<T> identitySet(Collection<T> values) {
        Set<T> set = Collections.newSetFromMap(new IdentityHashMap<>());
        if (values != null) {
            for (T value : values) {
                if (value != null) {
                    set.add(value);
                }
            }
        }
        return set;
    }

    private static Properties readPropertiesQuietly(Path jar) {
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            JarEntry entry = jarFile.getJarEntry("plugin.properties");
            if (entry == null || entry.isDirectory()) {
                return null;
            }
            try (InputStream in = jarFile.getInputStream(entry)) {
                Properties properties = new Properties();
                properties.load(in);
                return properties;
            }
        } catch (IOException | IllegalArgumentException ex) {
            return null;
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String describe(Throwable t) {
        if (t == null) {
            return "erro desconhecido";
        }
        String message = t.getMessage();
        if ((message == null || message.isBlank()) && t.getCause() != null) {
            message = t.getCause().getMessage();
        }
        if (message == null || message.isBlank()) {
            message = t.getClass().getSimpleName();
        }
        return message;
    }
}
