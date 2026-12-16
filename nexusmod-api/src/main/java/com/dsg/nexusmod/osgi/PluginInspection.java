package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Resultado da inspeção de um jar de plugin, sem carregá-lo no
 * {@code PluginManager}.
 */
public record PluginInspection(
		Path jarPath,
		String pluginId,
		String version,
		String pluginClass,
		String description,
		String provider,
		String requires,
		List<Dependency> dependencies,
		List<Issue> issues) {

	public PluginInspection {
		dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
		issues = issues == null ? List.of() : List.copyOf(issues);
	}

	public boolean isValid() {
		return issues.isEmpty();
	}

	public static PluginInspection invalid(Path jarPath, Issue... issues) {
		return new PluginInspection(jarPath, null, null, null, null, null, null, List.of(),
				issues == null ? List.of() : List.of(issues));
	}

	public record Dependency(String pluginId, String versionSupport, boolean optional) {
	}

	public record Issue(PluginInstallErrorCode code, String message) {

		public Issue {
			Objects.requireNonNull(code, "code");
			Objects.requireNonNull(message, "message");
		}
	}
}
