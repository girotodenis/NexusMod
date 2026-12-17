package com.dsg.nexusmod.startup;

import java.util.List;

import org.pf4j.ExtensionPoint;

/**
 * Ponto de extensão para plugins que desejam contribuir tarefas de
 * pré-carregamento durante a splash screen de inicialização.
 *
 * <p>O host coleta as tarefas quando o plugin é carregado e as executa depois
 * de todos os plugins e do tema salvo estarem aplicados, ainda antes de exibir
 * a janela principal. Tarefas que falham são registradas em log sem impedir o
 * boot dos demais plugins.</p>
 *
 * @see StartupPreloadTask
 */
public interface StartupPreloadProvider extends ExtensionPoint {

	/**
	 * Devolve as tarefas de pré-carregamento contribuídas por este plugin.
	 *
	 * @return lista de tarefas; vazia ou {@code null} se nenhuma
	 */
	List<StartupPreloadTask> preloadTasks();
}
