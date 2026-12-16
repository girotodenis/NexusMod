package com.dsg.nexusmod.osgi;

import java.time.Duration;

/**
 * Opções de instalação de um plugin.
 *
 * @param start            inicia o plugin após o carregamento
 * @param timeout          tempo máximo para concluir as transições de ciclo de
 *                         vida da instalação
 * @param replaceExisting  substitui uma versão diferente já instalada
 * @param rollbackOnFailure restaura a versão anterior quando a instalação falha
 */
public record PluginInstallOptions(
		boolean start,
		Duration timeout,
		boolean replaceExisting,
		boolean rollbackOnFailure) {

	public PluginInstallOptions {
		if (timeout == null || timeout.isZero() || timeout.isNegative()) {
			throw new IllegalArgumentException("timeout deve ser maior que zero");
		}
	}

	public static PluginInstallOptions defaults() {
		return new PluginInstallOptions(true, Duration.ofSeconds(30), true, true);
	}

	public PluginInstallOptions withStart(boolean start) {
		return new PluginInstallOptions(start, timeout, replaceExisting, rollbackOnFailure);
	}

	public PluginInstallOptions withTimeout(Duration timeout) {
		return new PluginInstallOptions(start, timeout, replaceExisting, rollbackOnFailure);
	}

	public PluginInstallOptions withReplaceExisting(boolean replaceExisting) {
		return new PluginInstallOptions(start, timeout, replaceExisting, rollbackOnFailure);
	}

	public PluginInstallOptions withRollbackOnFailure(boolean rollbackOnFailure) {
		return new PluginInstallOptions(start, timeout, replaceExisting, rollbackOnFailure);
	}
}
