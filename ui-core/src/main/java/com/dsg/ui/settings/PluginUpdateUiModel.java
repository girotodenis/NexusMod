package com.dsg.ui.settings;

import java.util.List;

import com.dsg.nexusmod.updates.PluginUpdateStatus;

/**
 * Modelo puro (sem Swing) que deriva textos e estados da UI de atualização de
 * plugins a partir do status do plugin e do estado de operação atual.
 */
public final class PluginUpdateUiModel {

	public static final String UPDATE_BUTTON_TEXT = "Atualizar";
	public static final String UPDATING_BUTTON_TEXT = "Atualizando...";
	public static final String ROLLBACKING_BUTTON_TEXT = "Revertendo...";

	private final PluginUpdateStatus status;
	private final boolean checking;
	private final boolean updating;
	private final boolean rollbacking;

	public PluginUpdateUiModel(PluginUpdateStatus status) {
		this(status, false, false, false);
	}

	public PluginUpdateUiModel(PluginUpdateStatus status, boolean checking, boolean updating, boolean rollbacking) {
		this.status = status;
		this.checking = checking;
		this.updating = updating;
		this.rollbacking = rollbacking;
	}

	public PluginUpdateStatus status() {
		return status;
	}

	public boolean isChecking() {
		return checking;
	}

	public boolean isUpdating() {
		return updating;
	}

	public boolean isRollbacking() {
		return rollbacking;
	}

	public boolean isOperationInProgress() {
		return checking || updating || rollbacking;
	}

	public boolean updateAvailable() {
		return status != null && status.updateAvailable();
	}

	public boolean hasBadge() {
		return updateAvailable();
	}

	public String badgeText() {
		if (!updateAvailable()) {
			return null;
		}
		String latest = currentOrNull(status.latestVersion());
		if (latest == null) {
			return "Nova versão disponível";
		}
		return "Nova versão " + latest + " disponível";
	}

	public boolean isUpdateButtonEnabled() {
		return updateAvailable() && !isOperationInProgress();
	}

	public String updateButtonText() {
		if (updating) {
			return UPDATING_BUTTON_TEXT;
		}
		if (rollbacking) {
			return ROLLBACKING_BUTTON_TEXT;
		}
		return UPDATE_BUTTON_TEXT;
	}

	public String currentVersion() {
		return status == null ? null : currentOrNull(status.installedVersion());
	}

	public String latestVersion() {
		return status == null ? null : currentOrNull(status.latestVersion());
	}

	public String currentVersionText() {
		String version = currentVersion();
		return version == null ? "—" : version;
	}

	public String latestVersionText() {
		String version = latestVersion();
		return version == null ? "—" : version;
	}

	public String versionSummaryText() {
		return "Versão atual: " + currentVersionText() + " | Última versão: " + latestVersionText();
	}

	public String errorText() {
		return status == null ? null : currentOrNull(status.error());
	}

	public boolean hasError() {
		return errorText() != null;
	}

	public List<String> rollbackVersions() {
		return status == null ? List.of() : status.rollbackVersions();
	}

	public boolean canRollback() {
		return status != null && status.canRollback() && !isOperationInProgress();
	}

	private static String currentOrNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}
