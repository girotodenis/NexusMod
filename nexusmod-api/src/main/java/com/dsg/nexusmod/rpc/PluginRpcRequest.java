package com.dsg.nexusmod.rpc;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.json.JsonObject;

/**
 * Envelope genérico de requisição de RPC entre plugins.
 *
 * <p>Publicado no {@link EventBus} pelo cliente ({@link PluginRpcClient}) e
 * observado pelo plugin provedor da {@code capability}. Não carrega contratos
 * de domínio: o {@code payload} é um {@link JsonObject} imutável cujo
 * significado pertence ao protocolo da capability.</p>
 *
 * <p>O {@link EventBus} do host entrega eventos de forma síncrona na thread do
 * publicador. Observadores de RPC devem agendar trabalho custoso/assíncrono e
 * nunca bloquear a EDT; eventos de outro tipo/classe são filtrados pelo
 * host.</p>
 *
 * @param capability    identificador da capability (ex.: {@code "oauth.session"});
 *                      obrigatório e não vazio
 * @param action        ação dentro da capability (ex.: {@code "accessToken"});
 *                      obrigatória e não vazia
 * @param correlationId identificador que correlaciona a resposta a esta
 *                      requisição; obrigatório e não vazio
 * @param payload       dados da requisição; {@code null} é normalizado para
 *                      {@link JsonObject#empty()}
 * @param timeoutMillis tempo máximo de espera em milissegundos; deve ser
 *                      maior que zero
 */
public record PluginRpcRequest(
        String capability,
        String action,
        String correlationId,
        JsonObject payload,
        long timeoutMillis) {

    public PluginRpcRequest {
        RpcArguments.requireText(capability, "capability");
        RpcArguments.requireText(action, "action");
        RpcArguments.requireText(correlationId, "correlationId");
        if (timeoutMillis <= 0) {
            throw new IllegalArgumentException("timeoutMillis deve ser maior que zero");
        }
        payload = RpcArguments.payloadOrEmpty(payload);
    }
}
