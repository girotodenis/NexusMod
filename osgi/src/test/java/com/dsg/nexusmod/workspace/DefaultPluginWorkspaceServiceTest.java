package com.dsg.nexusmod.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginBuildErrorCode;
import com.dsg.nexusmod.osgi.PluginBuildResult;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;
import com.dsg.nexusmod.updates.PluginVersion;

class DefaultPluginWorkspaceServiceTest {

	@TempDir
	Path tempDir;

	private HostEnvironment hostEnvironment;
	private Pf4jOSGiAdapter adapter;

	@BeforeEach
	void setUp() throws IOException {
		Path appHome = tempDir.resolve("app");
		Files.createDirectories(appHome.resolve("plugins"));
		Files.createDirectories(appHome.resolve("staging"));
		hostEnvironment = new HostEnvironment(appHome);
		adapter = new Pf4jOSGiAdapter(null, hostEnvironment);
	}

	private DefaultPluginWorkspaceService serviceWith(PluginBuildRunner runner) {
		return new DefaultPluginWorkspaceService(hostEnvironment, adapter, runner,
				Duration.ofSeconds(30), List.of("mvn", "-B", "-o", "-DskipTests", "package"));
	}

	private Path stagingDir() {
		return hostEnvironment.getStagingDir();
	}

	@Test
	void createsWorkspaceAndAppliesValidTemplate() throws IOException {
		DefaultPluginWorkspaceService service = serviceWith(
				(workspace, command, timeout) -> PluginBuildExecution.completed(0, ""));

		Path workspace = service.createWorkspace("demo-plugin");
		assertEquals(stagingDir().resolve("demo-plugin"), workspace);
		assertTrue(Files.isDirectory(workspace));
		assertEquals(workspace, service.openWorkspace("demo-plugin"));

		Path templated = service.applyTemplate("demo-plugin", "1.2.3");
		assertEquals(workspace, templated);

		Properties descriptor = new Properties();
		descriptor.load(new java.io.StringReader(service.readFile("demo-plugin", "src/main/resources/plugin.properties")));
		assertEquals("demo-plugin", descriptor.getProperty("plugin.id"));
		assertEquals("1.2.3", descriptor.getProperty("plugin.version"));
		assertEquals("1.2.3", PluginVersion.parse(descriptor.getProperty("plugin.version")).toString());
		String className = descriptor.getProperty("plugin.class");
		assertEquals("com.dsg.nexusmod.generated.demo_plugin.PluginActivator", className);

		String pom = service.readFile("demo-plugin", "pom.xml");
		assertTrue(pom.contains("<artifactId>demo-plugin</artifactId>"));
		assertTrue(pom.contains("<version>1.2.3</version>"));
		assertTrue(pom.contains("org.pf4j"));
		assertTrue(pom.contains("<version>3.13.0</version>"));

		String activatorPath = "src/main/java/"
				+ "com/dsg/nexusmod/generated/demo_plugin/PluginActivator.java";
		String activator = service.readFile("demo-plugin", activatorPath);
		assertTrue(activator.contains("package com.dsg.nexusmod.generated.demo_plugin;"));
		assertTrue(activator.contains("import org.pf4j.Plugin;"));
		assertTrue(activator.contains("extends Plugin"));

		List<String> files = service.listFiles("demo-plugin");
		assertTrue(files.contains("pom.xml"));
		assertTrue(files.contains("src/main/resources/plugin.properties"));
		assertTrue(files.contains(activatorPath));
		assertEquals(files.stream().sorted().toList(), files);

		service.writeFile("demo-plugin", "src/main/java/extra/Extra.java", "class Extra {}");
		assertEquals("class Extra {}", service.readFile("demo-plugin", "src/main/java/extra/Extra.java"));
		assertTrue(service.listFiles("demo-plugin").contains("src/main/java/extra/Extra.java"));
	}

