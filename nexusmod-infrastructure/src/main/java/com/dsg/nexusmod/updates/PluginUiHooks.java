package com.dsg.nexusmod.updates;

/**
 * Pontos de integração da UI durante a troca de versão de um plugin.
 *
 * <p>{@link PluginInstaller} invoca estes ganchos ao redor da substituição do
 * JAR em {@code plugins/}: {@link #beforeReplace(String)} antes de parar e
 * remover o bundle antigo e {@link #afterReplace(String)} após a instalação
 * bem-sucedida do novo bundle. A implementação padrão {@link #NOOP} não faz
 * nada, permitindo que o núcleo de atualização funcione sem UI (testes ou
 * execução headless). As implementações da UI devem evitar bloqueios na EDT e
 * apenas agendar qualquer atualização visual necessária.</p>
 */
public interface PluginUiHooks {

    /** Instância sem efeito, reutilizada por {@link #noop()}. */
    PluginUiHooks NOOP = new PluginUiHooks() {
    };

    /**
     * Chamado antes de remover/substituir o JAR do plugin. A implementação
     * padrão não faz nada.
     *
     * @param pluginId id do plugin cuja versão será substituída
     */
    default void beforeReplace(String pluginId) {
    }

    /**
     * Chamado após a substituição do JAR do plugin ter sido concluída com
     * sucesso. A implementação padrão não faz nada.
     *
     * @param pluginId id do plugin que acabou de ser substituído
     */
    default void afterReplace(String pluginId) {
    }

    /**
     * Retorna a implementação sem efeito.
     *
     * @return a instância constante {@link #NOOP}
     */
    static PluginUiHooks noop() {
        return NOOP;
    }
}
