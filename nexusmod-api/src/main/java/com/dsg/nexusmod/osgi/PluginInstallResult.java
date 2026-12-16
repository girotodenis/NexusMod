package com.dsg.nexusmod.osgi;

import java.nio.file.Path;

/**
 * Resultado observável de uma tentativa de instalação de plugin.
 *
 * <p>Evita exceções como fluxo normal: o serviço devolve um resultado com
 * indicador de sucesso, metadados do plugin e, em caso de falha, código de
 * erro, mensagem e causa original, além de informar se o rollback foi
 * tentado e concluído com êxito.</p>
 *
 * @param success          {@code true} se a instalação foi concluída
 * @param pluginId         identificador do plugin envolvido; pode ser
 *                         {@code null} se o descritor não pôde ser lido
 * @param version          versão do plugin; pode ser {@code null}
 * @param state            estado do plugin após a operação (por exemplo,
 *                         {@code STARTED}, {@code RESOLVED})
 * @param jarPath          caminho do jar instalado/informado
 * @param errorCode        código categorizado da falha; {@code null} em sucesso
 * @param message          mensagem de diagnóstico; {@code null} em sucesso
 * @param cause            causa original da falha; pode ser {@code null}
 * @param rollbackAttempted se o host tentou restaurar a versão anterior
 * @param rollbackSucceeded se o rollback foi concluído com sucesso
 * @see PluginInstallService
 * @see PluginInstallErrorCode
 */
public record PluginInstallResult(
		boolean success,
		String pluginId,
		String version,
		String state,
		Path jarPath,
		PluginInstallErrorCode errorCode,
		String message,
		Throwable cause,
		boolean rollbackAttempted,
		boolean rollbackSucceeded) {

	/**
	 * Cria um resultado de sucesso.
	 *
	 * @param pluginId identificador do plugin instalado
	 * @param version  versão instalada
	 * @param state    estado final do plugin
	 * @param jarPath  caminho do jar instalado
	 * @return resultado com {@code success = true} e sem erro/rollback
	 */
	public static PluginInstallResult success(String pluginId, String version, String state, Path jarPath) {
		return new PluginInstallResult(true, pluginId, version, state, jarPath, null, null, null, false, false);
	}

	/**
	 * Cria um resultado de falha, aplicando padrões seguros para código de erro
	 * e mensagem.
	 *
	 * @param jarPath   caminho do jar envolvido
	 * @param pluginId  identificador do plugin, se conhecido
	 * @param version   versão do plugin, se conhecida
	 * @param state     estado observado do plugin
	 * @param errorCode código do erro; se {@code null}, usa
	 *                  {@link PluginInstallErrorCode#UNKNOWN}
	 * @param message   mensagem de diagnóstico; se {@code null}, usa string vazia
	 * @param cause     causa original, se houver
	 * @return resultado com {@code success = false}
	 */
	public static PluginInstallResult failure(Path jarPath, String pluginId, String version, String state,
			PluginInstallErrorCode errorCode, String message, Throwable cause) {
		return new PluginInstallResult(false, pluginId, version, state, jarPath,
				errorCode == null ? PluginInstallErrorCode.UNKNOWN : errorCode,
				message == null ? "" : message, cause, false, false);
	}

	/**
	 * Deriva uma cópia do resultado informando o desfecho do rollback.
	 *
	 * @param attempted {@code true} se o rollback foi tentado
	 * @param succeeded {@code true} se o rollback foi concluído com sucesso
	 * @return novo resultado preservando os demais campos
	 */
	public PluginInstallResult withRollback(boolean attempted, boolean succeeded) {
		return new PluginInstallResult(success, pluginId, version, state, jarPath, errorCode, message, cause,
				attempted, succeeded);
	}
}
