package com.dsg.nexusmod.json;

/**
 * Valor JSON {@code null}. Use a instância singular {@link #INSTANCE}.
 */
public record JsonNull() implements JsonValue {

    /** Instância única de {@link JsonNull}. */
    public static final JsonNull INSTANCE = new JsonNull();

    @Override
    public Object toJavaObject() {
        return null;
    }
}
