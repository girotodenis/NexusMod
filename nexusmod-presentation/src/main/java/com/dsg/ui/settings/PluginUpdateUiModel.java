package com.dsg.ui.settings;

import java.util.List;
import java.util.Optional;

import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.nexusmod.updates.PluginVersion;

/**
 * Modelo puro (sem Swing) que deriva textos e estados da UI de atualização de
 * plugins.
 *
 * <p>Combina um {@link PluginUpdateStatus} (versões instalada e última, erro,
 * disponibilidade de atualização e candidatos de rollback) com o estado de
 * operações em andamento (verificação, atualização, rollback) para responder
 * perguntas de renderização: visibilidade de badge, habilitação de botões,
 * textos de botão, resumo de versões e seleção de versão de rollback. É usado
 * por {@link PluginsSettingsSection} ao construir cada linha de plugin.</p>
 *
 * <p>Por ser imutável e livre de Swing, pode ser instanciado e testado em
 * qualquer thread, inclusive fora da EDT. Versões em branco são normalizadas
 * para ausência de valor ({@code null}) e os candidatos de rollback são
 * ordenados do mais recente para o mais antigo usando {@link PluginVersion}
 * quando o texto for SemVer válido, com comparação textual como fallback.</p>
 */
public final class PluginUpdateUiModel {

	/** Rótulo padrão do botão de atualização. */
	public static final String UPDATE_BUTTON_TEXT = "Atualizar";
	/** Rótulo do botão enquanto uma atualização está em andamento. */
	public static final String UPDATING_BUTTON_TEXT = "Atualizando...";
	/** Rótulo do botão enquanto um rollback está em andamento. */
	public static final String ROLLBACKING_BUTTON_TEXT = "Revertendo...";
	/** Rótulo genérico do botão de rollback quando há várias versões. */
	public static final String ROLLBACK_BUTTON_TEXT = "Voltar";
	/** Prefixo do rótulo de rollback quando há uma versão específica selecionada. */
	public static final String ROLLBACK_TO_PREFIX = "Voltar para ";

	/** Status de atualização do plugin; pode ser {@code null}. */
	private final PluginUpdateStatus status;
	/** Indica verificação de atualizações em andamento. */
	private final boolean checking;
	/** Indica atualização deste plugin em andamento. */
	private final boolean updating;
	/** Indica rollback deste plugin em andamento. */
	private final boolean rollbacking;
	/** Indica qualquer operação global em andamento, mesmo de outro plugin. */
	private final boolean anyOperationInProgress;
	/** Candidatos de rollback normalizados, únicos e em ordem decrescente de versão. */
	private final List<String> rollbackVersions;

	/**
	 * Cria o modelo sem nenhuma operação em andamento.
	 *
	 * @param status status do plugin; pode ser {@code null}
	 */
	public PluginUpdateUiModel(PluginUpdateStatus status) {
		this(status, false, false, false);
	}

	/**
	 * Cria o modelo indicando quais operações estão em andamento; o estado
	 * "qualquer operação" é derivado da união dos três sinalizadores.
	 *
	 * @param status status do plugin; pode ser {@code null}
	 * @param checking {@code true} se há verificação em andamento
	 * @param updating {@code true} se este plugin está sendo atualizado
	 * @param rollbacking {@code true} se este plugin está em rollback
	 */
	public PluginUpdateUiModel(PluginUpdateStatus status, boolean checking, boolean updating, boolean rollbacking) {
		this(status, checking, updating, rollbacking, checking || updating || rollbacking);
	}

	/**
	 * Cria o modelo com o estado completo de operações.
	 *
	 * <p>O estado "qualquer operação" é forçado para {@code true} se qualquer um
	 * dos sinalizadores específicos também for {@code true}.</p>
	 *
	 * @param status status do plugin; pode ser {@code null}
	 * @param checking {@code true} se há verificação em andamento
	 * @param updating {@code true} se este plugin está sendo atualizado
	 * @param rollbacking {@code true} se este plugin está em rollback
	 * @param anyOperationInProgress {@code true} se há qualquer operação global
	 */
	public PluginUpdateUiModel(PluginUpdateStatus status, boolean checking, boolean updating, boolean rollbacking,
			boolean anyOperationInProgress) {
		this.status = status;
		this.checking = checking;
		this.updating = updating;
		this.rollbacking = rollbacking;
		this.anyOperationInProgress = anyOperationInProgress || checking || updating || rollbacking;
		this.rollbackVersions = sortedRollbackVersions(status);
	}

