package com.dsg.nexusmod.osgi.pf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.pf4j.PluginManager;
import org.pf4j.PluginRuntimeException;
import org.pf4j.PluginState;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginUninstallResult;

import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.describeFailure;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.isSamePath;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.normalizePath;

/**
 * Instalação, upgrade, rollback e compensação de plugins no PF4J.
 */
public class PluginInstallCoordinator implements PluginInstallService {

	private static final Logger log = LoggerFactory.getLogger(PluginInstallCoordinator.class);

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

	private final PluginManager pluginManager;
	private final HostEnvironment hostEnvironment;
	private final PluginDescriptorReader descriptorReader;
	private final Pf4jLifecycleAdapter lifecycle;
	private final Map<String, InstalledJar> installedJars = new HashMap<>();
	private final Object installLock = new Object();

	PluginInstallCoordinator(PluginManager pluginManager, HostEnvironment hostEnvironment,
			PluginDescriptorReader descriptorReader, Pf4jLifecycleAdapter lifecycle) {
		this.pluginManager = pluginManager;
		this.hostEnvironment = hostEnvironment;
		this.descriptorReader = descriptorReader;
		this.lifecycle = lifecycle;
	}

	@Override
	public PluginInspection inspect(Path jarPath) {
		synchronized (installLock) {
			return descriptorReader.inspect(jarPath);
		}
	}

	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		PluginInstallOptions effective = options == null ? PluginInstallOptions.defaults() : options;
		synchronized (installLock) {
			return doInstall(jarPath, effective);
		}
	}

	public String installBundle(String directoryPath, boolean started) {
		if (directoryPath == null || directoryPath.isBlank()) {
			throw new IllegalArgumentException("Caminho do plugin não informado.");
		}
		PluginInstallResult result = install(Path.of(directoryPath),
				PluginInstallOptions.defaults().withStart(started));
		if (!result.success()) {
			throw new IllegalStateException("Falha ao instalar plugin " + directoryPath + " ["
					+ result.errorCode() + "]: " + result.message(), result.cause());
		}
		return result.pluginId();
	}

	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		synchronized (installLock) {
			return doUninstall(pluginId);
		}
	}

	private PluginInstallResult doInstall(Path jarPath, PluginInstallOptions options) {
		Path normalizedPath = normalizePath(jarPath);
		PluginInspection inspection = descriptorReader.inspect(jarPath);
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
				throw new PluginRuntimeException(wrapper.getFailedException(),
						"Falha ao carregar o plugin '%s'.", pluginId);
			}
			if (!pluginId.equals(loadedId)) {
				throw new PluginRuntimeException("Id do plugin carregado ('%s') difere do descritor ('%s').",
						loadedId, pluginId);
			}

			boolean shouldStart = options.start() && !lifecycle.isPluginDisabled(pluginId);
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
				lifecycle.loadPluginExtensions(pluginId, wrapper, true);
			} else {
				failureCode = PluginInstallErrorCode.LOAD_FAILED;
				lifecycle.loadPluginExtensions(pluginId, wrapper, false);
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
		if (!options.start() || lifecycle.isPluginDisabled(pluginId)
				|| existing.getPluginState() == PluginState.STARTED) {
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
			lifecycle.loadPluginExtensions(pluginId, wrapper, true);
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
				lifecycle.fireStop(pluginId);
			}
			lifecycle.fireDispose(pluginId);
			lifecycle.unloadExtensions(pluginId, true);
			pluginManager.deletePlugin(pluginId);
			if (pluginManager.getPlugin(pluginId) != null) {
				pluginManager.unloadPlugin(pluginId);
			}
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
			lifecycle.fireStop(pluginId);
		}
		lifecycle.fireDispose(pluginId);
		lifecycle.unloadExtensions(pluginId, true);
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
				lifecycle.loadPluginExtensions(loadedId, wrapper, true);
			} else {
				lifecycle.loadPluginExtensions(loadedId, wrapper, false);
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
			boolean hadExtensions = lifecycle.hasLoadedExtensions(pluginId);
			if (wrapper != null && wrapper.getPluginState() == PluginState.STARTED) {
				try {
					pluginManager.stopPlugin(pluginId);
				} catch (Throwable e) {
					log.warn("Falha ao parar o plugin {} durante rollback", pluginId, e);
				}
			}
			if (hadExtensions) {
				lifecycle.fireStop(pluginId);
				lifecycle.fireDispose(pluginId);
				lifecycle.unloadExtensions(pluginId, true);
			} else {
				lifecycle.unloadExtensions(pluginId, false);
			}
			if (wrapper != null && pluginManager.getPlugin(pluginId) != null) {
				try {
					pluginManager.unloadPlugin(pluginId);
				} catch (Throwable e) {
					log.warn("Falha ao descarregar o plugin {} durante rollback", pluginId, e);
				}
			}
		} finally {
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
}
