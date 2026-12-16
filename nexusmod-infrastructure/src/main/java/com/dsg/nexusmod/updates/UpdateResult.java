package com.dsg.nexusmod.updates;

import java.util.List;

/**
 * Resultado de uma troca transacional de versão de plugin.
 *
 * <p>Descreve o desfecho de uma instalação, atualização ou rollback bem
 * sucedido: qual plugin foi alterado, de qual para qual versão, se o plugin
 * ficou iniciado após a troca e quais versões de backup estão disponíveis para
 * eventual rollback.</p>
 *
 * @param pluginId         id do plugin alterado
 * @param previousVersion  versão anterior (pode ser {@code null} em uma
 *                         instalação inicial)
 * @param newVersion       versão instalada após a operação
 * @param wasStarted       indica se o plugin foi iniciado ao final da troca
 * @param rollbackVersions lista imutável de versões de backup disponíveis
 */
public record UpdateResult(
        String pluginId,
        String previousVersion,
        String newVersion,
        boolean wasStarted,
        List<String> rollbackVersions) {

    /**
     * Normaliza a lista de versões de rollback: {@code null} vira lista vazia
     * e qualquer lista recebida é copiada de forma imutável.
     */
    public UpdateResult {
        rollbackVersions = rollbackVersions == null ? List.of() : List.copyOf(rollbackVersions);
    }
}
