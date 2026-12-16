package com.dsg.nexusmod.security;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Política central de permissões das ferramentas de IA: valida ids/versões,
 * garante que caminhos permaneçam no staging do plugin, restringe comandos
 * externos ao executor de build com allowlist e classifica operações
 * destrutivas.
 */
public interface ToolPermissionPolicy {

	/**
	 * Valida e normaliza um id de plugin usando as mesmas regras do subsistema
	 * de atualização.
	 */
	String validatePluginId(String pluginId);

	/**
	 * Valida e normaliza uma versão SemVer.
	 */
	String validateVersion(String version);

	/**
	 * Resolve o diretório do workspace do plugin dentro do staging.
	 */
	Path resolveWorkspace(String pluginId);

	/**
	 * Resolve um caminho relativo ao workspace do plugin, rejeitando caminhos
	 * absolutos, traversal e symlinks que escapem do workspace antes de
	 * qualquer acesso ao sistema de arquivos.
	 */
	Path resolveWorkspacePath(String pluginId, String relativePath);

	/**
	 * Verifica se um comando está na allowlist do executor de build.
	 */
	default boolean isCommandAllowed(List<String> command) {
		try {
			validateBuildCommand(command);
			return true;
		} catch (IllegalArgumentException ex) {
			return false;
		}
	}

	/**
	 * Valida o comando do executor de build; lança
	 * {@link IllegalArgumentException} quando não permitido.
	 */
	void validateBuildCommand(List<String> command);

	/**
	 * Valida a chamada de uma ferramenta antes da execução/aprovação. Retorna a
	 * lista de problemas encontrados (vazia quando permitida).
	 */
	List<String> validateToolCall(String toolName, Map<String, Object> arguments);

	/**
	 * Indica se a ferramenta exige aprovação do usuário.
	 */
	boolean requiresApproval(String toolName);

	/**
	 * Indica se a ferramenta executa uma operação potencialmente destrutiva
	 * (negar por padrão quando não houver decisão explícita).
	 */
	boolean isDestructive(String toolName);
}
