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

/**
 * Testes de unidade do {@link PluginUpdateUiModel}.
 * <p>
 * Valida a tradução de um {@link PluginUpdateStatus} em estado de interface:
 * badge de nova versão, textos e habilitação dos botões, indicadores de
 * operação em andamento (verificação, atualização, rollback), exposição de
 * erros e regras de exibição dos controles de rollback.
 */
class PluginUpdateUiModelTest {

	/** Instante fixo usado como referência na montagem dos status de teste. */
	private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

	/**
	 * Cria um {@link PluginUpdateStatus} de teste a partir dos parâmetros.
	 * <p>
	 * Quando há atualização disponível, monta também um {@link PluginRelease}
	 * correspondente com URLs fictícias e hash fixo.
	 * @param updateAvailable se existe nova versão disponível
	 * @param installed versão instalada atualmente
	 * @param latest última versão conhecida
	 * @param rollbackVersions versões elegíveis para rollback
	 * @param error mensagem de erro, ou {@code null}
	 * @return status montado para os testes
	 */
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

	/**
	 * Verifica a apresentação de status com atualização disponível.
	 * <p>
	 * Cenário: versão instalada 1.0.0 e última 2.0.0. Resultado esperado: badge
	 * ativo com texto {@code "Nova versão 2.0.0 disponível"}, botão de atualização
	 * habilitado com texto {@code "Atualizar"}, resumo de versões correto e
	 * nenhum erro.
	 */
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

	/**
	 * Verifica a apresentação de status sem atualização disponível.
	 * <p>
	 * Cenário: versão instalada igual à última (2.0.0). Resultado esperado: sem
	 * badge ({@code hasBadge() == false} e {@code badgeText() == null}), botão de
	 * atualização desabilitado, mantendo os textos das versões.
	 */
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

	/**
	 * Verifica que um status nulo não quebra o modelo.
	 * <p>
	 * Cenário: modelo construído com {@code null}. Resultado esperado: sem
	 * atualização, sem badge, botão desabilitado, versões exibidas como
	 * {@code "—"}, sem erro, sem versões de rollback e rollback indisponível.
	 */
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

	/**
	 * Verifica o estado durante a verificação de atualizações.
	 * <p>
	 * Cenário: modelo com atualização disponível e flag de verificação ativa.
	 * Resultado esperado: {@code isChecking()} verdadeiro, o botão fica
	 * desabilitado e mantém o texto {@code "Atualizar"}.
	 */
	@Test
	void duranteVerificacaoBotaoFicaDesabilitado() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(true, "1.0.0", "2.0.0", List.of(), null), true, false, false);

		assertTrue(model.isChecking());
		assertTrue(model.updateAvailable());
		assertFalse(model.isUpdateButtonEnabled());
		assertEquals("Atualizar", model.updateButtonText());
	}

	/**
	 * Verifica o estado durante a atualização em andamento.
	 * <p>
	 * Cenário: modelo com atualização disponível e flag de atualização ativa.
	 * Resultado esperado: {@code isUpdating()} e {@code isOperationInProgress()}
	 * verdadeiros, botão desabilitado e texto {@code "Atualizando..."}.
	 */
	@Test
	void duranteAtualizacaoBotaoFicaDesabilitadoComTextoDeProgresso() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(true, "1.0.0", "2.0.0", List.of(), null), false, true, false);

		assertTrue(model.isUpdating());
		assertTrue(model.isOperationInProgress());
		assertFalse(model.isUpdateButtonEnabled());
		assertEquals("Atualizando...", model.updateButtonText());
	}

	/**
	 * Verifica o estado durante o rollback em andamento.
	 * <p>
	 * Cenário: modelo com candidato de rollback e flag de rollback ativa.
	 * Resultado esperado: {@code isRollbacking()} verdadeiro, botão de atualização
	 * desabilitado com texto {@code "Revertendo..."} e rollback indisponível.
	 */
	@Test
	void duranteRollbackBotaoFicaDesabilitado() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(true, "1.0.0", "2.0.0", List.of("0.9.0"), null), false, false, true);

		assertTrue(model.isRollbacking());
		assertFalse(model.isUpdateButtonEnabled());
		assertEquals("Revertendo...", model.updateButtonText());
		assertFalse(model.canRollback());
	}

	/**
	 * Verifica a exposição de erro presente no status.
	 * <p>
	 * Cenário: status com mensagem {@code "Catálogo indisponível"}. Resultado
	 * esperado: {@code hasError()} verdadeiro e {@code errorText()} igual à
	 * mensagem.
	 */
	@Test
	void erroDoStatusEhExposto() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(false, "1.0.0", "1.0.0", List.of(), "Catálogo indisponível"));

		assertTrue(model.hasError());
		assertEquals("Catálogo indisponível", model.errorText());
	}

	/**
	 * Verifica a exposição de versões elegíveis para rollback.
	 * <p>
	 * Cenário: status com candidatos 1.1.0 e 1.0.0. Resultado esperado: lista
	 * mantida na ordem informada, rollback permitido, existência de candidatos e
	 * seletor de versão visível.
	 */
	@Test
	void expoeVersoesDeRollbackElegiveis() {
		PluginUpdateUiModel model = new PluginUpdateUiModel(
				status(false, "2.0.0", "2.0.0", List.of("1.1.0", "1.0.0"), null));

		assertEquals(List.of("1.1.0", "1.0.0"), model.rollbackVersions());
		assertTrue(model.canRollback());
		assertTrue(model.hasRollbackCandidates());
		assertTrue(model.isVersionSelectorVisible());
	}

	/**
	 * Verifica que não há controles de rollback sem backups disponíveis.
	 * <p>
	 * Cenário: status sem versões de rollback. Resultado esperado: sem candidatos,
	 * rollback desabilitado, seletor e botão de rollback invisíveis/indisponíveis
	 * e textos nulos.
	 */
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

	/**
	 * Verifica o comportamento com um único candidato de rollback.
	 * <p>
	 * Cenário: apenas a versão 1.0.0 elegível. Resultado esperado: botão de
	 * rollback habilitado, sem seletor de versão, versão única exposta e texto do
	 * botão {@code "Voltar para 1.0.0"}.
	 */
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

	/**
	 * Verifica a ordenação decrescente e o rótulo dinâmico com vários candidatos.
	 * <p>
	 * Cenário: candidatos 1.0.0, 2.0.0 e 1.5.0. Resultado esperado: lista ordenada
	 * como 2.0.0, 1.5.0, 1.0.0; seletor de versão visível; rótulo padrão
	 * {@code "Voltar"}; rótulo específico para 1.5.0; e rótulo padrão quando a
	 * seleção é em branco.
	 */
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

	/**
	 * Verifica que operações em andamento desabilitam o rollback.
	 * <p>
	 * Cenário: modelo com candidato de rollback em três situações: operação em
	 * outro plugin, rollback próprio em andamento e verificação em andamento.
	 * Resultado esperado: em todos os casos o rollback fica indisponível, mesmo
	 * havendo candidatos no primeiro caso.
	 */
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

	/**
	 * Verifica o estado após rollback com atualização disponível.
	 * <p>
	 * Cenário: instalado 1.0.0, última 1.0.1 e candidato de rollback 1.0.1.
	 * Resultado esperado: atualização e badge exibidos, botão de atualizar
	 * habilitado e rollback também habilitado com texto
	 * {@code "Voltar para 1.0.1"}.
	 */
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
