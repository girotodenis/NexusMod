package com.dsg.nexusmod.osgi;

/**
 * Fonte de {@link PluginServices} por plugin e ponte de injeção/configuração de
 * instâncias de extensão (via anotações @Inject/@OnInit/@OnDispose).
 * <p>
 * O host (ver {@code HostPluginServicesFactory}) implementa este contrato para
 * entregar a cada plugin um conjunto de serviços que nunca retorna
 * {@code null} ({@link PluginServices#unitOfWork()}, configurações, barramento
 * de eventos, ambiente, instalador, atualizações e escopo). As extensões
 * descobertas pelo framework são então configuradas (injeção de dependências e
 * chamada de métodos de inicialização) e, no descarregamento, descartadas.
 * <p>
 * As operações de configuração e descarte de extensão são delegadas pelo host
 * ao container de DI ({@code ApplicationComposer}).
 *
 * @see PluginServices
 * @see PluginScope
 */
public interface PluginServicesProvider {

	/**
	 * Obtém os serviços associados ao plugin informado, criando ou reutilizando
	 * o escopo ativo do plugin.
	 *
	 * @param plugin plugin para o qual os serviços serão entregues; pode ser
	 *               {@code null}, caso em que um escopo para identificador vazio
	 *               é usado
	 * @return visão de {@link PluginServices} vinculada ao escopo do plugin,
	 *         nunca {@code null}
	 */
	PluginServices servicesFor(Plugin plugin);

	/**
	 * Configura uma instância de extensão recém-criada, aplicando injeção de
	 * dependências e executando seus métodos de inicialização.
	 * <p>
	 * A implementação padrão não faz nada.
	 *
	 * @param extension instância da extensão a configurar
	 * @param services  serviços do plugin disponíveis para injeção
	 */
	default void configureExtension(Object extension, PluginServices services) {
	}

	/**
	 * Descarta uma instância de extensão, executando seus métodos de
	 * finalização e liberando recursos associados.
	 * <p>
	 * A implementação padrão não faz nada.
	 *
	 * @param extension instância da extensão a descartar
	 */
	default void disposeExtension(Object extension) {
	}

	/**
	 * Libera o escopo mantido para um plugin, tipicamente durante o unload ou a
	 * desinstalação.
	 * <p>
	 * A implementação padrão não faz nada.
	 *
	 * @param pluginId identificador do plugin cujo escopo será liberado; pode
	 *                 ser {@code null}
	 */
	default void release(String pluginId) {
	}
}
