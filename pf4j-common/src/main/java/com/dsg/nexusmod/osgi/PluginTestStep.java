package com.dsg.nexusmod.osgi;

import java.time.Duration;
import java.util.Objects;

/**
 * Resultado observável de um passo do harness de teste de plugins.
 */
public record PluginTestStep(String name, PluginTestStepStatus status, Duration duration, String message) {

	public static final String INSPECT = "INSPECT";
	public static final String INSTALL = "INSTALL";
	public static final String START = "START";
	public static final String SELF_TEST = "SELF_TEST";
	public static final String CLEANUP = "CLEANUP";
	public static final String LOGS = "LOGS";
	public static final String SELF_TEST_PREFIX = "SELF_TEST:";

	public PluginTestStep {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(status, "status");
		duration = duration == null || duration.isNegative() ? Duration.ZERO : duration;
		message = message == null ? "" : message;
	}

	public boolean failed() {
		return status == PluginTestStepStatus.FAILED || status == PluginTestStepStatus.TIMED_OUT;
	}

	public static PluginTestStep passed(String name, Duration duration, String message) {
		return new PluginTestStep(name, PluginTestStepStatus.PASSED, duration, message);
	}

	public static PluginTestStep failed(String name, Duration duration, String message) {
		return new PluginTestStep(name, PluginTestStepStatus.FAILED, duration, message);
	}

	public static PluginTestStep timedOut(String name, Duration duration, String message) {
		return new PluginTestStep(name, PluginTestStepStatus.TIMED_OUT, duration, message);
	}

	public static PluginTestStep skipped(String name, Duration duration, String message) {
		return new PluginTestStep(name, PluginTestStepStatus.SKIPPED, duration, message);
	}
}
