package com.dsg.ui.settings;

import java.util.List;
import java.util.Optional;

import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.nexusmod.updates.PluginVersion;

/**
 * Modelo puro (sem Swing) que deriva textos e estados da UI de atualização de
 * plugins a partir do status do plugin e do estado de operação atual.
 */
public final class PluginUpdateUiModel {

	public static final String UPDATE_BUTTON_TEXT = "Atualizar";
	public static final String UPDATING_BUTTON_TEXT = "Atualizando...";
	public static final String ROLLBACKING_BUTTON_TEXT = "Revertendo...";
	public static final String ROLLBACK_BUTTON_TEXT = "Voltar";
	public static final String ROLLBACK_TO_PREFIX = "Voltar para ";

	private final PluginUpdateStatus status;
	private final boolean checking;
	private final boolean updating;
	private final boolean rollbacking;
	private final boolean anyOperationInProgress;
	private final List<String> rollbackVersions;

	public PluginUpdateUiModel(PluginUpdateStatus status) {
		this(status, false, false, false);
	}

	public PluginUpdateUiModel(PluginUpdateStatus status, boolean checking, boolean updating, boolean rollbacking) {
		this(status, checking, updating, rollbacking, checking || updating || rollbacking);
	}

	public PluginUpdateUiModel(PluginUpdateStatus status, boolean checking, boolean updating, boolean rollbacking,
			boolean anyOperationInProgress) {
		this.status = status;
		this.checking = checking;
		this.updating = updating;
		this.rollbacking = rollbacking;
		this.anyOperationInProgress = anyOperationInProgress || checking || updating || rollbacking;
		this.rollbackVersions = sortedRollbackVersions(status);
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

	public boolean isAnyOperationInProgress() {
		return anyOperationInProgress;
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
		return rollbackVersions;
	}

	public boolean hasRollbackCandidates() {
		return status != null && status.canRollback() && !rollbackVersions.isEmpty();
	}

	public boolean canRollback() {
		return hasRollbackCandidates() && !anyOperationInProgress;
	}

	public boolean isRollbackButtonEnabled() {
		return canRollback();
	}

	public boolean hasMultipleRollbackVersions() {
		return rollbackVersions.size() > 1;
	}

	public boolean isVersionSelectorVisible() {
		return hasRollbackCandidates() && hasMultipleRollbackVersions();
	}

	public String singleRollbackVersion() {
		return hasRollbackCandidates() && rollbackVersions.size() == 1 ? rollbackVersions.get(0) : null;
	}

	public String rollbackButtonText() {
		if (!hasRollbackCandidates()) {
			return null;
		}
		if (rollbackVersions.size() == 1) {
			return ROLLBACK_TO_PREFIX + rollbackVersions.get(0);
		}
		return ROLLBACK_BUTTON_TEXT;
	}

	public String rollbackButtonText(String selectedVersion) {
		String selected = currentOrNull(selectedVersion);
		if (selected != null && hasRollbackCandidates()) {
			return ROLLBACK_TO_PREFIX + selected;
		}
		return rollbackButtonText();
	}

	private static List<String> sortedRollbackVersions(PluginUpdateStatus status) {
		if (status == null) {
			return List.of();
		}
		return status.rollbackVersions().stream()
				.map(PluginUpdateUiModel::currentOrNull)
				.filter(version -> version != null)
				.distinct()
				.sorted(PluginUpdateUiModel::compareVersionsDescending)
				.toList();
	}

	private static int compareVersionsDescending(String left, String right) {
		Optional<PluginVersion> leftVersion = PluginVersion.tryParse(left);
		Optional<PluginVersion> rightVersion = PluginVersion.tryParse(right);
		if (leftVersion.isPresent() && rightVersion.isPresent()) {
			return rightVersion.get().compareTo(leftVersion.get());
		}
		if (leftVersion.isPresent()) {
			return -1;
		}
		if (rightVersion.isPresent()) {
			return 1;
		}
		return right.compareTo(left);
	}

	private static String currentOrNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}
