package com.dsg.nexusmod.osgi;

import java.time.Duration;

/**
 * Opções de instalação de um plugin.
 *
 * <p>Controla o comportamento transacional da instalação: se o plugin deve ser
 * iniciado, o limite de tempo para as transições de ciclo de vida, se uma
 * versão diferente já instalada deve ser substituída e se o host deve restaurar
 * a versão anterior em caso de falha. Use {@link #defaults()} ou os métodos
 * {@code with*} para derivar configurações sem mutar a instância original
 * (record imutável).</p>
 *
 * @param start              inicia o plugin após o carregamento
 * @param timeout            tempo máximo para concluir as transições de ciclo
 *                           de vida da instalação; não pode ser nulo, zero ou
 *                           negativo
 * @param replaceExisting    substitui uma versão diferente já instalada
 * @param rollbackOnFailure  restaura a versão anterior quando a instalação falha
 * @see PluginInstallService#install(java.nio.file.Path, PluginInstallOptions)
 */
public record PluginInstallOptions(
		boolean start,
		Duration timeout,
		boolean replaceExisting,
		boolean rollbackOnFailure) {

	/**
	 * Valida o tempo limite informado.
	 *
	 * @throws IllegalArgumentException se {@code timeout} for {@code null},
	 *                                  zero ou negativo
	 */
	public PluginInstallOptions {
		if (timeout == null || timeout.isZero() || timeout.isNegative()) {
			throw new IllegalArgumentException("timeout deve ser maior que zero");
		}
	}

	/**
	 * Retorna as opções padrão de instalação: inicia o plugin, tempo limite de
	 * 30 segundos, substitui versão existente e faz rollback em falha.
	 *
	 * @return novas opções com os valores padrão
	 */
	public static PluginInstallOptions defaults() {
		return new PluginInstallOptions(true, Duration.ofSeconds(30), true, true);
	}

	/**
	 * Deriva uma cópia destas opções alterando {@code start}.
	 *
	 * @param start {@code true} para iniciar o plugin após instalar
	 * @return novas opções com o valor alterado
	 */
	public PluginInstallOptions withStart(boolean start) {
		return new PluginInstallOptions(start, timeout, replaceExisting, rollbackOnFailure);
	}

	/**
	 * Deriva uma cópia destas opções alterando o tempo limite.
	 *
	 * @param timeout novo tempo máximo; deve ser positivo
	 * @return novas opções com o valor alterado
	 * @throws IllegalArgumentException se {@code timeout} for inválido
	 */
	public PluginInstallOptions withTimeout(Duration timeout) {
		return new PluginInstallOptions(start, timeout, replaceExisting, rollbackOnFailure);
	}

	/**
	 * Deriva uma cópia destas opções alterando {@code replaceExisting}.
	 *
	 * @param replaceExisting {@code true} para substituir versão diferente já
	 *                        instalada
	 * @return novas opções com o valor alterado
	 */
	public PluginInstallOptions withReplaceExisting(boolean replaceExisting) {
		return new PluginInstallOptions(start, timeout, replaceExisting, rollbackOnFailure);
	}

	/**
	 * Deriva uma cópia destas opções alterando {@code rollbackOnFailure}.
	 *
	 * @param rollbackOnFailure {@code true} para restaurar a versão anterior em
	 *                          caso de falha
	 * @return novas opções com o valor alterado
	 */
	public PluginInstallOptions withRollbackOnFailure(boolean rollbackOnFailure) {
		return new PluginInstallOptions(start, timeout, replaceExisting, rollbackOnFailure);
	}
}
