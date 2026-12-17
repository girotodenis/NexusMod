package com.dsg.nexusmod.startup;

/**
 * Canal de progresso entregue às tarefas de pré-carregamento durante a
 * inicialização da aplicação.
 *
 * <p>Os valores de percentual representam o avanço dentro da tarefa corrente
 * (0 a 100). Um valor negativo indica apenas uma atualização de mensagem, sem
 * avanço explícito do progresso.</p>
 */
@FunctionalInterface
public interface StartupProgress {

	/**
	 * Reporta o progresso da tarefa de pré-carregamento.
	 *
	 * @param percent percentual de 0 a 100 dentro da tarefa, ou valor negativo
	 *                para atualizar apenas a mensagem exibida
	 * @param message mensagem de status exibida na splash screen; pode ser nula
	 */
	void report(int percent, String message);

	/**
	 * Atualiza apenas a mensagem de status da splash screen.
	 *
	 * @param message mensagem de status; pode ser nula
	 */
	default void report(String message) {
		report(-1, message);
	}
}
