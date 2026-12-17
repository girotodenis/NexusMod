package com.dsg.nexusmod.startup;

/**
 * Tarefa executada durante a inicialização, enquanto a splash screen ainda está
 * visível, para adiantar carregamentos necessários à primeira interação do
 * usuário.
 *
 * <p>Pode ser registrada diretamente no host
 * ({@code HostBootstrap#addStartupPreloadTask(StartupPreloadTask)}) ou
 * contribuída por um plugin por meio de {@link StartupPreloadProvider}. A
 * tarefa executa fora da EDT (thread de inicialização); o progresso é entregue
 * à EDT pelo host. Falhas são registradas em log e não impedem a conclusão da
 * inicialização.</p>
 *
 * @see StartupPreloadProvider
 * @see StartupProgress
 */
@FunctionalInterface
public interface StartupPreloadTask {

	/**
	 * Descrição exibida na splash screen enquanto a tarefa executa.
	 *
	 * @return descrição legível da tarefa
	 */
	default String description() {
		return getClass().getSimpleName();
	}

	/**
	 * Executa o carregamento prévio.
	 *
	 * @param progress canal para reportar o avanço da tarefa (0 a 100)
	 * @throws Exception se a tarefa falhar; o host registra a falha e segue
	 */
	void run(StartupProgress progress) throws Exception;
}
