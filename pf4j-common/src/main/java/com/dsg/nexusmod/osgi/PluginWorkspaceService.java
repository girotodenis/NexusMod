package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * Manipula o workspace local de um plugin (criação, arquivos, template e
 * build). Operações trabalham apenas dentro do diretório de staging exposto
 * por {@link HostEnvironment}.
 */
public interface PluginWorkspaceService {

	/**
	 * Cria (ou reutiliza) o diretório do workspace do plugin em
	 * {@link HostEnvironment#getStagingDir()}.
	 */
	Path createWorkspace(String pluginId);

	/**
	 * Abre um workspace existente do plugin.
	 */
	Path openWorkspace(String pluginId);

	/**
	 * Grava um arquivo com caminho relativo ao workspace, validando que o
	 * caminho não escapa do diretório do plugin.
	 */
	void writeFile(String pluginId, String relativePath, String content);

	/**
	 * Lê um arquivo com caminho relativo ao workspace.
	 */
	String readFile(String pluginId, String relativePath);

	/**
	 * Lista os arquivos do workspace usando caminhos relativos com separador
	 * {@code '/'}.
	 */
	List<String> listFiles(String pluginId);

	/**
	 * Cria o template mínimo de um plugin compilável no workspace.
	 *
	 * @param pluginId id do plugin (validado/sanitizado)
	 * @param version  versão SemVer do plugin
	 * @return diretório do workspace
	 */
	Path applyTemplate(String pluginId, String version);

	/**
	 * Compila o workspace usando o timeout padrão configurado.
	 */
	default PluginBuildResult build(String pluginId) {
		return build(pluginId, null);
	}

	/**
	 * Compila o workspace e valida o JAR gerado. {@code timeout} nulo usa o
	 * timeout padrão do serviço.
	 */
	PluginBuildResult build(String pluginId, Duration timeout);
}