	/**
	 * Devolve o status de atualização embutido no modelo.
	 *
	 * @return status original, possivelmente {@code null}
	 */
	public PluginUpdateStatus status() {
		return status;
	}

	/**
	 * Indica se há verificação de atualizações em andamento.
	 *
	 * @return estado de verificação
	 */
	public boolean isChecking() {
		return checking;
	}

	/**
	 * Indica se este plugin está sendo atualizado.
	 *
	 * @return estado de atualização
	 */
	public boolean isUpdating() {
		return updating;
	}

	/**
	 * Indica se este plugin está em rollback.
	 *
	 * @return estado de rollback
	 */
	public boolean isRollbacking() {
		return rollbacking;
	}

	/**
	 * Indica se alguma das três operações específicas está em andamento.
	 *
	 * @return {@code true} se verificação, atualização ou rollback estiver ativo
	 */
	public boolean isOperationInProgress() {
		return checking || updating || rollbacking;
	}

	/**
	 * Indica se qualquer operação global está em andamento.
	 *
	 * @return estado global de operação
	 */
	public boolean isAnyOperationInProgress() {
		return anyOperationInProgress;
	}

	/**
	 * Informa se o status indica uma atualização disponível.
	 *
	 * @return {@code true} quando há status e {@code status.updateAvailable()}
	 */
	public boolean updateAvailable() {
		return status != null && status.updateAvailable();
	}

	/**
	 * Indica se a badge de nova versão deve ser exibida.
	 *
	 * @return {@code true} quando há atualização disponível
	 */
	public boolean hasBadge() {
		return updateAvailable();
	}

	/**
	 * Monta o texto da badge de atualização.
	 *
	 * @return {@code null} sem atualização; {@code "Nova versão disponível"} sem
	 *         versão conhecida; ou {@code "Nova versão <versão> disponível"}
	 */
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

	/**
	 * Indica se o botão de atualizar deve estar habilitado.
	 *
	 * @return {@code true} quando há atualização e nenhuma operação específica
	 *         está em andamento
	 */
	public boolean isUpdateButtonEnabled() {
		return updateAvailable() && !isOperationInProgress();
	}

	/**
	 * Devolve o rótulo atual do botão de atualização.
	 *
	 * @return {@code "Atualizando..."} durante atualização,
	 *         {@code "Revertendo..."} durante rollback ou {@code "Atualizar"}
	 */
	public String updateButtonText() {
		if (updating) {
			return UPDATING_BUTTON_TEXT;
		}
		if (rollbacking) {
			return ROLLBACKING_BUTTON_TEXT;
		}
		return UPDATE_BUTTON_TEXT;
	}

	/**
	 * Devolve a versão instalada normalizada.
	 *
	 * @return versão instalada ou {@code null} quando ausente/em branco
	 */
	public String currentVersion() {
		return status == null ? null : currentOrNull(status.installedVersion());
	}

	/**
	 * Devolve a última versão disponível normalizada.
	 *
	 * @return última versão ou {@code null} quando ausente/em branco
	 */
	public String latestVersion() {
		return status == null ? null : currentOrNull(status.latestVersion());
	}

	/**
	 * Devolve a versão instalada para exibição.
	 *
	 * @return versão instalada ou {@code "—"} quando ausente
	 */
	public String currentVersionText() {
		String version = currentVersion();
		return version == null ? "—" : version;
	}

	/**
	 * Devolve a última versão para exibição.
	 *
	 * @return última versão ou {@code "—"} quando ausente
	 */
	public String latestVersionText() {
		String version = latestVersion();
		return version == null ? "—" : version;
	}

	/**
	 * Monta o resumo "Versão atual | Última versão" usado em tooltips.
	 *
	 * @return texto de resumo das versões
	 */
	public String versionSummaryText() {
		return "Versão atual: " + currentVersionText() + " | Última versão: " + latestVersionText();
	}

	/**
	 * Devolve a mensagem de erro registrada no status, normalizada.
	 *
	 * @return mensagem de erro ou {@code null} quando ausente/em branco
	 */
	public String errorText() {
		return status == null ? null : currentOrNull(status.error());
	}

