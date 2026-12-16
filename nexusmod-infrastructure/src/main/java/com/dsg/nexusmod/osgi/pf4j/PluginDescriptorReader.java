package com.dsg.nexusmod.osgi.pf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import org.pf4j.PluginDependency;
import org.pf4j.PluginManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInspection;

/**
 * Leitura e validação do descritor {@code plugin.properties} de um JAR.
 */
public class PluginDescriptorReader {

	private static final Logger log = LoggerFactory.getLogger(PluginDescriptorReader.class);

	private final PluginManager pluginManager;
	private final PluginDependencyResolver dependencyResolver;

	public PluginDescriptorReader(PluginManager pluginManager, PluginDependencyResolver dependencyResolver) {
		this.pluginManager = pluginManager;
		this.dependencyResolver = dependencyResolver;
	}

	public PluginInspection inspect(Path jarPath) {
		Path normalized = normalizePath(jarPath);
		if (jarPath == null) {
			return PluginInspection.invalid(null,
					new PluginInspection.Issue(PluginInstallErrorCode.INVALID_PATH, "Caminho do plugin não informado."));
		}
		if (!Files.exists(jarPath)) {
			return PluginInspection.invalid(normalized, new PluginInspection.Issue(
					PluginInstallErrorCode.INVALID_PATH, "Arquivo do plugin não encontrado: " + jarPath));
		}
		if (!Files.isRegularFile(jarPath)) {
			return PluginInspection.invalid(normalized, new PluginInspection.Issue(
					PluginInstallErrorCode.INVALID_PATH, "Caminho do plugin não é um arquivo: " + jarPath));
		}
		if (!Files.isReadable(jarPath)) {
			return PluginInspection.invalid(normalized, new PluginInspection.Issue(
					PluginInstallErrorCode.INVALID_PATH, "Arquivo do plugin não pode ser lido: " + jarPath));
		}

		Properties props;
		try {
			props = readPluginProperties(normalized);
		} catch (IOException e) {
			return PluginInspection.invalid(normalized,
					new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR, e.getMessage()));
		}

		List<PluginInspection.Issue> issues = new ArrayList<>();
		String pluginId = trimToNull(props.getProperty("plugin.id"));
		String version = trimToNull(props.getProperty("plugin.version"));
		String pluginClass = trimToNull(props.getProperty("plugin.class"));
		String description = props.getProperty("plugin.description");
		String provider = props.getProperty("plugin.provider");
		String requires = trimToNull(props.getProperty("plugin.requires"));

