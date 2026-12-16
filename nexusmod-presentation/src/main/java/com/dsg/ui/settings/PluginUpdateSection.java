package com.dsg.ui.settings;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.TaskNotificationType;
import com.dsg.nexusmod.updates.DownloadProgress;
import com.dsg.nexusmod.updates.PluginUpdateException;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.ui.AppController;

/**
 * Use-case de atualização de plugins da tela de configurações: listener de
 * status, notificações, checagem de catálogo e estado das operações.
 */
public class PluginUpdateSection {

	private static final Logger log = LoggerFactory.getLogger(PluginUpdateSection.class);

	private final AppController root;
	private final PluginManagementUseCase osgiService;
	private final SettingsService settingsService;
	private final PluginUpdateService pluginUpdateService;
	private final PluginUpdateNotificationTracker notificationTracker;
	private Consumer<PluginUpdateStatus> updateStatusListener;
	private Runnable onStatusChanged = () -> {
	};
	private boolean updateListenerRegistered;

	final AtomicBoolean checkingUpdates = new AtomicBoolean(false);
	final AtomicReference<String> updatingPluginId = new AtomicReference<>();
	final AtomicReference<String> installingPluginId = new AtomicReference<>();
	final AtomicReference<String> rollbackingPluginId = new AtomicReference<>();

	PluginUpdateSection(AppController root, PluginManagementUseCase osgiService, SettingsService settingsService,
			PluginUpdateService pluginUpdateService) {
		this.root = root;
		this.osgiService = osgiService;
		this.settingsService = settingsService;
		this.pluginUpdateService = pluginUpdateService;
		this.notificationTracker = new PluginUpdateNotificationTracker(settingsService);
		this.updateStatusListener = status -> {
			try {
				SwingUtilities.invokeLater(() -> {
					try {
						if (!updateListenerRegistered) {
							return;
						}
						notifyAvailableUpdate(status);
						onStatusChanged.run();
					} catch (RuntimeException ex) {
						log.warn("Erro ao atualizar a lista de plugins após notificação", ex);
					}
				});
			} catch (RuntimeException ex) {
				log.warn("Erro ao agendar atualização da lista de plugins", ex);
			}
		};
	}

	void setOnStatusChanged(Runnable onStatusChanged) {
		this.onStatusChanged = onStatusChanged != null ? onStatusChanged : () -> {
		};
	}

	PluginUpdateService service() {
		return pluginUpdateService;
	}

	boolean hasService() {
		return pluginUpdateService != null;
	}

	PluginManagementUseCase osgiService() {
		return osgiService;
	}

	SettingsService settingsService() {
		return settingsService;
	}

	AppController root() {
		return root;
	}

	void activate() {
		attachUpdateListener();
		requestCatalogCheck();
	}

	void attachUpdateListener() {
		if (pluginUpdateService == null || updateListenerRegistered) {
			return;
		}
		try {
			pluginUpdateService.addListener(updateStatusListener);
			updateListenerRegistered = true;
		} catch (RuntimeException ex) {
			log.warn("Não foi possível registrar o listener de atualizações de plugins", ex);
		}
	}

	void deactivate() {
		detachUpdateListener();
	}

	private void detachUpdateListener() {
		if (pluginUpdateService == null || !updateListenerRegistered) {
			return;
		}
		try {
			pluginUpdateService.removeListener(updateStatusListener);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível remover o listener de atualizações de plugins", ex);
		} finally {
			updateListenerRegistered = false;
		}
	}

	boolean isUpdateListenerRegistered() {
		return updateListenerRegistered;
	}

	void requestCatalogCheck() {
		if (pluginUpdateService == null) {
			return;
		}
		try {
			pluginUpdateService.checkForUpdates(false);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível solicitar a atualização do catálogo de plugins", ex);
		}
	}

	boolean anyOperationInProgress() {
		return checkingUpdates.get() || updatingPluginId.get() != null || installingPluginId.get() != null
				|| rollbackingPluginId.get() != null;
	}

	void applyProgress(JProgressBar progressBar, DownloadProgress progress) {
		if (progress == null) {
			return;
		}
		double percent = progress.percent();
		if (Double.isNaN(percent) || percent < 0) {
			percent = 0;
		}
		if (percent > 100) {
			percent = 100;
		}
		int value = (int) Math.round(percent);
		progressBar.setIndeterminate(false);
		progressBar.setValue(value);
		progressBar.setString(value + "%");
	}

	PluginUpdateStatus readStatus(String pluginId) {
		if (pluginUpdateService == null || pluginId == null) {
			return null;
		}
		try {
			return pluginUpdateService.statusOf(pluginId);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível ler o status de atualização do plugin {}", pluginId, ex);
			return null;
		}
	}

	void notifyInfo(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.INFO);
		}
	}

	void notifySuccess(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.SUCCESS);
		}
	}

	void notifyWarning(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.WARN);
		}
	}

	void notifyError(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.ERROR);
		}
	}

	private void notifyAvailableUpdate(PluginUpdateStatus status) {
		if (status == null || !status.updateAvailable()) {
			return;
		}
		String pluginId = status.pluginId();
		String latestVersion = status.latestVersion();
		if (pluginId == null || pluginId.isBlank() || latestVersion == null || latestVersion.isBlank()) {
			return;
		}
		String version = latestVersion.trim();
		try {
			if (!notificationTracker.shouldNotify(pluginId, version)) {
				return;
			}
		} catch (RuntimeException ex) {
			log.warn("Não foi possível verificar a notificação da versão {} do plugin {}", version, pluginId, ex);
			return;
		}
		notificationTracker.markNotified(pluginId, version);
		notifyInfo("Nova versão " + version + " do plugin " + pluginId + " disponível");
	}

	JFrame parentFrame() {
		return root == null ? null : root.getFrame();
	}

	void showErrorDialog(String title, String message) {
		JOptionPane.showMessageDialog(parentFrame(), message, title, JOptionPane.ERROR_MESSAGE);
	}

	static Throwable unwrap(Throwable error) {
		Throwable current = error;
		while ((current instanceof CompletionException || current instanceof ExecutionException)
				&& current.getCause() != null && current.getCause() != current) {
			current = current.getCause();
		}
		return current;
	}

	static String formatErrorMessage(Throwable error) {
		Throwable cause = unwrap(error);
		if (cause == null) {
			return "Erro desconhecido";
		}
		String message = cause.getMessage();
		if (cause instanceof PluginUpdateException updateException) {
			String code = updateException.getErrorCode() == null ? null : updateException.getErrorCode().name();
			if (message == null || message.isBlank()) {
				message = code == null ? "Erro ao atualizar plugin" : code;
			} else if (code != null && !message.contains(code)) {
				message = message + " (" + code + ")";
			}
			return message;
		}
		if (message == null || message.isBlank()) {
			return cause.toString();
		}
		return message;
	}

	String resolveInstalledVersion(String pluginId, String fallback) {
		PluginUpdateStatus current = readStatus(pluginId);
		if (current != null && current.installedVersion() != null && !current.installedVersion().isBlank()) {
			return current.installedVersion();
		}
		return fallback == null || fallback.isBlank() || "—".equals(fallback) ? "versão atual" : fallback;
	}
}