	/**
	 * Indica se há mensagem de erro a exibir.
	 *
	 * @return {@code true} quando {@link #errorText()} não é {@code null}
	 */
	public boolean hasError() {
		return errorText() != null;
	}

	/**
	 * Devolve as versões candidatas a rollback, em ordem decrescente.
	 *
	 * @return lista imutável e não nula de versões de rollback
	 */
	public List<String> rollbackVersions() {
		return rollbackVersions;
	}

	/**
	 * Indica se existem versões de rollback válidas segundo o status.
	 *
	 * @return {@code true} quando o status permite rollback e há candidatos
	 */
	public boolean hasRollbackCandidates() {
		return status != null && status.canRollback() && !rollbackVersions.isEmpty();
	}

	/**
	 * Indica se o rollback pode ser iniciado agora.
	 *
	 * @return {@code true} com candidatos e sem operação global em andamento
	 */
	public boolean canRollback() {
		return hasRollbackCandidates() && !anyOperationInProgress;
	}

	/**
	 * Indica se o botão de rollback deve estar habilitado.
	 *
	 * @return mesmo valor de {@link #canRollback()}
	 */
	public boolean isRollbackButtonEnabled() {
		return canRollback();
	}

	/**
	 * Indica se há mais de uma versão candidata a rollback.
	 *
	 * @return {@code true} quando a lista tem mais de um elemento
	 */
	public boolean hasMultipleRollbackVersions() {
		return rollbackVersions.size() > 1;
	}

	/**
	 * Indica se o seletor de versão de rollback deve ser exibido.
	 *
	 * @return {@code true} quando há candidatos e mais de uma versão
	 */
	public boolean isVersionSelectorVisible() {
		return hasRollbackCandidates() && hasMultipleRollbackVersions();
	}

	/**
	 * Devolve a única versão candidata, quando existir exatamente uma.
	 *
	 * @return a versão candidata única ou {@code null} se houver zero ou várias
	 */
	public String singleRollbackVersion() {
		return hasRollbackCandidates() && rollbackVersions.size() == 1 ? rollbackVersions.get(0) : null;
	}

	/**
	 * Devolve o texto padrão do botão de rollback.
	 *
	 * @return {@code null} sem candidatos; {@code "Voltar para <versão>"} com uma
	 *         única versão; ou {@code "Voltar"} com várias
	 */
	public String rollbackButtonText() {
		if (!hasRollbackCandidates()) {
			return null;
		}
		if (rollbackVersions.size() == 1) {
			return ROLLBACK_TO_PREFIX + rollbackVersions.get(0);
		}
		return ROLLBACK_BUTTON_TEXT;
	}

	/**
	 * Devolve o texto do botão de rollback considerando a versão selecionada.
	 *
	 * @param selectedVersion versão escolhida no seletor, possivelmente nula
	 * @return {@code "Voltar para <versão>"} quando há candidatos e seleção
	 *         válida; caso contrário, o texto padrão de
	 *         {@link #rollbackButtonText()}
	 */
	public String rollbackButtonText(String selectedVersion) {
		String selected = currentOrNull(selectedVersion);
		if (selected != null && hasRollbackCandidates()) {
			return ROLLBACK_TO_PREFIX + selected;
		}
		return rollbackButtonText();
	}

	/**
	 * Normaliza, deduplica e ordena os candidatos de rollback do status.
	 *
	 * @param status status consultado; pode ser {@code null}
	 * @return lista imutável ordenada do mais recente para o mais antigo; vazia
	 *         quando o status é nulo
	 */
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

	/**
	 * Compara duas versões textuais em ordem decrescente.
	 *
	 * <p>Usa {@link PluginVersion} quando ambas são SemVer válidas; versões
	 * parseáveis vêm antes das não parseáveis e, entre não parseáveis, usa
	 * comparação de strings invertida.</p>
	 *
	 * @param left primeira versão
	 * @param right segunda versão
	 * @return valor negativo se {@code left} for mais recente, positivo se
	 *         {@code right} for mais recente, ou zero se equivalentes
	 */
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

	/**
	 * Apara espaços e converte texto vazio em {@code null}.
	 *
	 * @param value texto de entrada, possivelmente nulo
	 * @return texto normalizado ou {@code null}
	 */
	private static String currentOrNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}
