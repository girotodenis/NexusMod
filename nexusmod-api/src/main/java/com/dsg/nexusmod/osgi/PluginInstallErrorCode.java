package com.dsg.nexusmod.osgi;

/**
 * Códigos de erro produzidos pela inspeção, instalação e desinstalação de
 * plugins.
 *
 * <p>São usados em {@link PluginInspection.Issue},
 * {@link PluginInstallResult#errorCode()} e
 * {@link PluginUninstallResult#errorCode()} para que a UI e os plugins possam
 * distinguir a causa da falha sem depender de mensagens em texto.</p>
 *
 * @see PluginInstallResult
 * @see PluginUninstallResult
 * @see PluginInspection
 */
public enum PluginInstallErrorCode {
/**
 * Caminho do jar informado é inválido ou não aponta para um arquivo regular.
 */
	INVALID_PATH,
/**
 * O descritor do plugin está ausente, malformado ou incompleto.
 */
	INVALID_DESCRIPTOR,
/**
 * Erro de entrada/saída ao ler, copiar ou apagar arquivos do plugin.
 */
	IO_ERROR,
/**
 * O plugin exige uma versão do host incompatível com {@link AppInfo#VERSION}.
 */
	HOST_INCOMPATIBLE,
/**
 * Uma dependência obrigatória declarada pelo plugin não está instalada/ativa.
 */
	DEPENDENCY_MISSING,
/**
 * Uma dependência existe, mas em versão incompatível com a exigida.
 */
	DEPENDENCY_VERSION_MISMATCH,
/**
 * Já existe um plugin com o mesmo id e versão.
 */
	DUPLICATE_VERSION,
/**
 * O plugin já está instalado (possivelmente em versão diferente e sem substituição).
 */
	PLUGIN_ALREADY_INSTALLED,
/**
 * Falha ao carregar o plugin no gerenciador de plugins.
 */
	LOAD_FAILED,
/**
 * Falha ao iniciar o plugin após o carregamento.
 */
	START_FAILED,
/**
 * A operação excedeu o tempo limite definido em {@link PluginInstallOptions#timeout()}.
 */
	TIMEOUT,
/**
 * Falha ao parar/descarregar o plugin (por exemplo, antes de removê-lo).
 */
	UNLOAD_FAILED,
/**
 * O plugin informado não está instalado.
 */
	NOT_INSTALLED,
/**
 * Falha ao desinstalar/remover o plugin.
 */
	UNINSTALL_FAILED,
/**
 * Erro não categorizado ou causa desconhecida.
 */
	UNKNOWN
}
