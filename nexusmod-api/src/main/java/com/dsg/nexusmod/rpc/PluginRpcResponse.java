package com.dsg.nexusmod.rpc;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.json.JsonObject;

/**
 * Envelope genérico de resposta de RPC entre plugins.
 *
 * <p>Publicado no {@link EventBus} pelo plugin provedor em resposta a um
 * {@link PluginRpcRequest}, ecoando {@code capability}, {@code action} e
 * {@code correlationId} para que o cliente correlacione a resposta. Quando
 * {@code success} é {@code false}, {@code errorCode} é obrigatório e
 * {@code errorMessage} pode trazer detalhes.</p>
 *
 * <p>O {@link EventBus} do host entrega eventos de forma síncrona na thread do
 * publicador; eventos de outro tipo/classe são filtrados pelo host.</p>
 *
 * @param capability    capability da requisição; obrigatória e não vazia
 * @param action        ação da requisição; obrigatória e não vazia
 * @param correlationId correlação da requisição; obrigatória e não vazia
 * @param success       {@code true} em sucesso; {@code false} em falha
 * @param payload       dados da resposta; {@code null} é normalizado para
 *                      {@link JsonObject#empty()}
 * @param errorCode     código de erro; obrigatório e não vazio quando
 *                      {@code success} é {@code false}
 * @param errorMessage  mensagem de erro opcional
 */
public record PluginRpcResponse(
        String capability,
        String action,
        String correlationId,
        boolean success,
        JsonObject payload,
        String errorCode,
        String errorMessage) {

    public PluginRpcResponse {
        RpcArguments.requireText(capability, "capability");
        RpcArguments.requireText(action, "action");
        RpcArguments.requireText(correlationId, "correlationId");
        if (!success) {
            RpcArguments.requireText(errorCode, "errorCode");
        }
        payload = RpcArguments.payloadOrEmpty(payload);
    }

    /**
     * Cria uma resposta de sucesso correlacionada à requisição.
     *
     * @param request requisição original; não pode ser {@code null}
     * @param payload payload de sucesso; {@code null} vira {@link JsonObject#empty()}
     * @return resposta com {@code success = true}
     */
    public static PluginRpcResponse success(PluginRpcRequest request, JsonObject payload) {
        RpcArguments.requireNonNull(request, "request");
        return new PluginRpcResponse(
                request.capability(),
                request.action(),
                request.correlationId(),
                true,
                payload,
                null,
                null);
    }

    /**
     * Cria uma resposta de falha correlacionada à requisição.
     *
     * @param request      requisição original; não pode ser {@code null}
     * @param errorCode    código de erro obrigatório e não vazio
     * @param errorMessage mensagem de erro opcional
     * @return resposta com {@code success = false} e payload vazio
     */
    public static PluginRpcResponse failure(PluginRpcRequest request, String errorCode, String errorMessage) {
        RpcArguments.requireNonNull(request, "request");
        return new PluginRpcResponse(
                request.capability(),
                request.action(),
                request.correlationId(),
                false,
                JsonObject.empty(),
                errorCode,
                errorMessage);
    }
}