	@Test
	void rejectsInvalidIdsAndPathsOutsideWorkspace() throws IOException {
		DefaultPluginWorkspaceService service = serviceWith(
				(workspace, command, timeout) -> PluginBuildExecution.completed(0, ""));

		assertThrows(IllegalArgumentException.class, () -> service.createWorkspace("../escape"));
		assertThrows(IllegalArgumentException.class, () -> service.createWorkspace("Plugin Com Espaço"));
		assertThrows(IllegalArgumentException.class, () -> service.applyTemplate("demo", "1.0"));
		assertThrows(IllegalArgumentException.class, () -> service.applyTemplate("demo", ""));

		Path workspace = service.createWorkspace("demo");
		assertThrows(IllegalArgumentException.class, () -> service.writeFile("demo", "../evil.txt", "x"));
		assertThrows(IllegalArgumentException.class, () -> service.writeFile("demo", "/tmp/evil.txt", "x"));
		assertThrows(IllegalArgumentException.class, () -> service.writeFile("demo", "a/../../evil.txt", "x"));
		assertThrows(IllegalArgumentException.class, () -> service.writeFile("demo", "..\\evil.txt", "x"));
		assertThrows(IllegalArgumentException.class, () -> service.readFile("demo", "../evil.txt"));
		assertThrows(IllegalArgumentException.class, () -> service.readFile("demo", "/etc/passwd"));
		assertFalse(Files.exists(stagingDir().resolve("evil.txt")));
		assertFalse(Files.exists(workspace.getParent().resolve("evil.txt")));

		Path outside = tempDir.resolve("outside");
		Files.createDirectories(outside);
		Path link = workspace.resolve("link");
		try {
			Files.createSymbolicLink(link, outside);
		} catch (UnsupportedOperationException | IOException ex) {
			return;
		}
		assertThrows(IllegalArgumentException.class, () -> service.writeFile("demo", "link/evil.txt", "x"));
		assertFalse(Files.exists(outside.resolve("evil.txt")));
	}

	@Test
	void buildSuccessLocatesJarAndPassesInspect() throws IOException {
		List<List<String>> commands = new ArrayList<>();
		List<Duration> timeouts = new ArrayList<>();
		List<Path> workspaces = new ArrayList<>();
		PluginBuildRunner runner = (workspace, command, timeout) -> {
			commands.add(List.copyOf(command));
			timeouts.add(timeout);
			workspaces.add(workspace);
			try {
				writeJar(workspace.resolve("target/demo-1.0.0.jar"), "demo", "1.0.0",
						"com.dsg.nexusmod.generated.demo.PluginActivator", null, null, true);
			} catch (IOException ex) {
				throw new RuntimeException(ex);
			}
			return PluginBuildExecution.completed(0, "BUILD SUCCESS");
		};
		DefaultPluginWorkspaceService service = serviceWith(runner);
		service.applyTemplate("demo", "1.0.0");

		PluginBuildResult result = service.build("demo", Duration.ofSeconds(7));

		assertTrue(result.success());
		assertEquals(0, result.exitCode());
		assertEquals("BUILD SUCCESS", result.output());
		assertNull(result.errorCode());
		assertNotNull(result.jarPath());
		assertTrue(Files.isRegularFile(result.jarPath()));
		assertEquals(List.of("mvn", "-B", "-o", "-DskipTests", "package"), commands.get(0));
		assertEquals(Duration.ofSeconds(7), timeouts.get(0));
		assertEquals(stagingDir().resolve("demo"), workspaces.get(0));
		PluginInspection inspection = adapter.inspect(result.jarPath());
		assertTrue(inspection.isValid());
		assertEquals("demo", inspection.pluginId());
		assertEquals("1.0.0", inspection.version());
	}

