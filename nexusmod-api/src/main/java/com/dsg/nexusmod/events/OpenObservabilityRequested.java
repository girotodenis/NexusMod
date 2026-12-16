package com.dsg.nexusmod.events;

/**
 * Solicita ao host a abertura (ou alternância) do painel de observabilidade.
 *
 * <p>Evento sem carga útil consumido pela apresentação; ao recebê-lo, o host
 * abre ou fecha o painel lateral flutuante com métricas da JVM e do runtime de
 * plugins.</p>
 *
 * @see EventBus
 */
public record OpenObservabilityRequested() {
}
