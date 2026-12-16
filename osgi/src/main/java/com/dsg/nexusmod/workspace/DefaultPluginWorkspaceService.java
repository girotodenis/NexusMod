package com.dsg.nexusmod.workspace;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginBuildErrorCode;
import com.dsg.nexusmod.osgi.PluginBuildResult;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginWorkspaceService;
import com.dsg.nexusmod.updates.PluginArtifactMetadata;
import com.dsg.nexusmod.updates.PluginArtifactValidator;
import com.dsg.nexusmod.updates.PluginUpdatePaths;
import com.dsg.nexusmod.updates.PluginVersion;

/**
 * Implementação padrão do workspace de plugins: diretório em staging, template
 * Maven mínimo, arquivos relativos validados e build com resultado tipado.
 */
public final class DefaultPluginWorkspaceService implements PluginWorkspaceService {

	public static final Duration DEFAULT_BUILD_TIMEOUT = Duration.ofMinutes(2);
	public static final List<String> DEFAULT_BUILD_COMMAND = List.of(
			"mvn", "-B", "-o", "-DskipTests", "package");

	private static final Pattern DRIVE_PREFIX = Pattern.compile("^[A-Za-z]:.*");
	private static final String GENERATED_PACKAGE_PREFIX = "com.dsg.nexusmod.generated";
	private static final String ACTIVATOR_CLASS = "PluginActivator";

	private final HostEnvironment hostEnvironment;
	private final PluginInstallService installService;
	private final PluginArtifactValidator artifactValidator;
	private final PluginBuildRunner buildRunner;
	private final Duration defaultTimeout;
	private final List<String> buildCommand;

	public DefaultPluginWorkspaceService(HostEnvironment hostEnvironment, PluginInstallService installService) {
		this(hostEnvironment, installService, new ProcessPluginBuildRunner(),
				DEFAULT_BUILD_TIMEOUT, DEFAULT_BUILD_COMMAND);
	}

	public DefaultPluginWorkspaceService(HostEnvironment hostEnvironment, PluginInstallService installService,
			PluginBuildRunner buildRunner, Duration defaultTimeout, List<String> buildCommand) {
		this(hostEnvironment, installService, new PluginArtifactValidator(), buildRunner, defaultTimeout,
				buildCommand);
	}

	public DefaultPluginWorkspaceService(HostEnvironment hostEnvironment, PluginInstallService installService,
			PluginArtifactValidator artifactValidator, PluginBuildRunner buildRunner, Duration defaultTimeout,
			List<String> buildCommand) {
		this.hostEnvironment = Objects.requireNonNull(hostEnvironment, "hostEnvironment");
		this.installService = Objects.requireNonNull(installService, "installService");
		this.artifactValidator = Objects.requireNonNull(artifactValidator, "artifactValidator");
		this.buildRunner = Objects.requireNonNull(buildRunner, "buildRunner");
		if (defaultTimeout == null || defaultTimeout.isZero() || defaultTimeout.isNegative()) {
			throw new IllegalArgumentException("Timeout padrão de build deve ser positivo");
		}
		if (buildCommand == null || buildCommand.isEmpty()) {
			throw new IllegalArgumentException("Comando de build não pode ser vazio");
		}
		this.defaultTimeout = defaultTimeout;
		this.buildCommand = List.copyOf(buildCommand);
	}

	@Override
	public Path createWorkspace(String pluginId) {
		Path workspace = workspacePath(pluginId);
		if (Files.isSymbolicLink(workspace)) {
			throw new IllegalArgumentException("Workspace do plugin não pode ser um symlink: " + pluginId);
		}
		try {
			Files.createDirectories(workspace);
		} catch (IOException ex) {
			throw new UncheckedIOException("Não foi possível criar o workspace do plugin " + pluginId, ex);
		}
		return workspace;
	}

	@Override
	public Path openWorkspace(String pluginId) {
		Path workspace = workspacePath(pluginId);
		if (!Files.isDirectory(workspace) || Files.isSymbolicLink(workspace)) {
			throw new IllegalStateException("Workspace do plugin não encontrado: " + pluginId);
		}
		return workspace;
	}

