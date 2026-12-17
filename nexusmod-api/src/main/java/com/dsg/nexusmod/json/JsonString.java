package com.dsg.nexusmod.json;

/**
 * Valor JSON do tipo texto.
 *
 * @param value conteúdo textual; não pode ser {@code null}
 */
public record JsonString(String value) implements JsonValue {

    public JsonString {
        if (value == null) {
            throw new IllegalArgumentException("value não pode ser nulo");
        }
    }

    @Override
    public Object toJavaObject() {
        return value;
    }
}
