package com.dsg.nexusmod.osgi;

/**
 * Resultado observável de uma tentativa de desinstalação de plugin.
 *
 * <p>Assim como {@link PluginInstallResult}, modela o resultado sem usar
 * exceções como fluxo normal: indica sucesso, identificador do plugin e, em
 * caso de falha, código categorizado, mensagem e causa.</p>
 *
 * @param success   {@code true} se o plugin foi desinstalado
 * @param pluginId  identificador do plugin envolvido
 * @param errorCode código categorizado da falha; {@code null} em sucesso
 * @param message   mensagem de diagnóstico; {@code null} em sucesso
 * @param cause     causa original da falha; pode ser {@code null}
 * @see PluginInstallService#uninstall(String)
 * @see PluginInstallErrorCode
 */
public record PluginUninstallResult(
		boolean success,
		String pluginId,
		PluginInstallErrorCode errorCode,
		String message,
		Throwable cause) {

	/**
	 * Cria um resultado de desinstalação bem-sucedida.
	 *
	 * @param pluginId identificador do plugin desinstalado
	 * @return resultado de sucesso sem erro nem causa
	 */
	public static PluginUninstallResult success(String pluginId) {
		return new PluginUninstallResult(true, pluginId, null, null, null);
	}

	/**
	 * Cria um resultado de falha na desinstalação, aplicando padrões seguros.
	 *
	 * @param pluginId  identificador do plugin
	 * @param errorCode código do erro; se {@code null}, usa
	 *                  {@link PluginInstallErrorCode#UNKNOWN}
	 * @param message   mensagem de diagnóstico; se {@code null}, usa string vazia
	 * @param cause     causa original, se houver
	 * @return resultado de falha
	 */
	public static PluginUninstallResult failure(String pluginId, PluginInstallErrorCode errorCode, String message,
			Throwable cause) {
		return new PluginUninstallResult(false, pluginId,
				errorCode == null ? PluginInstallErrorCode.UNKNOWN : errorCode,
				message == null ? "" : message, cause);
	}
}
