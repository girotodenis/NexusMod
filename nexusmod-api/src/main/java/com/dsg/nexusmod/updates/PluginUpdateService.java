package com.dsg.nexusmod.updates;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Serviço de atualização online de plugins do host.
 *
 * <p>Consulta o catálogo XML publicado em hospedagem estática (por exemplo,
 * GitHub Pages), compara versões instaladas, baixa e valida artefatos
 * (tamanho e SHA-256), instala atualizações com backup/rollback e permite
 * voltar a versões anteriores. Todas as operações de rede são assíncronas via
 * {@link java.util.concurrent.CompletableFuture}.</p>
 *
 * <p>Disponível aos plugins em
 * {@link com.dsg.nexusmod.osgi.PluginServices#updates()}. Quando o serviço real
 * ainda não foi montado, é usada uma implementação neutra
 * ({@link DisabledPluginUpdateService}). Listeners registrados recebem
 * {@link PluginUpdateStatus} atualizados; a implementação concreta garante
 * execução em threads de background e notificação segura para a UI.</p>
 *
 * @see PluginUpdateStatus
 * @see DownloadProgress
 * @see PluginUpdateException
 * @see DisabledPluginUpdateService
 */
public interface PluginUpdateService extends AutoCloseable {

    /**
     * Retorna a URL padrão do catálogo de plugins configurada pelo host.
     *
     * @return URL padrão do catálogo; pode ser vazia se não configurada
     */
    String defaultCatalogUrl();

    /**
     * Retorna a URL atualmente configurada do catálogo.
     *
     * @return URL do catálogo em uso
     */
    String getCatalogUrl();

    /**
     * Define a URL do catálogo a ser consultada nas próximas verificações.
     *
     * @param url URL do catálogo (normalmente HTTPS)
     */
    void setCatalogUrl(String url);

    /**
     * Inicia o serviço, agendando a verificação inicial e as verificações
     * periódicas de atualizações.
     */
    void start();

    /**
     * Dispara uma verificação de atualizações no catálogo.
     *
     * @param manual {@code true} quando acionada pelo usuário (pode exibir
     *               feedback/progresso), {@code false} para verificação
     *               automática/em background
     * @return futuro concluído quando a consulta ao catálogo terminar
     */
    CompletableFuture<Void> checkForUpdates(boolean manual);

    /**
     * Retorna o último status de atualização conhecido de um plugin.
     *
     * @param pluginId identificador do plugin
     * @return status conhecido ou {@code null} se ainda não verificado
     */
    PluginUpdateStatus statusOf(String pluginId);

    /**
     * Retorna o último status conhecido de todos os plugins monitorados.
     *
     * @return mapa imutável pluginId -&gt; status; vazio se nenhum
     */
    Map<String, PluginUpdateStatus> statuses();

    /**
     * Registra um listener de mudanças de status de atualização.
     *
     * @param listener consumidor notificado a cada status atualizado
     */
    void addListener(Consumer<PluginUpdateStatus> listener);

    /**
     * Remove um listener previamente registrado.
     *
     * @param listener consumidor a remover
     */
    void removeListener(Consumer<PluginUpdateStatus> listener);

    /**
     * Atualiza um plugin para a versão mais recente do catálogo.
     *
     * @param pluginId identificador do plugin
     * @param progress consumidor opcional de progresso de download
     * @return futuro cuja falha é tipicamente uma {@link PluginUpdateException}
     */
    CompletableFuture<Void> update(String pluginId, Consumer<DownloadProgress> progress);

    /**
     * Instala um plugin ainda não instalado diretamente a partir do catálogo.
     *
     * @param pluginId identificador do plugin
     * @param progress consumidor opcional de progresso de download
     * @return futuro cuja falha é tipicamente uma {@link PluginUpdateException}
     */
    CompletableFuture<Void> install(String pluginId, Consumer<DownloadProgress> progress);

    /**
     * Restaura um plugin para uma versão anterior disponível localmente.
     *
     * @param pluginId      identificador do plugin
     * @param targetVersion versão alvo do rollback
     * @return futuro cuja falha é tipicamente uma {@link PluginUpdateException}
     */
    CompletableFuture<Void> rollback(String pluginId, String targetVersion);

    /**
     * Lista as versões anteriores disponíveis para rollback de um plugin.
     *
     * @param pluginId identificador do plugin
     * @return lista de versões em formato texto; vazia se não houver backups
     */
    List<String> rollbackVersions(String pluginId);

    /**
     * Encerra o serviço, cancelando tarefas agendadas e liberando recursos.
     *
     * <p>Implementação de {@link AutoCloseable}; deve ser idempotente.</p>
     */
    @Override
    void close();
}
