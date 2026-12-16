package com.dsg.nexusmod.osgi;

/**
 * Escopo de vida de um plugin carregado pelo host. A sessão é aberta no
 * carregamento e fechada no dispose/unload.
 *
 * <p>Agrupa o {@link PluginSession} do plugin e representa a unidade de
 * limpeza: ao fechar o escopo, a sessão é encerrada e seus atributos são
 * descartados, evitando vazamento de estado entre carregamentos/versões.</p>
 *
 * <p>Ao ser fechado, {@link #close()} deve ser idempotente e liberar recursos
 * associados ao plugin. Fechar o escopo implica fechar a sessão retornada por
 * {@link #session()}.</p>
 *
 * @see PluginSession
 * @see SimplePluginScope
 * @see PluginServices#scope()
 */
public interface PluginScope extends AutoCloseable {

	/**
	 * Retorna a sessão de estado compartilhado do plugin.
	 *
	 * @return sessão do plugin; não deve ser {@code null}
	 */
	PluginSession session();

	/**
	 * Fecha o escopo e encerra a sessão associada, descartando seus atributos.
	 *
	 * <p>Chamado pelo host no dispose/unload do plugin. A operação deve ser
	 * idempotente.</p>
	 */
	@Override
	void close();
}