	@Test
	void buildFailureTimeoutAndMissingJarReturnReadableErrors() throws IOException {
		DefaultPluginWorkspaceService failing = serviceWith(
				(workspace, command, timeout) -> PluginBuildExecution.completed(1, "[ERROR] compilação falhou"));
		failing.applyTemplate("broken", "1.0.0");
		PluginBuildResult failed = failing.build("broken");
		assertFalse(failed.success());
		assertEquals(PluginBuildErrorCode.BUILD_FAILED, failed.errorCode());
		assertEquals(1, failed.exitCode());
		assertTrue(failed.output().contains("compilação falhou"));
		assertTrue(failed.message().contains("código 1"));
		assertNull(failed.jarPath());

		DefaultPluginWorkspaceService timingOut = serviceWith(
				(workspace, command, timeout) -> PluginBuildExecution.timedOut("parcial", "Build excedeu o timeout de 1 ms"));
		timingOut.applyTemplate("slow", "1.0.0");
		PluginBuildResult timeoutResult = timingOut.build("slow", Duration.ofMillis(1));
		assertFalse(timeoutResult.success());
		assertEquals(PluginBuildErrorCode.BUILD_TIMEOUT, timeoutResult.errorCode());
		assertTrue(timeoutResult.message().contains("timeout"));
		assertTrue(timeoutResult.output().contains("parcial"));

		DefaultPluginWorkspaceService unavailable = serviceWith(
				(workspace, command, timeout) -> PluginBuildExecution.unavailable("", "mvn não encontrado"));
		unavailable.applyTemplate("notool", "1.0.0");
		PluginBuildResult missingTool = unavailable.build("notool");
		assertFalse(missingTool.success());
		assertEquals(PluginBuildErrorCode.BUILD_TOOL_UNAVAILABLE, missingTool.errorCode());
		assertTrue(missingTool.message().contains("mvn"));

		DefaultPluginWorkspaceService noJar = serviceWith(
				(workspace, command, timeout) -> PluginBuildExecution.completed(0, "ok"));
		noJar.applyTemplate("nojar", "1.0.0");
		PluginBuildResult jarMissing = noJar.build("nojar");
		assertFalse(jarMissing.success());
		assertEquals(PluginBuildErrorCode.JAR_NOT_FOUND, jarMissing.errorCode());

		PluginBuildResult invalidId = noJar.build("../escape");
		assertFalse(invalidId.success());
		assertEquals(PluginBuildErrorCode.INVALID_PLUGIN_ID, invalidId.errorCode());
		PluginBuildResult missingWorkspace = noJar.build("inexistente");
		assertFalse(missingWorkspace.success());
		assertEquals(PluginBuildErrorCode.WORKSPACE_NOT_FOUND, missingWorkspace.errorCode());
	}

	@Test
	void buildRejectsInvalidGeneratedJarsWithoutInstallingAnything() throws IOException {
		DefaultPluginWorkspaceService httpHomepage = serviceWith((workspace, command, timeout) -> {
			try {
				writeJar(workspace.resolve("target/demo-1.0.0.jar"), "demo", "1.0.0",
						"com.dsg.nexusmod.generated.demo.PluginActivator", "http://example.com", null, true);
			} catch (IOException ex) {
				throw new RuntimeException(ex);
			}
			return PluginBuildExecution.completed(0, "ok");
		});
		httpHomepage.applyTemplate("demo", "1.0.0");
		PluginBuildResult badHomepage = httpHomepage.build("demo");
		assertFalse(badHomepage.success());
		assertEquals(PluginBuildErrorCode.INVALID_ARTIFACT, badHomepage.errorCode());
		assertTrue(badHomepage.message().contains("homepage"));

		DefaultPluginWorkspaceService missingClass = serviceWith((workspace, command, timeout) -> {
			try {
				writeJar(workspace.resolve("target/demo-1.0.0.jar"), "demo", "1.0.0",
						"com.dsg.nexusmod.generated.demo.PluginActivator", null, null, false);
			} catch (IOException ex) {
				throw new RuntimeException(ex);
			}
			return PluginBuildExecution.completed(0, "ok");
		});
		missingClass.applyTemplate("demo", "1.0.0");
		PluginBuildResult noClass = missingClass.build("demo");
		assertFalse(noClass.success());
		assertEquals(PluginBuildErrorCode.INVALID_ARTIFACT, noClass.errorCode());
		assertTrue(noClass.message().contains("classe principal"));

		DefaultPluginWorkspaceService missingDependency = serviceWith((workspace, command, timeout) -> {
			try {
				writeJar(workspace.resolve("target/demo-1.0.0.jar"), "demo", "1.0.0",
						"com.dsg.nexusmod.generated.demo.PluginActivator", null, "plugin-inexistente", true);
			} catch (IOException ex) {
				throw new RuntimeException(ex);
			}
			return PluginBuildExecution.completed(0, "ok");
		});
		missingDependency.applyTemplate("demo", "1.0.0");
		PluginBuildResult inspectionFailure = missingDependency.build("demo");
		assertFalse(inspectionFailure.success());
		assertEquals(PluginBuildErrorCode.INSPECTION_FAILED, inspectionFailure.errorCode());
		assertTrue(inspectionFailure.message().contains("plugin-inexistente"));

		assertTrue(Files.notExists(hostEnvironment.getPluginsDir().resolve("demo-1.0.0.jar")));
	}

