package com.dsg.nexusmod.json;

import java.math.BigDecimal;

/**
 * Valor JSON numérico, representado de forma exata por {@link BigDecimal}.
 *
 * @param value número; não pode ser {@code null}
 */
public record JsonNumber(BigDecimal value) implements JsonValue {

    public JsonNumber {
        if (value == null) {
            throw new IllegalArgumentException("value não pode ser nulo");
        }
    }

    @Override
    public Object toJavaObject() {
        return value;
    }
}
