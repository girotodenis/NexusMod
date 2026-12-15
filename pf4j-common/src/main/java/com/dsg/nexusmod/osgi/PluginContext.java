package com.dsg.nexusmod.osgi;

/**
 * Mantém o plugin atualmente em execução na thread corrente. Usado pela base
 * para associar automaticamente itens de menu, controllers e listeners ao
 * plugin que os registrou, sem exigir que o desenvolvedor passe o id do plugin
 * em cada chamada.
 */
public final class PluginContext {

	private static final ThreadLocal<Plugin> CURRENT = new ThreadLocal<>();

	private PluginContext() {
	}

	public static Plugin current() {
		return CURRENT.get();
	}

	public static void set(Plugin plugin) {
		CURRENT.set(plugin);
	}

	public static void clear() {
		CURRENT.remove();
	}
}