	@Test
	void templateCompilesWithSystemMavenWhenLocalToolchainIsAvailable() throws IOException {
		assumeTrue(mavenAvailable(), "Maven não está disponível no PATH");
		Path pf4jJar = Path.of(System.getProperty("user.home"),
				".m2", "repository", "org", "pf4j", "pf4j", "3.13.0", "pf4j-3.13.0.jar");
		assumeTrue(Files.isRegularFile(pf4jJar), "pf4j 3.13.0 não está no cache Maven local");

		DefaultPluginWorkspaceService realBuild = new DefaultPluginWorkspaceService(
				hostEnvironment, adapter, new ProcessPluginBuildRunner(),
				Duration.ofSeconds(120), DefaultPluginWorkspaceService.DEFAULT_BUILD_COMMAND);
		realBuild.applyTemplate("plugin-integracao", "1.0.0");

		PluginBuildResult result = realBuild.build("plugin-integracao");

		assertTrue(result.success(), () -> "Build falhou: " + result.message() + "\n" + result.output());
		assertEquals(0, result.exitCode());
		assertNotNull(result.jarPath());
		assertTrue(Files.isRegularFile(result.jarPath()));
		PluginInspection inspection = adapter.inspect(result.jarPath());
		assertTrue(inspection.isValid());
		assertEquals("plugin-integracao", inspection.pluginId());
	}

	private static boolean mavenAvailable() {
		try {
			Process process = new ProcessBuilder("mvn", "-v").redirectErrorStream(true).start();
			process.getInputStream().readAllBytes();
			return process.waitFor(10, TimeUnit.SECONDS) && process.exitValue() == 0;
		} catch (IOException ex) {
			return false;
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

	private static void writeJar(Path jar, String pluginId, String version, String className, String homepage,
			String dependencies, boolean includeClass) throws IOException {
		Files.createDirectories(jar.getParent());
		Map<String, String> properties = new LinkedHashMap<>();
		properties.put("plugin.id", pluginId);
		properties.put("plugin.version", version);
		properties.put("plugin.class", className);
		properties.put("plugin.provider", "Test Provider");
		if (homepage != null) {
			properties.put("plugin.homepage", homepage);
		}
		if (dependencies != null) {
			properties.put("plugin.dependencies", dependencies);
		}
		StringBuilder content = new StringBuilder();
		properties.forEach((key, value) -> content.append(key).append('=').append(value).append('\n'));
		try (OutputStream out = Files.newOutputStream(jar);
				JarOutputStream jarOut = new JarOutputStream(out)) {
			jarOut.putNextEntry(new JarEntry("plugin.properties"));
			jarOut.write(content.toString().getBytes(StandardCharsets.UTF_8));
			jarOut.closeEntry();
			if (includeClass) {
				jarOut.putNextEntry(new JarEntry(className.replace('.', '/') + ".class"));
				jarOut.write(new byte[] { (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 52 });
				jarOut.closeEntry();
			}
		}
	}

	@Test
	void buildComComandoForaDaAllowlistEhNegadoSemExecutarRunner() throws IOException {
		List<Integer> executions = new ArrayList<>();
		DefaultPluginWorkspaceService service = new DefaultPluginWorkspaceService(hostEnvironment, adapter,
				(workspace, command, timeout) -> {
					executions.add(1);
					return PluginBuildExecution.completed(0, "ok");
				}, Duration.ofSeconds(10), List.of("rm", "-rf", "/"));
		service.applyTemplate("plugin-cmd", "1.0.0");

		PluginBuildResult result = service.build("plugin-cmd");

		assertFalse(result.success());
		assertEquals(PluginBuildErrorCode.COMMAND_NOT_ALLOWED, result.errorCode());
		assertTrue(executions.isEmpty());
	}

}
