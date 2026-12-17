package com.dsg.nexusmod.json;

/**
 * Valor JSON booleano.
 *
 * @param value valor booleano
 */
public record JsonBoolean(boolean value) implements JsonValue {

    @Override
    public Object toJavaObject() {
        return value;
    }
}