		if (pluginId == null) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.id é obrigatório."));
		} else if (pluginId.chars().anyMatch(Character::isWhitespace)) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.id não pode conter espaços."));
		}
		if (version == null) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.version é obrigatório."));
		} else if (!isValidVersion(version)) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.version inválido ('" + version + "'); use versão semântica (ex.: 1.0.0)."));
		}
		if (pluginClass == null) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.class é obrigatório."));
		}

		if (requires != null) {
			String hostVersion = pluginManager.getSystemVersion();
			try {
				if (hostVersion == null || hostVersion.isBlank()) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.HOST_INCOMPATIBLE,
							"Não foi possível verificar plugin.requires '" + requires + "': versão do host desconhecida."));
				} else if (!pluginManager.getVersionManager().checkVersionConstraint(hostVersion, requires)) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.HOST_INCOMPATIBLE,
							"Plugin exige host " + requires + ", versão atual " + hostVersion + "."));
				}
			} catch (RuntimeException e) {
				issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
						"plugin.requires inválido ('" + requires + "'): " + describeFailure(e)));
			}
		}

		List<PluginInspection.Dependency> dependencies = new ArrayList<>();
		String rawDependencies = props.getProperty("plugin.dependencies");
		if (rawDependencies != null && !rawDependencies.isBlank()) {
			for (String token : rawDependencies.split(",")) {
				String raw = token.trim();
				if (raw.isEmpty()) {
					continue;
				}
				PluginDependency parsed;
				try {
					parsed = new PluginDependency(raw);
				} catch (RuntimeException e) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
							"Dependência inválida em plugin.dependencies: '" + raw + "'."));
					continue;
				}
				String dependencyId = trimToNull(parsed.getPluginId());
				if (dependencyId == null) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
							"Dependência sem plugin.id em plugin.dependencies: '" + raw + "'."));
					continue;
				}
				dependencies.add(new PluginInspection.Dependency(dependencyId,
						parsed.getPluginVersionSupport(), parsed.isOptional()));
			}
		}

		if (dependencyResolver != null) {
			dependencyResolver.resolveIssues(pluginId, normalized, dependencies, issues);
		}

		if (pluginId != null && version != null) {
			org.pf4j.PluginWrapper existing = pluginManager.getPlugin(pluginId);
			if (existing != null && java.util.Objects.equals(version, existing.getDescriptor().getVersion())
					&& !isSamePath(existing.getPluginPath(), normalized)) {
				issues.add(new PluginInspection.Issue(PluginInstallErrorCode.DUPLICATE_VERSION,
						"Plugin '" + pluginId + "' versão " + version + " já está instalado a partir de "
								+ existing.getPluginPath() + "; desinstale-o ou incremente plugin.version."));
			}
		}

		return new PluginInspection(normalized, pluginId, version, pluginClass, description, provider, requires,
				dependencies, issues);
	}

	private boolean isValidVersion(String version) {
		try {
			pluginManager.getVersionManager().compareVersions(version, "0.0.0");
			return true;
		} catch (RuntimeException e) {
			return false;
		}
	}

	public String readHomepage(Path pluginPath) {
		if (pluginPath == null) {
			return null;
		}
		try {
			if (Files.isDirectory(pluginPath)) {
				Path descriptor = pluginPath.resolve("plugin.properties");
				if (!Files.isRegularFile(descriptor)) {
					return null;
				}
				try (InputStream in = Files.newInputStream(descriptor)) {
					Properties properties = new Properties();
					properties.load(in);
					return trimToNull(properties.getProperty("plugin.homepage"));
				}
			}
			return trimToNull(readPluginProperties(pluginPath).getProperty("plugin.homepage"));
		} catch (Exception e) {
			log.trace("Não foi possível ler plugin.homepage de {}", pluginPath, e);
			return null;
		}
	}

	public static Properties readPluginProperties(Path jarPath) throws IOException {
		try (JarFile jarFile = new JarFile(jarPath.toFile())) {
			JarEntry entry = jarFile.getJarEntry("plugin.properties");
			if (entry == null) {
				throw new IOException("plugin.properties não encontrado no JAR: " + jarPath.getFileName());
			}
			try (InputStream inputStream = jarFile.getInputStream(entry)) {
				Properties properties = new Properties();
				properties.load(inputStream);
				return properties;
			}
		} catch (java.util.zip.ZipException e) {
			throw new IOException("Arquivo não é um JAR válido: " + jarPath.getFileName(), e);
		}
	}

	public static Properties getPluginProperties(Path pluginPath) {
		try {
			return readPluginProperties(pluginPath);
		} catch (Exception e) {
			throw new RuntimeException("não é um plugin", e);
		}
	}

	static Path normalizePath(Path path) {
		return path == null ? null : path.toAbsolutePath().normalize();
	}

	static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	static boolean isSamePath(Path first, Path second) {
		if (first == null || second == null) {
			return false;
		}
		Path a = normalizePath(first);
		Path b = normalizePath(second);
		if (a.equals(b)) {
			return true;
		}
		try {
			return Files.exists(a) && Files.exists(b) && Files.isSameFile(a, b);
		} catch (IOException e) {
			return false;
		}
	}

	static String describeFailure(Throwable t) {
		String message = t.getMessage();
		if ((message == null || message.isBlank()) && t.getCause() != null) {
			message = t.getCause().getMessage();
		}
		if (message == null || message.isBlank()) {
			message = t.getClass().getSimpleName();
		}
		return message;
	}
}
