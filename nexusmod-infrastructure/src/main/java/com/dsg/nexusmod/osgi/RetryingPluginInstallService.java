package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decorator de {@link PluginInstallService} com retry para falhas transitórias
 * de runtime lançadas pelo serviço real.
 */
public class RetryingPluginInstallService implements PluginInstallService {

	private static final Logger log = LoggerFactory.getLogger(RetryingPluginInstallService.class);

	private final PluginInstallService delegate;
	private final int maxAttempts;
	private final long backoffMillis;

	public RetryingPluginInstallService(PluginInstallService delegate) {
		this(delegate, 3, 50L);
	}

	public RetryingPluginInstallService(PluginInstallService delegate, int maxAttempts, long backoffMillis) {
		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.maxAttempts = Math.max(1, maxAttempts);
		this.backoffMillis = Math.max(0L, backoffMillis);
	}

	@Override
	public PluginInspection inspect(Path jarPath) {
		return retry("inspect", () -> delegate.inspect(jarPath));
	}

	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		return retry("install", () -> delegate.install(jarPath, options));
	}

	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		return retry("uninstall", () -> delegate.uninstall(pluginId));
	}

	private <T> T retry(String operation, java.util.function.Supplier<T> call) {
		RuntimeException last = null;
		for (int attempt = 1; attempt <= maxAttempts; attempt++) {
			try {
				return call.get();
			} catch (RuntimeException e) {
				last = e;
				if (attempt == maxAttempts) {
					break;
				}
				log.warn("Falha em {} (tentativa {}/{}): {}", operation, attempt, maxAttempts, e.getMessage());
				sleep(backoffMillis * attempt);
			}
		}
		throw last;
	}

	private static void sleep(long millis) {
		if (millis <= 0) {
			return;
		}
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Retry interrompido", e);
		}
	}
}
