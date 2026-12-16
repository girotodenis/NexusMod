package com.dsg.nexusmod.osgi;

/**
 * Escopo de vida de um plugin carregado pelo host. A sessão é aberta no
 * carregamento e fechada no dispose/unload.
 */
public interface PluginScope extends AutoCloseable {

	PluginSession session();

	@Override
	void close();
}