	@Override
	public void writeFile(String pluginId, String relativePath, String content) {
		Objects.requireNonNull(content, "content");
		Path workspace = createWorkspace(pluginId);
		Path target = resolveSafe(workspace, relativePath);
		try {
			Path parent = target.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
				verifyInsideWorkspace(workspace, parent, relativePath);
			}
			Files.writeString(target, content, StandardCharsets.UTF_8);
		} catch (IOException ex) {
			throw new UncheckedIOException("Não foi possível gravar '" + relativePath + "'", ex);
		}
	}

	@Override
	public String readFile(String pluginId, String relativePath) {
		Path workspace = openWorkspace(pluginId);
		Path target = resolveSafe(workspace, relativePath);
		if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
			throw new IllegalStateException("Arquivo não encontrado no workspace: " + relativePath);
		}
		try {
			return Files.readString(target, StandardCharsets.UTF_8);
		} catch (IOException ex) {
			throw new UncheckedIOException("Não foi possível ler '" + relativePath + "'", ex);
		}
	}

	@Override
	public List<String> listFiles(String pluginId) {
		Path workspace = openWorkspace(pluginId);
		try (Stream<Path> files = Files.walk(workspace)) {
			List<String> relative = new ArrayList<>();
			files.filter(path -> !path.equals(workspace))
					.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
					.forEach(path -> relative.add(toRelativePath(workspace, path)));
			relative.sort(Comparator.naturalOrder());
			return List.copyOf(relative);
		} catch (IOException ex) {
			throw new UncheckedIOException("Não foi possível listar o workspace do plugin " + pluginId, ex);
		}
	}

	@Override
	public Path applyTemplate(String pluginId, String version) {
		String id = sanitizePluginId(pluginId);
		String semver = validateVersion(version);
		Path workspace = createWorkspace(id);
		String packageName = generatedPackage(id);
		String activatorClass = packageName + "." + ACTIVATOR_CLASS;

		writeFile(id, "pom.xml", pomTemplate(id, semver));
		writeFile(id, "src/main/resources/plugin.properties", descriptorTemplate(id, semver, activatorClass));
		writeFile(id, "src/main/java/" + packageName.replace('.', '/') + "/" + ACTIVATOR_CLASS + ".java",
				activatorTemplate(packageName));
		return workspace;
	}

	@Override
	public PluginBuildResult build(String pluginId, Duration timeout) {
		String id;
		try {
			id = sanitizePluginId(pluginId);
		} catch (IllegalArgumentException ex) {
			return PluginBuildResult.failure(PluginBuildErrorCode.INVALID_PLUGIN_ID, -1, "",
					ex.getMessage());
		}
		Duration effectiveTimeout = timeout == null ? defaultTimeout : timeout;
		if (effectiveTimeout.isZero() || effectiveTimeout.isNegative()) {
			throw new IllegalArgumentException("Timeout de build deve ser positivo");
		}

		Path workspace = workspacePath(id);
		if (!Files.isDirectory(workspace) || Files.isSymbolicLink(workspace)) {
			return PluginBuildResult.failure(PluginBuildErrorCode.WORKSPACE_NOT_FOUND, -1, "",
					"Workspace do plugin não encontrado: " + id);
		}

		PluginBuildExecution execution;
		try {
			execution = buildRunner.run(workspace, buildCommand, effectiveTimeout);
		} catch (RuntimeException ex) {
			return PluginBuildResult.failure(PluginBuildErrorCode.UNKNOWN, -1, "",
					"Falha inesperada ao executar o build: " + ex.getMessage());
		}
		String output = execution.output();
		if (execution.unavailable()) {
			return PluginBuildResult.failure(PluginBuildErrorCode.BUILD_TOOL_UNAVAILABLE, execution.exitCode(),
					output, firstNonBlank(execution.message(), "Executável de build não disponível"));
		}
		if (execution.timedOut()) {
			return PluginBuildResult.failure(PluginBuildErrorCode.BUILD_TIMEOUT, execution.exitCode(), output,
					firstNonBlank(execution.message(), "Build excedeu o timeout"));
		}
		if (execution.exitCode() != 0) {
			return PluginBuildResult.failure(PluginBuildErrorCode.BUILD_FAILED, execution.exitCode(), output,
					firstNonBlank(execution.message(), "Build falhou com código " + execution.exitCode()));
		}

		Path jar;
		try {
			jar = locateJar(workspace);
		} catch (RuntimeException ex) {
			return PluginBuildResult.failure(PluginBuildErrorCode.IO_ERROR, execution.exitCode(), output,
					"Não foi possível localizar o JAR gerado: " + firstNonBlank(ex.getMessage(), ex.getClass().getSimpleName()));
		}
		if (jar == null) {
			return PluginBuildResult.failure(PluginBuildErrorCode.JAR_NOT_FOUND, execution.exitCode(), output,
					"JAR do plugin não encontrado em target/");
		}

		try {
			PluginArtifactMetadata metadata = artifactValidator.validatePluginJar(jar);
			if (PluginVersion.tryParse(metadata.version()).isEmpty()) {
				return PluginBuildResult.failure(PluginBuildErrorCode.INVALID_ARTIFACT, execution.exitCode(), output,
						"plugin.version deve usar SemVer");
			}
		} catch (RuntimeException ex) {
			return PluginBuildResult.failure(PluginBuildErrorCode.INVALID_ARTIFACT, execution.exitCode(), output,
					"JAR gerado inválido: " + firstNonBlank(ex.getMessage(), ex.getClass().getSimpleName()));
		}

		PluginInspection inspection;
		try {
			inspection = installService.inspect(jar);
		} catch (RuntimeException ex) {
			return PluginBuildResult.failure(PluginBuildErrorCode.INSPECTION_FAILED, execution.exitCode(), output,
					"Falha ao inspecionar o JAR gerado: " + firstNonBlank(ex.getMessage(), ex.getClass().getSimpleName()));
		}
		boolean replaceableDuplicate = inspection != null && !inspection.issues().isEmpty()
				&& inspection.issues().stream()
						.allMatch(issue -> issue.code() == PluginInstallErrorCode.DUPLICATE_VERSION);
		if (inspection == null || (!inspection.isValid() && !replaceableDuplicate)) {
			String message = inspection == null
					? "Inspeção do JAR gerado não retornou resultado"
					: "JAR gerado reprovado na inspeção: " + inspection.issues().stream()
							.map(PluginInspection.Issue::message)
							.collect(Collectors.joining(" "));
			return PluginBuildResult.failure(PluginBuildErrorCode.INSPECTION_FAILED, execution.exitCode(), output,
					message);
		}
		if (PluginVersion.tryParse(inspection.version()).isEmpty()) {
			return PluginBuildResult.failure(PluginBuildErrorCode.INVALID_ARTIFACT, execution.exitCode(), output,
					"Versão inspecionada não é SemVer válida: " + inspection.version());
		}

		return PluginBuildResult.success(jar, execution.exitCode(), output);
	}

	private Path workspacePath(String pluginId) {
		String id = sanitizePluginId(pluginId);
		Path staging = hostEnvironment.getStagingDir().toAbsolutePath().normalize();
		Path workspace = staging.resolve(id).normalize();
		if (!workspace.startsWith(staging) || workspace.equals(staging)) {
			throw new IllegalArgumentException("Workspace fora do diretório de staging: " + pluginId);
		}
		return workspace;
	}

	private String sanitizePluginId(String pluginId) {
		try {
			return PluginUpdatePaths.sanitizePluginId(pluginId);
		} catch (RuntimeException ex) {
			throw new IllegalArgumentException("Id de plugin inválido: " + pluginId, ex);
		}
	}

	private String validateVersion(String version) {
		try {
			return PluginVersion.parse(version).toString();
		} catch (RuntimeException ex) {
			throw new IllegalArgumentException("Versão SemVer inválida: " + version, ex);
		}
	}

	private Path resolveSafe(Path workspace, String relativePath) {
		if (relativePath == null || relativePath.isBlank()) {
			throw new IllegalArgumentException("Caminho relativo não informado");
		}
		if (relativePath.indexOf('\0') >= 0
				|| relativePath.startsWith("/")
				|| relativePath.startsWith("\\")
				|| DRIVE_PREFIX.matcher(relativePath).matches()) {
			throw new IllegalArgumentException("Caminho absoluto não permitido no workspace: " + relativePath);
		}
		for (String segment : relativePath.split("[\\\\/]")) {
			if ("..".equals(segment)) {
				throw new IllegalArgumentException("Caminho com '..' não permitido no workspace: " + relativePath);
			}
		}
		Path relative;
		try {
			relative = Path.of(relativePath);
		} catch (InvalidPathException ex) {
			throw new IllegalArgumentException("Caminho inválido no workspace: " + relativePath, ex);
		}
		if (relative.isAbsolute()) {
			throw new IllegalArgumentException("Caminho absoluto não permitido no workspace: " + relativePath);
		}
		Path candidate = workspace.resolve(relative).normalize();
		if (!candidate.startsWith(workspace) || candidate.equals(workspace)) {
			throw new IllegalArgumentException("Caminho fora do workspace: " + relativePath);
		}
		verifyInsideWorkspace(workspace, candidate, relativePath);
		return candidate;
	}

	private void verifyInsideWorkspace(Path workspace, Path candidate, String relativePath) {
		try {
			Path current = workspace;
			for (Path part : workspace.relativize(candidate)) {
				current = current.resolve(part);
				if (Files.isSymbolicLink(current)) {
					throw new IllegalArgumentException("Symlink não permitido no workspace: " + relativePath);
				}
			}
			Path workspaceReal = workspace.toRealPath();
			Path existing = Files.exists(candidate, LinkOption.NOFOLLOW_LINKS) ? candidate : candidate.getParent();
			if (existing != null && Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
				Path existingReal = existing.toRealPath();
				if (!existingReal.startsWith(workspaceReal)) {
					throw new IllegalArgumentException("Caminho fora do workspace: " + relativePath);
				}
			}
		} catch (IOException ex) {
			throw new UncheckedIOException("Não foi possível validar o caminho '" + relativePath + "'", ex);
		}
	}

	private Path locateJar(Path workspace) {
		Path target = workspace.resolve("target");
		if (!Files.isDirectory(target)) {
			return null;
		}
		try (Stream<Path> files = Files.list(target)) {
			return files.filter(Files::isRegularFile)
					.filter(path -> isPluginJar(path.getFileName().toString()))
					.sorted(Comparator.comparingLong(DefaultPluginWorkspaceService::lastModified)
							.reversed()
							.thenComparing(path -> path.getFileName().toString()))
					.findFirst()
					.orElse(null);
		} catch (IOException ex) {
			throw new UncheckedIOException("Não foi possível procurar o JAR em target/", ex);
		}
	}

	private static boolean isPluginJar(String fileName) {
		return fileName.endsWith(".jar")
				&& !fileName.endsWith("-sources.jar")
				&& !fileName.endsWith("-javadoc.jar")
				&& !fileName.endsWith("-tests.jar")
				&& !fileName.startsWith("original-");
	}

	private static long lastModified(Path path) {
		try {
			return Files.getLastModifiedTime(path).toMillis();
		} catch (IOException ex) {
			return 0L;
		}
	}

	private static String toRelativePath(Path workspace, Path file) {
		return workspace.relativize(file).toString().replace(File.separatorChar, '/');
	}

	private static String generatedPackage(String pluginId) {
		StringBuilder segment = new StringBuilder();
		for (int i = 0; i < pluginId.length(); i++) {
			char c = pluginId.charAt(i);
			boolean valid = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
					|| (c >= '0' && c <= '9') || c == '_';
			segment.append(valid ? c : '_');
		}
		if (segment.length() == 0 || !Character.isJavaIdentifierStart(segment.charAt(0))) {
			segment.insert(0, '_');
		}
		return GENERATED_PACKAGE_PREFIX + "." + segment;
	}

	private static String pomTemplate(String pluginId, String version) {
		return """
				<?xml version="1.0" encoding="UTF-8"?>
				<project xmlns="http://maven.apache.org/POM/4.0.0"
				         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
				         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
				    <modelVersion>4.0.0</modelVersion>
				    <groupId>com.dsg.nexusmod.generated</groupId>
				    <artifactId>%s</artifactId>
				    <version>%s</version>
				    <packaging>jar</packaging>
				    <properties>
				        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
				        <maven.compiler.source>25</maven.compiler.source>
				        <maven.compiler.target>25</maven.compiler.target>
				        <maven.compiler.release>25</maven.compiler.release>
				    </properties>
				    <dependencies>
				        <dependency>
				            <groupId>org.pf4j</groupId>
				            <artifactId>pf4j</artifactId>
				            <version>3.13.0</version>
				        </dependency>
				    </dependencies>
				    <build>
				        <plugins>
				            <plugin>
				                <groupId>org.apache.maven.plugins</groupId>
				                <artifactId>maven-resources-plugin</artifactId>
				                <version>3.3.1</version>
				            </plugin>
				            <plugin>
				                <groupId>org.apache.maven.plugins</groupId>
				                <artifactId>maven-compiler-plugin</artifactId>
				                <version>3.16.0</version>
				                <configuration>
				                    <release>25</release>
				                </configuration>
				            </plugin>
				            <plugin>
				                <groupId>org.apache.maven.plugins</groupId>
				                <artifactId>maven-surefire-plugin</artifactId>
				                <version>3.5.4</version>
				            </plugin>
				            <plugin>
				                <groupId>org.apache.maven.plugins</groupId>
				                <artifactId>maven-jar-plugin</artifactId>
				                <version>3.5.1</version>
				            </plugin>
				        </plugins>
				    </build>
				</project>
				""".formatted(pluginId, version);
	}

	private static String descriptorTemplate(String pluginId, String version, String activatorClass) {
		return """
				plugin.id=%s
				plugin.version=%s
				plugin.class=%s
				plugin.provider=NexusMod Generated Plugin
				plugin.description=Plugin gerado pelo workspace do NexusMod
				""".formatted(pluginId, version, activatorClass);
	}

	private static String activatorTemplate(String packageName) {
		return """
				package %s;

				import org.pf4j.Plugin;

				public class %s extends Plugin {
				}
				""".formatted(packageName, ACTIVATOR_CLASS);
	}

	private static String firstNonBlank(String value, String fallback) {
		return value == null || value.isBlank() ? fallback : value;
	}
}
