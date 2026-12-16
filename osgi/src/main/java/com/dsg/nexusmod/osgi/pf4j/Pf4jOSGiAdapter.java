package com.dsg.nexusmod.osgi.pf4j;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Collectors;

import org.pf4j.DefaultPluginManager;
import org.pf4j.ExtensionPoint;
import org.pf4j.PluginDependency;
import org.pf4j.PluginManager;
import org.pf4j.PluginRuntimeException;
import org.pf4j.PluginState;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.ObserverRegistrar;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.OsgiPlugin;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginUninstallResult;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.ui.HostEventBus;

public class Pf4jOSGiAdapter implements OSGiFramework, PluginInstallService {

	private static final Logger log = LoggerFactory.getLogger(Pf4jOSGiAdapter.class);
	
	private static final String DISABLED_KEY = "plugins.disabled";
	private static final String SYSTEM_NS = "system";

	private final PluginManager pluginManager;
	private final SettingsService settingsService;
	private final HostEnvironment hostEnvironment;
	private final Map<String, List<ExtensionPoint>> extensionsByPlugin = new LinkedHashMap<>();
	private final ObserverRegistrar observerRegistrar;
	private final Map<String, InstalledJar> installedJars = new HashMap<>();
	private final Object installLock = new Object();
	
	Map<Class<ExtensionPoint>, BiConsumer<ExtensionPoint, Plugin>> pluginPaths = new LinkedHashMap<>();
	
	private record InstalledJar(Path path, String sha256, Path backupPath) {
	}
	
	private record OldPlugin(String pluginId, Path jarPath, String version, boolean started, Path backupPath) {
	}
	
	private static final class DeadlineExceededException extends RuntimeException {
		private static final long serialVersionUID = 1L;

		DeadlineExceededException(String message) {
			super(message);
		}
	}
	
	private static final class InstallStepException extends RuntimeException {
		private static final long serialVersionUID = 1L;
		private final PluginInstallErrorCode code;

		InstallStepException(PluginInstallErrorCode code, String message, Throwable cause) {
			super(message, cause);
			this.code = code;
		}
	}
    
	public Pf4jOSGiAdapter() {
		this((SettingsService) null, HostEnvironment.resolve(), null);
	}

	public Pf4jOSGiAdapter(SettingsService settingsService) {
		this(settingsService, HostEnvironment.resolve(), null);
	}

	public Pf4jOSGiAdapter(SettingsService settingsService, HostEnvironment hostEnvironment) {
		this(settingsService, hostEnvironment, null);
	}

	public Pf4jOSGiAdapter(SettingsService settingsService, HostEnvironment hostEnvironment, EventBus eventBus) {
		// Inicializa o gerenciador de plugins do PF4J
		this.pluginManager = new DefaultPluginManager();
		this.settingsService = settingsService;
		this.hostEnvironment = hostEnvironment != null ? hostEnvironment : HostEnvironment.resolve();
		this.observerRegistrar = new ObserverRegistrar(eventBus != null ? eventBus : new HostEventBus());
	}

    @Override
    public void start() {
        // Carrega e inicia todos os plugins
        pluginManager.loadPlugins();
        pluginManager.startPlugins();
        for (PluginWrapper wrapper : pluginManager.getPlugins()) {
            if (isPluginDisabled(wrapper.getPluginId()) && wrapper.getPluginState() == PluginState.STARTED) {
                try {
                    pluginManager.stopPlugin(wrapper.getPluginId());
                } catch (Throwable e) {
                    log.warn("Falha ao impedir início do plugin desativado {}", wrapper.getPluginId(), e);
                }
            }
        }
    }

    @Override
    public void stop() {
        // Para todos os plugins
        pluginManager.stopPlugins();
        observerRegistrar.unregisterAll();
    }
    
    @Override
    public String installBundle(String directoryPath, boolean started) {
        if (directoryPath == null || directoryPath.isBlank()) {
            throw new IllegalArgumentException("Caminho do plugin não informado.");
        }
        PluginInstallResult result = install(Path.of(directoryPath), PluginInstallOptions.defaults().withStart(started));
        if (!result.success()) {
            throw new IllegalStateException("Falha ao instalar plugin " + directoryPath + " ["
                    + result.errorCode() + "]: " + result.message(), result.cause());
        }
        return result.pluginId();
    }

    @Override
    public PluginInspection inspect(Path jarPath) {
        synchronized (installLock) {
            return doInspect(jarPath);
        }
    }

