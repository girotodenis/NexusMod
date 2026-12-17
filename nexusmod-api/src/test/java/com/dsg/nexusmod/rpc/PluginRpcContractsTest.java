package com.dsg.nexusmod.rpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;

/**
 * Testes de validação e fábricas dos envelopes de RPC e de disponibilidade.
 */
class PluginRpcContractsTest {

    @Test
    void requestValidaCamposENormalizaPayload() {
        JsonObject payload = JsonObject.builder().put("chave", "valor").build();
        PluginRpcRequest request = new PluginRpcRequest("oauth.session", "state", "corr-1", payload, 1000);

        assertEquals("oauth.session", request.capability());
        assertEquals("state", request.action());
        assertEquals("corr-1", request.correlationId());
        assertSame(payload, request.payload());
        assertEquals(1000, request.timeoutMillis());

        PluginRpcRequest semPayload = new PluginRpcRequest("oauth.session", "state", "corr-2", null, 1);
        assertEquals(JsonObject.empty(), semPayload.payload());

        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcRequest(" ", "state", "corr", null, 10));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcRequest("oauth.session", "", "corr", null, 10));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcRequest("oauth.session", "state", " ", null, 10));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcRequest("oauth.session", "state", "corr", null, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcRequest("oauth.session", "state", "corr", null, -5));
    }

    @Test
    void responseValidaFalhaENormalizaPayload() {
        PluginRpcResponse sucesso = new PluginRpcResponse(
                "oauth.session", "state", "corr", true, null, null, null);
        assertEquals(JsonObject.empty(), sucesso.payload());
        assertTrue(sucesso.success());
        assertNull(sucesso.errorCode());

        PluginRpcResponse falha = new PluginRpcResponse(
                "oauth.session", "state", "corr", false, null, "not_configured", "sem config");
        assertFalse(falha.success());
        assertEquals("not_configured", falha.errorCode());
        assertEquals("sem config", falha.errorMessage());
        assertEquals(JsonObject.empty(), falha.payload());

        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcResponse("", "state", "corr", true, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcResponse("oauth.session", " ", "corr", true, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcResponse("oauth.session", "state", null, true, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcResponse("oauth.session", "state", "corr", false, null, " ", null));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginRpcResponse("oauth.session", "state", "corr", false, null, null, null));
    }

    @Test
    void fabricasCriamRespostasCorrelacionadas() {
        PluginRpcRequest request = new PluginRpcRequest("oauth.session", "accessToken", "corr-9", null, 500);
        JsonObject payload = JsonObject.builder().put("token", "abc").build();

        PluginRpcResponse success = PluginRpcResponse.success(request, payload);
        assertTrue(success.success());
        assertEquals("oauth.session", success.capability());
        assertEquals("accessToken", success.action());
        assertEquals("corr-9", success.correlationId());
        assertSame(payload, success.payload());
        assertNull(success.errorCode());
        assertNull(success.errorMessage());

        PluginRpcResponse failure = PluginRpcResponse.failure(request, "invalid_grant", "expirado");
        assertFalse(failure.success());
        assertEquals("oauth.session", failure.capability());
        assertEquals("accessToken", failure.action());
        assertEquals("corr-9", failure.correlationId());
        assertEquals(JsonObject.empty(), failure.payload());
        assertEquals("invalid_grant", failure.errorCode());
        assertEquals("expirado", failure.errorMessage());

        assertThrows(IllegalArgumentException.class, () -> PluginRpcResponse.success(null, payload));
        assertThrows(IllegalArgumentException.class, () -> PluginRpcResponse.failure(null, "x", "y"));
        assertThrows(IllegalArgumentException.class, () -> PluginRpcResponse.failure(request, " ", "y"));
    }

    @Test
    void notificacaoECapabilityChangedValidamCampos() {
        PluginNotification notification = new PluginNotification("oauth.state.changed", null);
        assertEquals("oauth.state.changed", notification.topic());
        assertEquals(JsonObject.empty(), notification.payload());

        JsonObject payload = JsonObject.builder().put("state", "authenticated").build();
        assertSame(payload, new PluginNotification("t", payload).payload());
        assertThrows(IllegalArgumentException.class, () -> new PluginNotification(" ", null));
        assertThrows(IllegalArgumentException.class, () -> new PluginNotification(null, null));

        PluginCapabilityChanged changed = new PluginCapabilityChanged("oauth.session", "keycloak", true);
        assertEquals("oauth.session", changed.capability());
        assertEquals("keycloak", changed.providerId());
        assertTrue(changed.available());

        assertThrows(IllegalArgumentException.class,
                () -> new PluginCapabilityChanged(" ", "keycloak", true));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginCapabilityChanged("oauth.session", "", true));
    }
}
