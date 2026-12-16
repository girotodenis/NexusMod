package com.dsg.nexusmod.osgi;

import java.nio.file.Path;

/**
 * Serviço de inspeção, instalação e desinstalação de plugins com resultado
 * tipado e diagnóstico.
 *
 * <p>É a porta pública para instalar/remover plugins em runtime. A
 * implementação de infraestrutura coordena a cópia do jar para a pasta de
 * plugins, o carregamento no PF4J, o respeito a {@link PluginInstallOptions},
 * o rollback e a limpeza de recursos. Operações potencialmente demoradas
 * devem respeitar o {@code timeout} configurado e não lançar exceções como
 * fluxo normal, devolvendo {@link PluginInstallResult} /
 * {@link PluginUninstallResult}.</p>
 *
 * <p>Disponível aos plugins via {@link PluginServices#install()}.</p>
 *
 * @see PluginInspection
 * @see PluginInstallOptions
 * @see PluginInstallResult
 * @see PluginUninstallResult
 */
public interface PluginInstallService {

	/**
	 * Lê e valida o descritor do plugin sem alterar o estado do
	 * {@code PluginManager}.
	 *
	 * <p>Não copia o jar nem carrega o plugin: apenas analisa metadados,
	 * valida compatibilidade com o host e dependências declaradas e retorna
	 * possíveis problemas em {@link PluginInspection#issues()}.</p>
	 *
	 * @param jarPath caminho do jar a inspecionar
	 * @return resultado da inspeção; nunca {@code null}
	 */
	PluginInspection inspect(Path jarPath);

	/**
	 * Instala um plugin usando as opções padrão
	 * ({@link PluginInstallOptions#defaults()}).
	 *
	 * @param jarPath caminho do jar a instalar
	 * @return resultado da instalação
	 * @see #install(Path, PluginInstallOptions)
	 */
	default PluginInstallResult install(Path jarPath) {
		return install(jarPath, PluginInstallOptions.defaults());
	}

	/**
	 * Instala um plugin com opções específicas.
	 *
	 * <p>A implementação deve validar o jar, copiá-lo para a pasta de plugins,
	 * carregar/iniciar conforme as opções e, em caso de falha com
	 * {@code rollbackOnFailure}, restaurar a versão anterior. Efeitos
	 * colaterais incluem alterações no sistema de arquivos, no gerenciador de
	 * plugins e a publicação de eventos de ciclo de vida.</p>
	 *
	 * @param jarPath caminho do jar a instalar
	 * @param options opções da instalação
	 * @return resultado da instalação, com diagnóstico e estado de rollback
	 */
	PluginInstallResult install(Path jarPath, PluginInstallOptions options);

	/**
	 * Desinstala um plugin.
	 *
	 * <p>A implementação deve parar/descarregar o plugin, remover seus recursos
	 * da UI (normalmente publicando
	 * {@link com.dsg.nexusmod.events.PluginUnloaded}) e apagar os artefatos
	 * instalados. Falhas são reportadas no resultado.</p>
	 *
	 * @param pluginId identificador do plugin a desinstalar
	 * @return resultado da desinstalação
	 */
	PluginUninstallResult uninstall(String pluginId);
}