    @Override
    public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
        PluginInstallOptions effective = options == null ? PluginInstallOptions.defaults() : options;
        synchronized (installLock) {
            return doInstall(jarPath, effective);
        }
    }

    @Override
    public PluginUninstallResult uninstall(String pluginId) {
        synchronized (installLock) {
            return doUninstall(pluginId);
        }
    }

    private PluginInstallResult doInstall(Path jarPath, PluginInstallOptions options) {
        Path normalizedPath = normalizePath(jarPath);
        PluginInspection inspection = doInspect(jarPath);
        if (!inspection.isValid()) {
            return failureFromInspection(normalizedPath, inspection);
        }

        String pluginId = inspection.pluginId();
        String version = inspection.version();
        long deadline = System.nanoTime() + options.timeout().toNanos();

        String newHash;
        try {
            newHash = sha256(normalizedPath);
        } catch (IOException e) {
            return PluginInstallResult.failure(normalizedPath, pluginId, version, null,
                    PluginInstallErrorCode.IO_ERROR, "Não foi possível ler o arquivo do plugin: " + e.getMessage(), e);
        }

        PluginWrapper existing = pluginManager.getPlugin(pluginId);
        if (existing != null) {
            boolean sameVersion = Objects.equals(version, existing.getDescriptor().getVersion());
            boolean samePath = isSamePath(existing.getPluginPath(), normalizedPath);
            if (sameVersion && samePath && isSameContent(existing, newHash)) {
                return ensureRunning(existing, options, normalizedPath, version, newHash, deadline);
            }
            if (!options.replaceExisting()) {
                return PluginInstallResult.failure(normalizedPath, pluginId, version,
                        existing.getPluginState().name(), PluginInstallErrorCode.PLUGIN_ALREADY_INSTALLED,
                        "Plugin '" + pluginId + "' já está instalado (versão "
                                + existing.getDescriptor().getVersion() + ") em " + existing.getPluginPath(), null);
            }
        }

        try {
            checkDeadline(deadline, "iniciar a instalação de " + pluginId);
        } catch (DeadlineExceededException e) {
            return PluginInstallResult.failure(normalizedPath, pluginId, version,
                    existing != null ? existing.getPluginState().name() : null,
                    PluginInstallErrorCode.TIMEOUT, e.getMessage(), null);
        }

        OldPlugin old = null;
        if (existing != null) {
            try {
                old = backupAndRemove(existing, options.rollbackOnFailure(), normalizedPath);
            } catch (Throwable t) {
                return PluginInstallResult.failure(normalizedPath, pluginId, version,
                        existing.getPluginState() != null ? existing.getPluginState().name() : null,
                        PluginInstallErrorCode.UNLOAD_FAILED,
                        "Não foi possível remover a versão anterior do plugin '" + pluginId + "': " + describeFailure(t),
                        t);
            }
        }

        PluginInstallErrorCode failureCode = PluginInstallErrorCode.LOAD_FAILED;
        try {
            checkDeadline(deadline, "carregar o plugin " + pluginId);
            String loadedId = pluginManager.loadPlugin(normalizedPath);
            if (loadedId == null) {
                throw new PluginRuntimeException("PluginManager não retornou o id do plugin carregado.");
            }
            PluginWrapper wrapper = pluginManager.getPlugin(loadedId);
            if (wrapper == null) {
                throw new PluginRuntimeException("Plugin '%s' carregado mas ausente do PluginManager.", loadedId);
            }
            if (wrapper.getPluginState() == PluginState.FAILED) {
                throw new PluginRuntimeException(wrapper.getFailedException(), "Falha ao carregar o plugin '%s'.", pluginId);
            }
            if (!pluginId.equals(loadedId)) {
                throw new PluginRuntimeException("Id do plugin carregado ('%s') difere do descritor ('%s').", loadedId, pluginId);
            }

            boolean shouldStart = options.start() && !isPluginDisabled(pluginId);
            if (shouldStart) {
                failureCode = PluginInstallErrorCode.START_FAILED;
                checkDeadline(deadline, "iniciar o plugin " + pluginId);
                PluginState state = pluginManager.startPlugin(pluginId);
                PluginWrapper startedWrapper = pluginManager.getPlugin(pluginId);
                if (state != PluginState.STARTED || startedWrapper == null) {
                    Throwable failed = startedWrapper != null ? startedWrapper.getFailedException() : null;
                    throw new InstallStepException(PluginInstallErrorCode.START_FAILED,
                            "Plugin '" + pluginId + "' não iniciou (estado " + state + ")", failed);
                }
                wrapper = startedWrapper;
                loadgetExtensions(pluginId, wrapper, true);
            } else {
                failureCode = PluginInstallErrorCode.LOAD_FAILED;
                loadgetExtensions(pluginId, wrapper, false);
            }

            checkDeadline(deadline, "finalizar a instalação do plugin " + pluginId);
            rememberInstalled(pluginId, normalizedPath, newHash);
            cleanupBackup(old);
            deleteReplacedJar(old, normalizedPath);
            return PluginInstallResult.success(pluginId, version, wrapper.getPluginState().name(), normalizedPath);
        } catch (Throwable t) {
            if (t instanceof DeadlineExceededException) {
                failureCode = PluginInstallErrorCode.TIMEOUT;
            } else if (t instanceof InstallStepException step) {
                failureCode = step.code;
            }
            cleanupFailedPlugin(pluginId);
            boolean rollbackAttempted = old != null && options.rollbackOnFailure();
            boolean rollbackSucceeded = false;
            if (rollbackAttempted) {
                rollbackSucceeded = restoreOldPlugin(old);
            }
            if (!(rollbackAttempted && rollbackSucceeded)) {
                cleanupBackup(old);
            }
            String message = describeFailure(t);
            if (rollbackAttempted) {
                message += rollbackSucceeded
                        ? " (versão anterior restaurada)"
                        : " (falha ao restaurar a versão anterior)";
            }
            return PluginInstallResult.failure(normalizedPath, pluginId, version, null, failureCode, message, t)
                    .withRollback(rollbackAttempted, rollbackSucceeded);
        }
    }

    private PluginInstallResult ensureRunning(PluginWrapper existing, PluginInstallOptions options, Path jarPath,
            String version, String hash, long deadline) {
        String pluginId = existing.getPluginId();
        if (!options.start() || isPluginDisabled(pluginId) || existing.getPluginState() == PluginState.STARTED) {
            rememberInstalled(pluginId, jarPath, hash);
            return PluginInstallResult.success(pluginId, version, existing.getPluginState().name(), jarPath);
        }
        try {
            checkDeadline(deadline, "iniciar o plugin " + pluginId);
            PluginState state = pluginManager.startPlugin(pluginId);
            PluginWrapper wrapper = pluginManager.getPlugin(pluginId);
            if (state != PluginState.STARTED || wrapper == null) {
                Throwable failed = wrapper != null ? wrapper.getFailedException() : null;
                throw new InstallStepException(PluginInstallErrorCode.START_FAILED,
                        "Plugin '" + pluginId + "' não iniciou (estado " + state + ")", failed);
            }
            loadgetExtensions(pluginId, wrapper, true);
            rememberInstalled(pluginId, jarPath, hash);
            return PluginInstallResult.success(pluginId, version, wrapper.getPluginState().name(), jarPath);
        } catch (Throwable t) {
            PluginInstallErrorCode code = t instanceof InstallStepException step
                    ? step.code
                    : t instanceof DeadlineExceededException
                            ? PluginInstallErrorCode.TIMEOUT
                            : PluginInstallErrorCode.START_FAILED;
            return PluginInstallResult.failure(jarPath, pluginId, version,
                    existing.getPluginState() != null ? existing.getPluginState().name() : null,
                    code, describeFailure(t), t);
        }
    }

    private PluginUninstallResult doUninstall(String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.NOT_INSTALLED,
                    "Id do plugin não informado.", null);
        }
        PluginWrapper existing = pluginManager.getPlugin(pluginId);
        if (existing == null) {
            return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.NOT_INSTALLED,
                    "Plugin '" + pluginId + "' não está instalado.", null);
        }
        try {
            if (existing.getPluginState() == PluginState.STARTED) {
                try {
                    pluginManager.stopPlugin(pluginId);
                } catch (Throwable e) {
                    log.warn("Falha ao parar o plugin {} durante desinstalação", pluginId, e);
                }
                fireLifecycle(pluginId, OsgiPlugin::stop);
            }
            fireLifecycle(pluginId, OsgiPlugin::dispose);
            pluginManager.deletePlugin(pluginId);
            if (pluginManager.getPlugin(pluginId) != null) {
                pluginManager.unloadPlugin(pluginId);
            }
            extensionsByPlugin.remove(pluginId);
            observerRegistrar.unregister(pluginId);
            deleteBackup(installedJars.remove(pluginId));
            if (pluginManager.getPlugin(pluginId) != null) {
                return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.UNINSTALL_FAILED,
                        "Plugin '" + pluginId + "' continua carregado após a desinstalação.", null);
            }
            return PluginUninstallResult.success(pluginId);
        } catch (Throwable t) {
            log.error("Falha ao desinstalar o plugin {}", pluginId, t);
            return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.UNINSTALL_FAILED,
                    describeFailure(t), t);
        }
    }

    private PluginInstallResult failureFromInspection(Path jarPath, PluginInspection inspection) {
        PluginInspection.Issue primary = inspection.issues().get(0);
        String message = inspection.issues().stream()
                .map(PluginInspection.Issue::message)
                .collect(Collectors.joining(" "));
        return PluginInstallResult.failure(jarPath, inspection.pluginId(), inspection.version(), null,
                primary.code(), message, null);
    }

    private PluginInspection doInspect(Path jarPath) {
        Path normalized = normalizePath(jarPath);
        if (jarPath == null) {
            return PluginInspection.invalid(null,
                    new PluginInspection.Issue(PluginInstallErrorCode.INVALID_PATH, "Caminho do plugin não informado."));
        }
        if (!Files.exists(jarPath)) {
            return PluginInspection.invalid(normalized, new PluginInspection.Issue(
                    PluginInstallErrorCode.INVALID_PATH, "Arquivo do plugin não encontrado: " + jarPath));
        }
        if (!Files.isRegularFile(jarPath)) {
            return PluginInspection.invalid(normalized, new PluginInspection.Issue(
                    PluginInstallErrorCode.INVALID_PATH, "Caminho do plugin não é um arquivo: " + jarPath));
        }
        if (!Files.isReadable(jarPath)) {
            return PluginInspection.invalid(normalized, new PluginInspection.Issue(
                    PluginInstallErrorCode.INVALID_PATH, "Arquivo do plugin não pode ser lido: " + jarPath));
        }

        Properties props;
        try {
            props = loadPluginProperties(normalized);
        } catch (IOException e) {
            return PluginInspection.invalid(normalized,
                    new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR, e.getMessage()));
        }

        List<PluginInspection.Issue> issues = new ArrayList<>();
        String pluginId = trimToNull(props.getProperty("plugin.id"));
        String version = trimToNull(props.getProperty("plugin.version"));
        String pluginClass = trimToNull(props.getProperty("plugin.class"));
        String description = props.getProperty("plugin.description");
        String provider = props.getProperty("plugin.provider");
        String requires = trimToNull(props.getProperty("plugin.requires"));

        if (pluginId == null) {
            issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                    "plugin.id é obrigatório."));
        } else if (pluginId.chars().anyMatch(Character::isWhitespace)) {
            issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                    "plugin.id não pode conter espaços."));
        }
        if (version == null) {
            issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                    "plugin.version é obrigatório."));
        } else if (!isValidVersion(version)) {
            issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                    "plugin.version inválido ('" + version + "'); use versão semântica (ex.: 1.0.0)."));
        }
        if (pluginClass == null) {
            issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                    "plugin.class é obrigatório."));
        }

        if (requires != null) {
            String hostVersion = pluginManager.getSystemVersion();
            try {
                if (hostVersion == null || hostVersion.isBlank()) {
                    issues.add(new PluginInspection.Issue(PluginInstallErrorCode.HOST_INCOMPATIBLE,
                            "Não foi possível verificar plugin.requires '" + requires + "': versão do host desconhecida."));
                } else if (!pluginManager.getVersionManager().checkVersionConstraint(hostVersion, requires)) {
                    issues.add(new PluginInspection.Issue(PluginInstallErrorCode.HOST_INCOMPATIBLE,
                            "Plugin exige host " + requires + ", versão atual " + hostVersion + "."));
                }
            } catch (RuntimeException e) {
                issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                        "plugin.requires inválido ('" + requires + "'): " + describeFailure(e)));
            }
        }

        List<PluginInspection.Dependency> dependencies = new ArrayList<>();
        String rawDependencies = props.getProperty("plugin.dependencies");
        if (rawDependencies != null && !rawDependencies.isBlank()) {
            for (String token : rawDependencies.split(",")) {
                String raw = token.trim();
                if (raw.isEmpty()) {
                    continue;
                }
                PluginDependency parsed;
                try {
                    parsed = new PluginDependency(raw);
                } catch (RuntimeException e) {
                    issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                            "Dependência inválida em plugin.dependencies: '" + raw + "'."));
                    continue;
                }
                String dependencyId = trimToNull(parsed.getPluginId());
                if (dependencyId == null) {
                    issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                            "Dependência sem plugin.id em plugin.dependencies: '" + raw + "'."));
                    continue;
                }
                dependencies.add(new PluginInspection.Dependency(dependencyId,
                        parsed.getPluginVersionSupport(), parsed.isOptional()));
            }
        }

        for (PluginInspection.Dependency dependency : dependencies) {
            if (pluginId != null && pluginId.equals(dependency.pluginId())) {
                issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                        "Plugin não pode depender de si mesmo ('" + pluginId + "')."));
                continue;
            }
            String dependencyVersion = findDependencyVersion(dependency.pluginId(), normalized);
            if (dependencyVersion == null) {
                if (!dependency.optional()) {
                    issues.add(new PluginInspection.Issue(PluginInstallErrorCode.DEPENDENCY_MISSING,
                            "Dependência obrigatória '" + dependency.pluginId() + "' não encontrada."));
                }
                continue;
            }
            if (dependency.versionSupport() != null && !dependency.versionSupport().isBlank()
                    && !"*".equals(dependency.versionSupport())) {
                try {
                    if (!pluginManager.getVersionManager().checkVersionConstraint(dependencyVersion,
                            dependency.versionSupport())) {
                        issues.add(new PluginInspection.Issue(PluginInstallErrorCode.DEPENDENCY_VERSION_MISMATCH,
                                "Dependência '" + dependency.pluginId() + "' exige "
                                        + dependency.versionSupport() + ", versão disponível " + dependencyVersion + "."));
                    }
                } catch (RuntimeException e) {
                    issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
                            "Restrição de versão inválida para dependência '" + dependency.pluginId()
                                    + "': " + dependency.versionSupport()));
                }
            }
        }

        if (pluginId != null && version != null) {
            PluginWrapper existing = pluginManager.getPlugin(pluginId);
            if (existing != null && Objects.equals(version, existing.getDescriptor().getVersion())
                    && !isSamePath(existing.getPluginPath(), normalized)) {
                issues.add(new PluginInspection.Issue(PluginInstallErrorCode.DUPLICATE_VERSION,
                        "Plugin '" + pluginId + "' versão " + version + " já está instalado a partir de "
                                + existing.getPluginPath() + "; desinstale-o ou incremente plugin.version."));
            }
        }

        return new PluginInspection(normalized, pluginId, version, pluginClass, description, provider, requires,
                dependencies, issues);
    }

    private String findDependencyVersion(String dependencyId, Path currentJar) {
        PluginWrapper loaded = pluginManager.getPlugin(dependencyId);
        if (loaded != null) {
            return Objects.toString(loaded.getDescriptor().getVersion(), "");
        }
        File[] files = hostEnvironment.getPluginsDir().toFile()
                .listFiles((dir, name) -> name.endsWith(".jar"));
        if (files == null) {
            return null;
        }
        for (File file : files) {
            Path candidate = file.toPath().toAbsolutePath().normalize();
            if (candidate.equals(currentJar)) {
                continue;
            }
            try {
                Properties props = loadPluginProperties(candidate);
                if (dependencyId.equals(trimToNull(props.getProperty("plugin.id")))) {
                    return Objects.toString(trimToNull(props.getProperty("plugin.version")), "");
                }
            } catch (IOException e) {
                log.trace("Ignorando arquivo que não é plugin ao procurar dependência: {}", file.getName());
            }
        }
        return null;
    }

    private boolean isValidVersion(String version) {
        try {
            pluginManager.getVersionManager().compareVersions(version, "0.0.0");
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private OldPlugin backupAndRemove(PluginWrapper existing, boolean backup, Path newPath) throws IOException {
        String pluginId = existing.getPluginId();
        Path jarPath = existing.getPluginPath();
        String version = existing.getDescriptor().getVersion();
        boolean started = existing.getPluginState() == PluginState.STARTED;
        InstalledJar installed = installedJars.get(pluginId);
        Path backupPath = installed != null ? installed.backupPath() : null;
        if (backup) {
            if (backupPath == null || !Files.exists(backupPath)) {
                backupPath = jarPath != null && Files.exists(jarPath) ? createBackup(jarPath) : null;
            }
        } else {
            deleteBackup(installed);
            backupPath = null;
        }
        if (started) {
            try {
                pluginManager.stopPlugin(pluginId);
            } catch (Throwable e) {
                log.warn("Falha ao parar o plugin {} antes da substituição", pluginId, e);
            }
            fireLifecycle(pluginId, OsgiPlugin::stop);
        }
        fireLifecycle(pluginId, OsgiPlugin::dispose);
        extensionsByPlugin.remove(pluginId);
        observerRegistrar.unregister(pluginId);
        boolean deleteFromManager = jarPath != null && !isSamePath(jarPath, newPath);
        if (deleteFromManager) {
            try {
                pluginManager.deletePlugin(pluginId);
            } catch (Throwable e) {
                log.warn("Falha ao remover o plugin {} do PluginManager", pluginId, e);
            }
        }
        if (pluginManager.getPlugin(pluginId) != null) {
            boolean unloaded = pluginManager.unloadPlugin(pluginId);
            if (!unloaded && pluginManager.getPlugin(pluginId) != null) {
                throw new IllegalStateException("PluginManager não conseguiu descarregar o plugin " + pluginId);
            }
        }
        installedJars.remove(pluginId);
        return new OldPlugin(pluginId, jarPath, version, started, backupPath);
    }

    private boolean restoreOldPlugin(OldPlugin old) {
        if (old == null || old.jarPath == null) {
            return false;
        }
        Path oldPath = normalizePath(old.jarPath);
        try {
            if (old.backupPath != null) {
                if (oldPath.getParent() != null) {
                    Files.createDirectories(oldPath.getParent());
                }
                Files.copy(old.backupPath, oldPath, StandardCopyOption.REPLACE_EXISTING);
            } else if (!Files.exists(oldPath)) {
                return false;
            }
            String loadedId = pluginManager.loadPlugin(oldPath);
            if (loadedId == null) {
                return false;
            }
            PluginWrapper wrapper = pluginManager.getPlugin(loadedId);
            if (wrapper == null) {
                return false;
            }
            if (old.started) {
                PluginState state = pluginManager.startPlugin(loadedId);
                wrapper = pluginManager.getPlugin(loadedId);
                if (state != PluginState.STARTED || wrapper == null) {
                    return false;
                }
                loadgetExtensions(loadedId, wrapper, true);
            } else {
                loadgetExtensions(loadedId, wrapper, false);
            }
            String hash = sha256(old.backupPath != null ? old.backupPath : oldPath);
            Path keepBackup = old.backupPath != null ? old.backupPath : createBackup(oldPath);
            installedJars.put(loadedId, new InstalledJar(oldPath, hash, keepBackup));
            return true;
        } catch (Throwable t) {
            log.error("Falha ao restaurar o plugin {} a partir de {}", old.pluginId, oldPath, t);
            return false;
        }
    }

    private void cleanupFailedPlugin(String pluginId) {
        if (pluginId == null) {
            return;
        }
        try {
            PluginWrapper wrapper = pluginManager.getPlugin(pluginId);
            boolean hadExtensions = extensionsByPlugin.containsKey(pluginId);
            if (wrapper != null && wrapper.getPluginState() == PluginState.STARTED) {
                try {
                    pluginManager.stopPlugin(pluginId);
                } catch (Throwable e) {
                    log.warn("Falha ao parar o plugin {} durante rollback", pluginId, e);
                }
            }
            if (hadExtensions) {
                fireLifecycle(pluginId, OsgiPlugin::stop);
                fireLifecycle(pluginId, OsgiPlugin::dispose);
            }
            if (wrapper != null && pluginManager.getPlugin(pluginId) != null) {
                try {
                    pluginManager.unloadPlugin(pluginId);
                } catch (Throwable e) {
                    log.warn("Falha ao descarregar o plugin {} durante rollback", pluginId, e);
                }
            }
        } finally {
            extensionsByPlugin.remove(pluginId);
            observerRegistrar.unregister(pluginId);
            deleteBackup(installedJars.remove(pluginId));
        }
    }

    private void cleanupBackup(OldPlugin old) {
        if (old == null || old.backupPath == null) {
            return;
        }
        deleteBackupFile(old.backupPath);
    }

    private void rememberInstalled(String pluginId, Path jarPath, String hash) {
        InstalledJar current = installedJars.get(pluginId);
        if (current != null && hash.equals(current.sha256()) && isSamePath(current.path(), jarPath)) {
            return;
        }
        try {
            Path backup = createBackup(jarPath);
            InstalledJar previous = installedJars.put(pluginId, new InstalledJar(jarPath, hash, backup));
            deleteBackup(previous);
        } catch (IOException e) {
            log.warn("Não foi possível criar backup do plugin instalado {}", pluginId, e);
            installedJars.put(pluginId, new InstalledJar(jarPath, hash, null));
        }
    }

    private static Path createBackup(Path jarPath) throws IOException {
        Path backup = Files.createTempFile("nexusmod-plugin-backup-", ".jar");
        Files.copy(jarPath, backup, StandardCopyOption.REPLACE_EXISTING);
        return backup;
    }

    private void deleteBackup(InstalledJar installed) {
        if (installed != null && installed.backupPath() != null) {
            deleteBackupFile(installed.backupPath());
        }
    }

    private void deleteBackupFile(Path backupPath) {
        try {
            Files.deleteIfExists(backupPath);
        } catch (IOException e) {
            log.debug("Não foi possível remover o backup temporário {}", backupPath, e);
        }
    }

    private void deleteReplacedJar(OldPlugin old, Path newPath) {
        if (old == null || old.jarPath == null) {
            return;
        }
        Path oldPath = normalizePath(old.jarPath);
        if (oldPath.equals(newPath)) {
            return;
        }
        if (!oldPath.startsWith(hostEnvironment.getPluginsDir())) {
            return;
        }
        try {
            Files.deleteIfExists(oldPath);
        } catch (IOException e) {
            log.warn("Não foi possível remover o jar da versão anterior {}", oldPath, e);
        }
    }

    private void checkDeadline(long deadlineNanos, String action) {
        if (System.nanoTime() > deadlineNanos) {
            throw new DeadlineExceededException("Tempo limite excedido ao " + action + ".");
        }
    }

    private boolean isSameContent(PluginWrapper existing, String newHash) {
        InstalledJar installed = installedJars.get(existing.getPluginId());
        if (installed != null) {
            return newHash.equals(installed.sha256());
        }
        Path path = existing.getPluginPath();
        if (path == null || !Files.exists(path)) {
            return false;
        }
        try {
            return newHash.equals(sha256(normalizePath(path)));
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isSamePath(Path first, Path second) {
        if (first == null || second == null) {
            return false;
        }
        Path a = normalizePath(first);
        Path b = normalizePath(second);
        if (a.equals(b)) {
            return true;
        }
        try {
            return Files.exists(a) && Files.exists(b) && Files.isSameFile(a, b);
        } catch (IOException e) {
            return false;
        }
    }

    private static Path normalizePath(Path path) {
        return path == null ? null : path.toAbsolutePath().normalize();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String describeFailure(Throwable t) {
        String message = t.getMessage();
        if ((message == null || message.isBlank()) && t.getCause() != null) {
            message = t.getCause().getMessage();
        }
        if (message == null || message.isBlank()) {
            message = t.getClass().getSimpleName();
        }
        return message;
    }

    private static String sha256(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(path)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    digest.update(buffer, 0, read);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 não disponível", e);
        }
    }

    private static Properties loadPluginProperties(Path jarPath) throws IOException {
        try (JarFile jarFile = new JarFile(jarPath.toFile())) {
            JarEntry entry = jarFile.getJarEntry("plugin.properties");
            if (entry == null) {
                throw new IOException("plugin.properties não encontrado no JAR: " + jarPath.getFileName());
            }
            try (InputStream inputStream = jarFile.getInputStream(entry)) {
                Properties properties = new Properties();
                properties.load(inputStream);
                return properties;
            }
        } catch (java.util.zip.ZipException e) {
            throw new IOException("Arquivo não é um JAR válido: " + jarPath.getFileName(), e);
        }
    }

    private void removeDisabled(String pluginId) {
        Set<String> disabled = disabledIds();
        if (disabled.remove(pluginId)) {
            persistDisabled(disabled);
        }
    }

	private void loadgetExtensions(String pluginId, PluginWrapper plugin, boolean started) {
		observerRegistrar.unregister(pluginId);
		List<ExtensionPoint> loaded = new ArrayList<>();
		pluginPaths.forEach((classPlugin, putter) -> {
			var pluginDTO = toPluginDto(plugin);
			putter.accept(null, pluginDTO);
			
			List<ExtensionPoint> listeners = pluginManager.getExtensions(classPlugin, pluginId);
			int i = 0;
			for (ExtensionPoint listener : listeners) {
				pluginDTO.setOrdem(i++);
				loaded.add(listener);
				putter.accept(listener, pluginDTO);
			}
		});
		extensionsByPlugin.put(pluginId, loaded);

		if (started && !isPluginDisabled(pluginId)) {
			registerObservers(pluginId, loaded);
			loaded.stream()
				.filter(OsgiPlugin.class::isInstance)
				.map(OsgiPlugin.class::cast)
				.forEach(OsgiPlugin::start);
		}
	}

	private void registerObservers(String pluginId, List<ExtensionPoint> loaded) {
		Set<Class<?>> scanned = new LinkedHashSet<>();
		for (ExtensionPoint extension : loaded) {
			if (extension != null && scanned.add(extension.getClass())) {
				observerRegistrar.register(pluginId, extension);
			}
		}
		for (Object extension : (List<?>) pluginManager.getExtensions(pluginId)) {
			if (extension != null && scanned.add(extension.getClass())) {
				observerRegistrar.register(pluginId, extension);
			}
		}
	}

	private Plugin toPluginDto(PluginWrapper wrapper) {
		Plugin dto = new Plugin(
				wrapper.getPluginId(),
				wrapper.getDescriptor().getVersion(),
				com.dsg.nexusmod.osgi.PluginState.from(wrapper.getPluginState().name()),
				wrapper.getDescriptor().getPluginDescription());
		dto.setHomepage(readHomepage(wrapper.getPluginPath()));
		return dto;
	}

	private static String readHomepage(Path pluginPath) {
		if (pluginPath == null) {
			return null;
		}
		try {
			if (Files.isDirectory(pluginPath)) {
				Path descriptor = pluginPath.resolve("plugin.properties");
				if (!Files.isRegularFile(descriptor)) {
					return null;
				}
				try (InputStream in = Files.newInputStream(descriptor)) {
					Properties properties = new Properties();
					properties.load(in);
					return trimToNull(properties.getProperty("plugin.homepage"));
				}
			}
			return trimToNull(loadPluginProperties(pluginPath).getProperty("plugin.homepage"));
		} catch (Exception e) {
			log.trace("Não foi possível ler plugin.homepage de {}", pluginPath, e);
			return null;
		}
	}

    @Override
    public void stopBundle(String pluginId) {
    	
        PluginState state = pluginManager.stopPlugin(pluginId);
        if (state != PluginState.STOPPED) {
            System.err.println("Falha ao parar o plugin " + pluginId);
        }
        fireLifecycle(pluginId, OsgiPlugin::stop);
        observerRegistrar.unregister(pluginId);
    }
    
    @Override
    public void deleteBundle(String pluginId) {
    	var plugin = pluginManager.getPlugin(pluginId);
    	Path jarPath = null;
    	if (plugin != null) {
    		jarPath = plugin.getPluginPath();
    	} else {
    		String jar = findJarByPluginId(pluginId);
    		if (jar != null) {
    			jarPath = Path.of(jar);
    		}
    	}
    	if (jarPath != null) {
    		log.trace("{}: {}", pluginId, jarPath);
    		try {
				Files.deleteIfExists(jarPath);
			} catch (IOException e) {
				log.error("Erro ao deletar o plugin {}", pluginId, e);
			}
    	}
    	Set<String> disabled = disabledIds();
    	if (disabled.remove(pluginId)) {
    		persistDisabled(disabled);
    	}
    }

    @Override
    public void restartBundle(String pluginId) {
    	
    	var plugin = pluginManager.getPlugin(pluginId);
    	PluginState state = plugin.getPluginState();
    	
    	if(state.equals(PluginState.STARTED)) {
    		pluginManager.stopPlugin(pluginId);
    		fireLifecycle(pluginId, OsgiPlugin::stop);
    		observerRegistrar.unregister(pluginId);
    	}
    	if((state.equals(PluginState.STOPPED) || state.equals(PluginState.RESOLVED))
    			&& !isPluginDisabled(pluginId)) {
    		pluginManager.startPlugin(pluginId);
    		var pluginStart = pluginManager.getPlugin(pluginId);
    		loadgetExtensions(pluginId, pluginStart, true);
    	}
    }

    @Override
    public void uninstallBundle(String pluginId) {
        PluginUninstallResult result = uninstall(pluginId);
        if (!result.success()) {
            log.warn("Falha ao desinstalar o plugin {} [{}]: {}", pluginId, result.errorCode(), result.message());
        }
    }

    @Override
    public void disablePlugin(String pluginId) {
    	if (pluginId == null || pluginId.isBlank()) {
    		return;
    	}
    	var plugin = pluginManager.getPlugin(pluginId);
    	if (plugin != null && plugin.getPluginState() == PluginState.STARTED) {
    		stopBundle(pluginId);
    	}
    	Set<String> disabled = disabledIds();
    	disabled.add(pluginId);
    	persistDisabled(disabled);
    	log.info("Plugin desativado: {}", pluginId);
    }

    @Override
    public void enablePlugin(String pluginId) {
    	if (pluginId == null || pluginId.isBlank()) {
    		return;
    	}
    	Set<String> disabled = disabledIds();
    	disabled.remove(pluginId);
    	persistDisabled(disabled);
    	
    	var plugin = pluginManager.getPlugin(pluginId);
    	if (plugin == null) {
    		String jar = findJarByPluginId(pluginId);
    		if (jar != null) {
    			PluginInstallResult installResult = install(Path.of(jar), PluginInstallOptions.defaults());
    			if (!installResult.success()) {
    				log.warn("Falha ao ativar o plugin {} [{}]: {}", pluginId,
    						installResult.errorCode(), installResult.message());
    			}
    		} else {
    			log.warn("Jar do plugin {} não encontrado para ativação", pluginId);
    		}
    	} else if (plugin.getPluginState() != PluginState.STARTED) {
    		restartBundle(pluginId);
    	}
    	log.info("Plugin ativado: {}", pluginId);
    }

    @Override
    public boolean isPluginDisabled(String pluginId) {
    	return pluginId != null && disabledIds().contains(pluginId);
    }

    private void fireLifecycle(String pluginId, Consumer<OsgiPlugin> action) {
    	List<ExtensionPoint> extensions = extensionsByPlugin.getOrDefault(pluginId, List.of());
    	extensions.stream()
    		.filter(OsgiPlugin.class::isInstance)
    		.map(OsgiPlugin.class::cast)
    		.forEach(action);
    }

    private Set<String> disabledIds() {
    	String raw = settingsService == null ? "" : settingsService.get(SYSTEM_NS, DISABLED_KEY, "");
    	if (raw == null || raw.isBlank()) {
    		return new LinkedHashSet<>();
    	}
    	return Arrays.stream(raw.split(","))
    			.map(String::trim)
    			.filter(s -> !s.isEmpty())
    			.collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private void persistDisabled(Set<String> disabled) {
    	if (settingsService == null) {
    		return;
    	}
    	settingsService.set(SYSTEM_NS, DISABLED_KEY, String.join(",", disabled));
    }

    private String findJarByPluginId(String pluginId) {
    	File[] files = hostEnvironment.getPluginsDir().toFile().listFiles((dir, name) -> name.endsWith(".jar"));
    	if (files == null) {
    		return null;
    	}
    	for (File file : files) {
    		try {
    			Properties props = loadPluginProperties(file.toPath());
    			if (pluginId.equals(trimToNull(props.getProperty("plugin.id")))) {
    				return file.getCanonicalPath();
    			}
    		} catch (IOException e) {
    			log.trace("Ignorando arquivo que não é plugin: {}", file.getName());
    		}
    	}
    	return null;
    }

	@Override
	@SuppressWarnings("unchecked")
	public <T> void registerPlugin(Class<T> type, BiConsumer<T, Plugin> handler) {
		pluginPaths.put((Class<ExtensionPoint>) (Class<?>) type,
				(BiConsumer<ExtensionPoint, Plugin>) (BiConsumer<?, ?>) handler);
	}

	@Override
	public List<Plugin> bundles() {
		// TODO Auto-generated method stub
		return pluginManager.getPlugins()
				.stream()
				.map(this::toPluginDto)
				.toList();
	}

	@Override
	public List<Plugin> availablePlugins() {
		Map<String, Plugin> result = new LinkedHashMap<>();

		pluginManager.getPlugins().forEach(p -> {
			result.put(p.getPluginId(), toPluginDto(p));
		});

		File[] files = hostEnvironment.getPluginsDir().toFile().listFiles((dir, name) -> name.endsWith(".jar"));
		if (files != null) {
			for (File file : files) {
				try {
					Properties props = loadPluginProperties(file.toPath());
					String id = trimToNull(props.getProperty("plugin.id"));
					if (id != null && !result.containsKey(id)) {
						String state = isPluginDisabled(id) ? "DISABLED" : "NOT_LOADED";
						Plugin dto = new Plugin(id, props.getProperty("plugin.version"),
								com.dsg.nexusmod.osgi.PluginState.from(state),
								props.getProperty("plugin.description"));
						dto.setHomepage(trimToNull(props.getProperty("plugin.homepage")));
						result.put(id, dto);
					}
				} catch (IOException e) {
					log.trace("Ignorando arquivo que não é plugin: {}", file.getName());
				}
			}
		}

		return new ArrayList<>(result.values());
	}

	@Override
	public void loadPlugins() {
		this.pluginManager.loadPlugins();
	}

	@Override
	public void copyInstallBundle(String canonicalPath) {
		Path sourceFile = Path.of(canonicalPath);
		Path destinationDir = hostEnvironment.getPluginsDir();
        try {
        	Files.createDirectories(destinationDir);

            // Caminho do arquivo dentro do diretório de destino
            Path destinationFile = destinationDir.resolve(sourceFile.getFileName());

            
            // Copiar o arquivo
            Files.copy(sourceFile, destinationFile, StandardCopyOption.REPLACE_EXISTING);
            log.trace("Arquivo copiado com sucesso para: " + destinationFile);
        } catch (IOException e) {
        	log.error("Erro ao copiar o arquivo: {}" , e.getMessage());
        }
		
	}
	
	public static Properties getPluginProperties(Path pluginPath)  {
		try {
			return loadPluginProperties(pluginPath);
		} catch (Exception e) {
			throw new RuntimeException("não é um plugin", e);
		}
    }
}