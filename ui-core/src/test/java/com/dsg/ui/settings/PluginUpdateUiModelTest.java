package com.dsg.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.updates.PluginRelease;
import com.dsg.nexusmod.updates.PluginUpdateStatus;

class PluginUpdateUiModelTest {

	private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

	private static PluginUpdateStatus status(boolean updateAvailable, String installed, String latest,
			List<String> rollbackVersions, String error) {
		PluginRelease release = updateAvailable
				? new PluginRelease("plugin-demo", latest, "0.0.1", "https://example.github.io/plugin-demo/",
						"https://example.github.io/plugin-demo/releases/plugin-demo-" + latest + ".jar",
						"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", 1024L, "Notas", NOW)
				: null;
		return new PluginUpdateStatus("plugin-demo", installed, latest, updateAvailable,
				!rollbackVersions.isEmpty(), rollbackVersions, release, NOW, error);
	}

	@Test
	void statusComAtualizacaoExibeBadgeEBotaoHabilitado() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(true, "1.0.0", "2.0.0", List.of(), null));

		assertTrue(model.updateAvailable());
		assertTrue(model.hasBadge());
		assertEquals("Nova versão 2.0.0 disponível", model.badgeText());
		assertTrue(model.isUpdateButtonEnabled());
		assertEquals("Atualizar", model.updateButtonText());
		assertEquals("1.0.0", model.currentVersionText());
		assertEquals("2.0.0", model.latestVersionText());
		assertEquals("Versão atual: 1.0.0 | Última versão: 2.0.0", model.versionSummaryText());
		assertFalse(model.hasError());
		assertNull(model.errorText());
	}

	@Test
	void statusSemAtualizacaoNaoExibeBadgeEBotaoDesabilitado() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(false, "2.0.0", "2.0.0", List.of(), null));

		assertFalse(model.updateAvailable());
		assertFalse(model.hasBadge());
		assertNull(model.badgeText());
		assertFalse(model.isUpdateButtonEnabled());
		assertEquals("Atualizar", model.updateButtonText());
		assertEquals("2.0.0", model.currentVersionText());
		assertEquals("2.0.0", model.latestVersionText());
	}

	@Test
	void statusNuloNaoQuebraEMantemRollbackVazio() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(null);

		assertFalse(model.updateAvailable());
		assertFalse(model.hasBadge());
		assertNull(model.badgeText());
		assertFalse(model.isUpdateButtonEnabled());
		assertEquals("—", model.currentVersionText());
		assertEquals("—", model.latestVersionText());
		assertFalse(model.hasError());
		assertTrue(model.rollbackVersions().isEmpty());
		assertFalse(model.canRollback());
	}

	@Test
	void duranteVerificacaoBotaoFicaDesabilitado() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(true, "1.0.0", "2.0.0", List.of(), null), true, false, false);

		assertTrue(model.isChecking());
		assertTrue(model.updateAvailable());
		assertFalse(model.isUpdateButtonEnabled());
		assertEquals("Atualizar", model.updateButtonText());
	}

	@Test
	void duranteAtualizacaoBotaoFicaDesabilitadoComTextoDeProgresso() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(true, "1.0.0", "2.0.0", List.of(), null), false, true, false);

		assertTrue(model.isUpdating());
		assertTrue(model.isOperationInProgress());
		assertFalse(model.isUpdateButtonEnabled());
		assertEquals("Atualizando...", model.updateButtonText());
	}

	@Test
	void duranteRollbackBotaoFicaDesabilitado() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(true, "1.0.0", "2.0.0", List.of("0.9.0"), null), false, false, true);

		assertTrue(model.isRollbacking());
		assertFalse(model.isUpdateButtonEnabled());
		assertEquals("Revertendo...", model.updateButtonText());
		assertFalse(model.canRollback());
	}

	@Test
	void erroDoStatusEhExposto() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(false, "1.0.0", "1.0.0", List.of(), "Catálogo indisponível"));

		assertTrue(model.hasError());
		assertEquals("Catálogo indisponível", model.errorText());
	}

	@Test
	void expoeVersoesDeRollbackElegiveis() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(false, "2.0.0", "2.0.0", List.of("1.1.0", "1.0.0"), null));

		assertEquals(List.of("1.1.0", "1.0.0"), model.rollbackVersions());
		assertTrue(model.canRollback());
		assertTrue(model.hasRollbackCandidates());
		assertTrue(model.isVersionSelectorVisible());
	}

	@Test
	void semBackupNaoExibeControlesDeRollback() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(false, "1.0.0", "1.0.0", List.of(), null));

		assertFalse(model.hasRollbackCandidates());
		assertFalse(model.canRollback());
		assertFalse(model.isRollbackButtonEnabled());
		assertFalse(model.isVersionSelectorVisible());
		assertNull(model.singleRollbackVersion());
		assertNull(model.rollbackButtonText());
		assertNull(model.rollbackButtonText("1.0.0"));
	}

	@Test
	void candidatoUnicoExibeBotaoVoltarParaVersao() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(false, "2.0.0", "2.0.0", List.of("1.0.0"), null));

		assertTrue(model.hasRollbackCandidates());
		assertTrue(model.canRollback());
		assertTrue(model.isRollbackButtonEnabled());
		assertFalse(model.hasMultipleRollbackVersions());
		assertFalse(model.isVersionSelectorVisible());
		assertEquals("1.0.0", model.singleRollbackVersion());
		assertEquals("Voltar para 1.0.0", model.rollbackButtonText());
		assertEquals("Voltar para 1.0.0", model.rollbackButtonText("1.0.0"));
	}

	@Test
	void multiplosCandidatosSaoOrdenadosDecrescentesERotuloRefleteSelecao() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(false, "2.1.0", "2.1.0", List.of("1.0.0", "2.0.0", "1.5.0"), null));

		assertEquals(List.of("2.0.0", "1.5.0", "1.0.0"), model.rollbackVersions());
		assertTrue(model.hasRollbackCandidates());
		assertTrue(model.isVersionSelectorVisible());
		assertNull(model.singleRollbackVersion());
		assertEquals("Voltar", model.rollbackButtonText());
		assertEquals("Voltar para 1.5.0", model.rollbackButtonText("1.5.0"));
		assertEquals("Voltar", model.rollbackButtonText(" "));
	}

	@Test
	void operacaoEmOutroPluginDesabilitaRollback() {
		PluginUpdateUiModel duranteAtualizacaoAlheia = new PluginUpdateUiModel(
				status(false, "2.0.0", "2.0.0", List.of("1.0.0"), null), false, false, false, true);
		assertTrue(duranteAtualizacaoAlheia.hasRollbackCandidates());
		assertTrue(duranteAtualizacaoAlheia.isAnyOperationInProgress());
		assertFalse(duranteAtualizacaoAlheia.canRollback());
		assertFalse(duranteAtualizacaoAlheia.isRollbackButtonEnabled());

		PluginUpdateUiModel duranteRollbackProprio = new PluginUpdateUiModel(
				status(false, "2.0.0", "2.0.0", List.of("1.0.0"), null), false, false, true);
		assertTrue(duranteRollbackProprio.hasRollbackCandidates());
		assertFalse(duranteRollbackProprio.canRollback());
		assertFalse(duranteRollbackProprio.isRollbackButtonEnabled());

		PluginUpdateUiModel duranteVerificacao = new PluginUpdateUiModel(
				status(false, "2.0.0", "2.0.0", List.of("1.0.0"), null), true, false, false);
		assertFalse(duranteVerificacao.canRollback());
		assertFalse(duranteVerificacao.isRollbackButtonEnabled());
	}

	@Test
	void posRollbackComUpdateDisponivelExibeAtualizacaoERollbackReversivel() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(true, "1.0.0", "1.0.1", List.of("1.0.1"), null));

		assertTrue(model.updateAvailable());
		assertTrue(model.hasBadge());
		assertEquals("Nova versão 1.0.1 disponível", model.badgeText());
		assertTrue(model.isUpdateButtonEnabled());
		assertEquals("1.0.0", model.currentVersionText());
		assertTrue(model.hasRollbackCandidates());
		assertTrue(model.canRollback());
		assertTrue(model.isRollbackButtonEnabled());
		assertEquals("Voltar para 1.0.1", model.rollbackButtonText());
	}
}
