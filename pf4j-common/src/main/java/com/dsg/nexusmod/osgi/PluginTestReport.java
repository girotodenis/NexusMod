package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Relatório estruturado da execução do harness de teste de um plugin.
 */
public record PluginTestReport(
		boolean success,
		String pluginId,
		String version,
		Path jarPath,
		boolean installedByTest,
		List<PluginTestStep> steps,
		String logs,
		Duration duration,
		String summary) {

	public PluginTestReport {
		steps = steps == null ? List.of() : List.copyOf(steps);
		logs = logs == null ? "" : logs;
		duration = duration == null || duration.isNegative() ? Duration.ZERO : duration;
		summary = summary == null ? "" : summary;
	}

	public Optional<PluginTestStep> failedStep() {
		return steps.stream().filter(PluginTestStep::failed).findFirst();
	}

	public Optional<PluginTestStep> step(String name) {
		if (name == null) {
			return Optional.empty();
		}
		return steps.stream().filter(step -> name.equals(step.name())).findFirst();
	}

	public boolean hasStep(String name) {
		return step(name).isPresent();
	}
}
