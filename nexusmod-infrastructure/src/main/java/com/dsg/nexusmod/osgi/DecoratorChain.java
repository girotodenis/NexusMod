package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.updates.LoggingPluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.RetryingPluginUpdateService;

/**
 * Monta a cadeia padrão de decorators {@code Retrying -> Logging -> real}.
 */
public final class DecoratorChain {

	private DecoratorChain() {
	}

	public static PluginInstallService wrap(PluginInstallService real) {
		return new RetryingPluginInstallService(new LoggingPluginInstallService(real));
	}

	public static PluginUpdateService wrap(PluginUpdateService real) {
		return new RetryingPluginUpdateService(new LoggingPluginUpdateService(real));
	}
}
