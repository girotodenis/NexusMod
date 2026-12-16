package com.dsg.nexusmod.osgi.pf4j;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Properties;

import org.pf4j.PluginManager;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInspection;

import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.normalizePath;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.readPluginProperties;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.trimToNull;

/**
 * Resolve e valida as dependências obrigatórias/opcionais de um plugin.
 */
public class PluginDependencyResolver {

	private static final Logger log = LoggerFactory.getLogger(PluginDependencyResolver.class);

	private final PluginManager pluginManager;
	private final HostEnvironment hostEnvironment;

	public PluginDependencyResolver(PluginManager pluginManager, HostEnvironment hostEnvironment) {
		this.pluginManager = pluginManager;
		this.hostEnvironment = hostEnvironment;
	}

	public void resolveIssues(String pluginId, Path currentJar, List<PluginInspection.Dependency> dependencies,
			List<PluginInspection.Issue> issues) {
		for (PluginInspection.Dependency dependency : dependencies) {
			if (pluginId != null && pluginId.equals(dependency.pluginId())) {
				issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
						"Plugin não pode depender de si mesmo ('" + pluginId + "')."));
				continue;
			}
			String dependencyVersion = findDependencyVersion(dependency.pluginId(), currentJar);
			if (dependencyVersion == null) {
				if (!dependency.optional()) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.DEPENDENCY_MISSING,
							"Dependência obrigatória '" + dependency.pluginId() + "' não encontrada."));
				}
				continue;
			}
			if (dependency.versionSupport() != null && !dependency.versionSupport().isBlank()
					&& !"*".equals(dependency.versionSupport())) {
				try {
					if (!pluginManager.getVersionManager().checkVersionConstraint(dependencyVersion,
							dependency.versionSupport())) {
						issues.add(new PluginInspection.Issue(PluginInstallErrorCode.DEPENDENCY_VERSION_MISMATCH,
								"Dependência '" + dependency.pluginId() + "' exige "
										+ dependency.versionSupport() + ", versão disponível " + dependencyVersion + "."));
					}
				} catch (RuntimeException e) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
							"Restrição de versão inválida para dependência '" + dependency.pluginId()
									+ "': " + dependency.versionSupport()));
				}
			}
		}
	}

	public String findDependencyVersion(String dependencyId, Path currentJar) {
		PluginWrapper loaded = pluginManager.getPlugin(dependencyId);
		if (loaded != null) {
			return Objects.toString(loaded.getDescriptor().getVersion(), "");
		}
		File[] files = hostEnvironment.getPluginsDir().toFile()
				.listFiles((dir, name) -> name.endsWith(".jar"));
		if (files == null) {
			return null;
		}
		Path current = normalizePath(currentJar);
		for (File file : files) {
			Path candidate = file.toPath().toAbsolutePath().normalize();
			if (candidate.equals(current)) {
				continue;
			}
			try {
				Properties props = readPluginProperties(candidate);
				if (dependencyId.equals(trimToNull(props.getProperty("plugin.id")))) {
					return Objects.toString(trimToNull(props.getProperty("plugin.version")), "");
				}
			} catch (IOException e) {
				log.trace("Ignorando arquivo que não é plugin ao procurar dependência: {}", file.getName());
			}
		}
		return null;
	}
}
