package com.dsg.nexusmod.rpc;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.json.JsonObject;

/**
 * Notificação one-way genérica entre plugins, publicada no {@link EventBus}.
 *
 * <p>O {@code topic} identifica o assunto (ex.: {@code "oauth.state.changed"})
 * e o {@code payload} é um {@link JsonObject} imutável interpretado por quem
 * assina o tópico. O {@link EventBus} do host entrega de forma síncrona na
 * thread do publicador; eventos de outro tipo/classe são filtrados pelo
 * host.</p>
 *
 * @param topic   tópico da notificação; obrigatório e não vazio
 * @param payload dados da notificação; {@code null} é normalizado para
 *                {@link JsonObject#empty()}
 */
public record PluginNotification(
        String topic,
        JsonObject payload) {

    public PluginNotification {
        RpcArguments.requireText(topic, "topic");
        payload = RpcArguments.payloadOrEmpty(payload);
    }
}
