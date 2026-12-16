package com.dsg.nexusmod.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.HostEnvironment;

class DefaultToolPermissionPolicyTest {

	@TempDir
	Path tempDir;

	private HostEnvironment environment;
	private DefaultToolPermissionPolicy policy;

	@BeforeEach
	void setUp() throws IOException {
		Path appHome = tempDir.resolve("app");
		Files.createDirectories(appHome.resolve("plugins"));
		Files.createDirectories(appHome.resolve("staging"));
		environment = new HostEnvironment(appHome, appHome.resolve("plugins"), appHome.resolve("staging"));
		policy = new DefaultToolPermissionPolicy(environment);
	}

	@Test
	void validaIdsEVersoesReutilizandoRegrasDoUpdater() {
		assertEquals("plugin-demo", policy.validatePluginId("plugin-demo"));
		assertThrows(IllegalArgumentException.class, () -> policy.validatePluginId("../escape"));
		assertThrows(IllegalArgumentException.class, () -> policy.validatePluginId("Plugin Com Espaço"));
		assertEquals("1.2.3", policy.validateVersion("1.2.3"));
		assertThrows(IllegalArgumentException.class, () -> policy.validateVersion("1.0"));
		assertThrows(IllegalArgumentException.class, () -> policy.validateVersion("1.0.0/../x"));
	}

	@Test
	void resolveCaminhosApenasDentroDoWorkspaceDoPlugin() throws IOException {
		Path workspace = policy.resolveWorkspace("demo");
		assertEquals(environment.getStagingDir().resolve("demo"), workspace);
		assertEquals(environment.getStagingDir().resolve("demo").resolve("src/A.java"),
				policy.resolveWorkspacePath("demo", "src/A.java"));

		assertThrows(IllegalArgumentException.class, () -> policy.resolveWorkspacePath("demo", "../escape.txt"));
		assertThrows(IllegalArgumentException.class, () -> policy.resolveWorkspacePath("demo", "a/../../escape.txt"));
		assertThrows(IllegalArgumentException.class, () -> policy.resolveWorkspacePath("demo", "/etc/passwd"));
		assertThrows(IllegalArgumentException.class, () -> policy.resolveWorkspacePath("demo", "C:\\evil.txt"));
		assertThrows(IllegalArgumentException.class, () -> policy.resolveWorkspacePath("../escape", "x.txt"));
		assertFalse(Files.exists(environment.getStagingDir().resolve("escape.txt")));

		Files.createDirectories(workspace);
		Path outside = tempDir.resolve("outside");
		Files.createDirectories(outside);
		try {
			Files.createSymbolicLink(workspace.resolve("link"), outside);
		} catch (UnsupportedOperationException | IOException ex) {
			return;
		}
		assertThrows(IllegalArgumentException.class, () -> policy.resolveWorkspacePath("demo", "link/evil.txt"));
		assertFalse(Files.exists(outside.resolve("evil.txt")));

		Path linkedWorkspace = environment.getStagingDir().resolve("linkws");
		Files.createSymbolicLink(linkedWorkspace, outside);
		assertThrows(IllegalArgumentException.class, () -> policy.resolveWorkspace("linkws"));
	}

	@Test
	void allowlistDeComandosDoExecutorDeBuild() {
		assertTrue(policy.isCommandAllowed(DefaultPluginWorkspaceServiceDefaultCommand.command()));
		assertTrue(policy.isCommandAllowed(List.of("mvnw", "test")));
		assertFalse(policy.isCommandAllowed(List.of("rm", "-rf", "/")));
		assertFalse(policy.isCommandAllowed(List.of("sh", "-c", "mvn package")));
		assertFalse(policy.isCommandAllowed(List.of("/usr/bin/mvn", "package")));
		assertFalse(policy.isCommandAllowed(List.of("mvn", "-f", "/tmp/pom.xml", "package")));
		assertFalse(policy.isCommandAllowed(List.of("mvn", "package; rm -rf /")));
		assertFalse(policy.isCommandAllowed(List.of()));
		assertThrows(IllegalArgumentException.class, () -> policy.validateBuildCommand(List.of("curl", "http://x")));
	}

	@Test
	void validaChamadasDeFerramentasEclassificaAprovacaoEDestrutivas() {
		assertTrue(policy.validateToolCall("workspace_read_file",
				Map.of("pluginId", "demo", "path", "src/A.java")).isEmpty());
		assertFalse(policy.validateToolCall("desconhecida", Map.of()).isEmpty());
		assertFalse(policy.validateToolCall("workspace_read_file",
				Map.of("pluginId", "demo", "path", "../escape.txt")).isEmpty());
		assertFalse(policy.validateToolCall("workspace_write_file",
				Map.of("pluginId", "demo", "path", "/tmp/evil", "content", "x")).isEmpty());
		assertFalse(policy.validateToolCall("workspace_create_project",
				Map.of("pluginId", "demo", "version", "1.0")).isEmpty());
		assertFalse(policy.validateToolCall("install_plugin",
				Map.of("pluginId", "demo", "jar", "../escape.jar")).isEmpty());
		assertTrue(policy.validateToolCall("workspace_list_files", Map.of()).isEmpty());
		assertFalse(policy.validateToolCall("workspace_list_files",
				Map.of("workspace", "../x")).isEmpty());

		assertTrue(policy.requiresApproval("install_plugin"));
		assertTrue(policy.requiresApproval("workspace_write_file"));
		assertFalse(policy.requiresApproval("workspace_read_file"));
		assertTrue(policy.isDestructive("uninstall_plugin"));
		assertTrue(policy.isDestructive("workspace_write_file"));
		assertFalse(policy.isDestructive("workspace_list_files"));
	}

	private static final class DefaultPluginWorkspaceServiceDefaultCommand {
		static List<String> command() {
			return List.of("mvn", "-B", "-o", "-DskipTests", "package");
		}
	}
}
