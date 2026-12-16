package com.dsg.nexusmod.security;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.updates.PluginUpdatePaths;
import com.dsg.nexusmod.updates.PluginVersion;

/**
 * Política padrão: escrita/leitura apenas no workspace do plugin dentro do
 * staging, instalação gerenciada pelo serviço base, allowlist de comandos de
 * build e reutilização das validações de id/versão do subsistema de update.
 */
public final class DefaultToolPermissionPolicy implements ToolPermissionPolicy {

	public static final String EXECUTABLE_MVN = "mvn";
	private static final Set<String> ALLOWED_EXECUTABLES = Set.of("mvn", "mvnw", "mvn.cmd", "mvnw.cmd");
	private static final Set<String> ALLOWED_FLAGS = Set.of(
			"-B", "--batch-mode", "-o", "--offline", "-q", "--quiet",
			"-DskipTests", "-Dmaven.test.skip=true");
	private static final Set<String> ALLOWED_GOALS = Set.of(
			"package", "compile", "test", "test-compile", "clean", "verify");

	private static final Set<String> APPROVAL_TOOLS = Set.of(
			"workspace_write_file", "workspace_create_project", "build_plugin",
			"install_plugin", "uninstall_plugin", "test_plugin");
	private static final Set<String> DESTRUCTIVE_TOOLS = Set.of(
			"workspace_write_file", "workspace_create_project", "install_plugin", "uninstall_plugin");
	private static final Set<String> KNOWN_TOOLS = Set.of(
			"workspace_list_files", "workspace_read_file", "workspace_write_file",
			"workspace_create_project", "build_plugin", "inspect_plugin",
			"install_plugin", "uninstall_plugin", "test_plugin");

	private final HostEnvironment hostEnvironment;

	public DefaultToolPermissionPolicy(HostEnvironment hostEnvironment) {
		this.hostEnvironment = hostEnvironment;
	}

	@Override
	public String validatePluginId(String pluginId) {
		try {
			return PluginUpdatePaths.sanitizePluginId(pluginId);
		} catch (RuntimeException ex) {
			throw new IllegalArgumentException("pluginId inválido: " + pluginId);
		}
	}

	@Override
	public String validateVersion(String version) {
		try {
			String sanitized = PluginUpdatePaths.sanitizeVersion(version);
			return PluginVersion.parse(sanitized).toString();
		} catch (RuntimeException ex) {
			throw new IllegalArgumentException("version inválida (use SemVer, ex.: 1.0.0): " + version);
		}
	}

	@Override
	public Path resolveWorkspace(String pluginId) {
		String safeId = validatePluginId(pluginId);
		Path staging = stagingDir();
		Path workspace = staging.resolve(safeId).normalize();
		if (!workspace.startsWith(staging) || workspace.equals(staging)) {
			throw new IllegalArgumentException("Workspace fora do diretório de staging: " + pluginId);
		}
		if (Files.isSymbolicLink(workspace)) {
			throw new IllegalArgumentException("Workspace do plugin não pode ser um symlink: " + pluginId);
		}
		return workspace;
	}

	@Override
	public Path resolveWorkspacePath(String pluginId, String relativePath) {
		Path workspace = resolveWorkspace(pluginId);
		try {
			return PluginUpdatePaths.resolveWithinDirectory(workspace, relativePath);
		} catch (IllegalArgumentException ex) {
			throw ex;
		} catch (RuntimeException ex) {
			throw new IllegalArgumentException("Caminho fora do workspace: " + relativePath);
		}
	}

	@Override
	public void validateBuildCommand(List<String> command) {
		validateAllowlistedCommand(command);
	}

	/**
	 * Allowlist estática do executor de build, reutilizada pelo
	 * {@code ProcessPluginBuildRunner}.
	 */
	public static void validateAllowlistedCommand(List<String> command) {
		if (command == null || command.isEmpty()) {
			throw new IllegalArgumentException("Comando de build não informado");
		}
		String executable = command.get(0);
		if (executable == null || executable.isBlank()) {
			throw new IllegalArgumentException("Executável de build não informado");
		}
		String normalizedExecutable = executable.trim();
		if (normalizedExecutable.contains("/") || normalizedExecutable.contains("\\")
				|| !ALLOWED_EXECUTABLES.contains(normalizedExecutable)) {
			throw new IllegalArgumentException("Executável de build não permitido: " + executable);
		}
		for (int i = 1; i < command.size(); i++) {
			String argument = command.get(i);
			if (argument == null || argument.isBlank()) {
				throw new IllegalArgumentException("Argumento de build inválido");
			}
			if (!ALLOWED_FLAGS.contains(argument) && !ALLOWED_GOALS.contains(argument)) {
				throw new IllegalArgumentException("Argumento de build não permitido: " + argument);
			}
		}
	}

	@Override
	public List<String> validateToolCall(String toolName, Map<String, Object> arguments) {
		List<String> issues = new ArrayList<>();
		if (toolName == null || !KNOWN_TOOLS.contains(toolName)) {
			issues.add("Ferramenta não permitida: " + toolName);
			return List.copyOf(issues);
		}
		Map<String, Object> args = arguments == null ? Map.of() : arguments;
		String pluginId = null;
		Object rawId = args.get("pluginId");
		if (rawId != null) {
			if (!(rawId instanceof String id)) {
				issues.add("pluginId deve ser texto");
			} else {
				try {
					pluginId = validatePluginId(id);
				} catch (IllegalArgumentException ex) {
					issues.add(ex.getMessage());
				}
			}
		} else if (!toolName.equals("workspace_list_files")) {
			issues.add("pluginId é obrigatório");
		}

		Object rawWorkspace = args.get("workspace");
		if (toolName.equals("workspace_list_files") && rawWorkspace instanceof String workspace
				&& !workspace.isBlank()) {
			try {
				validatePluginId(workspace);
			} catch (IllegalArgumentException ex) {
				issues.add(ex.getMessage());
			}
		}

		if (toolName.equals("workspace_create_project")) {
			Object rawVersion = args.get("version");
			if (rawVersion instanceof String version && !version.isBlank()) {
				try {
					validateVersion(version);
				} catch (IllegalArgumentException ex) {
					issues.add(ex.getMessage());
				}
			}
		}

		if (pluginId != null) {
			if (args.containsKey("path")) {
				Object path = args.get("path");
				if (path instanceof String relative) {
					try {
						resolveWorkspacePath(pluginId, relative);
					} catch (IllegalArgumentException ex) {
						issues.add(ex.getMessage());
					}
				}
			}
			if (args.containsKey("jar")) {
				Object jar = args.get("jar");
				if (jar instanceof String relative && !relative.isBlank()) {
					try {
						resolveWorkspacePath(pluginId, relative);
					} catch (IllegalArgumentException ex) {
						issues.add(ex.getMessage());
					}
				}
			}
		}
		return List.copyOf(issues);
	}

	@Override
	public boolean requiresApproval(String toolName) {
		return toolName != null && APPROVAL_TOOLS.contains(toolName);
	}

	@Override
	public boolean isDestructive(String toolName) {
		return toolName != null && DESTRUCTIVE_TOOLS.contains(toolName);
	}

	private Path stagingDir() {
		if (hostEnvironment == null || hostEnvironment.getStagingDir() == null) {
			throw new IllegalStateException("Diretório de staging indisponível");
		}
		return Objects.requireNonNull(hostEnvironment.getStagingDir()).toAbsolutePath().normalize();
	}
}
