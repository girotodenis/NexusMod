package com.dsg.nexusmod.rpc;

import com.dsg.nexusmod.events.EventBus;

/**
 * Evento genérico de disponibilidade de uma capability oferecida por um
 * provedor de plugin, publicado no {@link EventBus}.
 *
 * <p>Permite que consumidores saibam se um provedor está presente/ativo
 * (ex.: {@code capability = "oauth.session"}, {@code providerId = "keycloak"})
 * sem depender de classes do plugin provedor. O {@link EventBus} do host
 * entrega de forma síncrona na thread do publicador; eventos de outro
 * tipo/classe são filtrados pelo host.</p>
 *
 * @param capability capability afetada; obrigatória e não vazia
 * @param providerId identificador do provedor (ex.: {@code "keycloak"});
 *                   obrigatório e não vazio
 * @param available  {@code true} se o provedor está disponível; {@code false}
 *                   caso contrário
 */
public record PluginCapabilityChanged(
        String capability,
        String providerId,
        boolean available) {

    public PluginCapabilityChanged {
        RpcArguments.requireText(capability, "capability");
        RpcArguments.requireText(providerId, "providerId");
    }
}
