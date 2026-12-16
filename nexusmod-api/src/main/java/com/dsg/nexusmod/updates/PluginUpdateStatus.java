package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.util.List;

/**
 * Snapshot do estado de atualização de um plugin.
 *
 * <p>Produzido pelo {@link PluginUpdateService} após consultas ao catálogo e
 * entregue aos listeners registrados e a
 * {@link PluginUpdateService#statusOf(String)}. Record imutável e seguro para
 * leitura entre threads.</p>
 *
 * @param pluginId         identificador do plugin
 * @param installedVersion versão atualmente instalada; pode ser {@code null}
 *                         se o plugin não estiver instalado
 * @param latestVersion    versão mais recente disponível no catálogo; pode ser
 *                         {@code null}
 * @param updateAvailable  {@code true} se a versão do catálogo é mais nova que
 *                         a instalada
 * @param canRollback      {@code true} se há versão anterior para rollback
 * @param rollbackVersions versões disponíveis para rollback; nunca
 *                         {@code null} (lista imutável)
 * @param release          release do catálogo correspondente à versão mais
 *                         recente, quando disponível
 * @param lastCheckedAt    instante da última verificação bem-sucedida
 * @param error            mensagem de erro da última verificação, se houver
 * @see PluginUpdateService
 * @see PluginRelease
 */
public record PluginUpdateStatus(
        String pluginId,
        String installedVersion,
        String latestVersion,
        boolean updateAvailable,
        boolean canRollback,
        List<String> rollbackVersions,
        PluginRelease release,
        Instant lastCheckedAt,
        String error) {

    /**
     * Normaliza a lista de versões de rollback para uma lista imutável,
     * substituindo {@code null} por lista vazia.
     */
    public PluginUpdateStatus {
        rollbackVersions = rollbackVersions == null ? List.of() : List.copyOf(rollbackVersions);
    }
}
