package com.dsg.nexusmod.rpc;

import com.dsg.nexusmod.json.JsonObject;

/**
 * Validações internas compartilhadas pelos envelopes de RPC.
 */
final class RpcArguments {

    private RpcArguments() {
    }

    static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " não pode ser vazio");
        }
        return value;
    }

    static <T> T requireNonNull(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " não pode ser nulo");
        }
        return value;
    }

    static JsonObject payloadOrEmpty(JsonObject payload) {
        return payload == null ? JsonObject.empty() : payload;
    }
}
