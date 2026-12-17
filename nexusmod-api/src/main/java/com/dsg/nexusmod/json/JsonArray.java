package com.dsg.nexusmod.json;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Array JSON imutável.
 *
 * <p>Os valores são copiados na construção e expostos por uma lista imutável,
 * de modo que o array pode ser compartilhado entre threads e classloaders. Um
 * elemento {@code null} informado na criação é normalizado para
 * {@link JsonNull#INSTANCE}.</p>
 */
public final class JsonArray implements JsonValue {

    private static final JsonArray EMPTY = new JsonArray(List.of());

    private final List<JsonValue> values;

    private JsonArray(List<JsonValue> values) {
        this.values = List.copyOf(values);
    }

    /**
     * Retorna o array vazio.
     *
     * @return instância compartilhada de array vazio
     */
    public static JsonArray empty() {
        return EMPTY;
    }

    /**
     * Cria um array com os valores informados.
     *
     * @param values valores do array; elementos {@code null} viram
     *               {@link JsonNull#INSTANCE}
     * @return array imutável
     * @throws IllegalArgumentException se {@code values} for {@code null}
     */
    public static JsonArray of(JsonValue... values) {
        if (values == null) {
            throw new IllegalArgumentException("values não pode ser nulo");
        }
        if (values.length == 0) {
            return EMPTY;
        }
        List<JsonValue> copy = new ArrayList<>(values.length);
        for (JsonValue value : values) {
            copy.add(value == null ? JsonNull.INSTANCE : value);
        }
        return new JsonArray(copy);
    }

    /**
     * Cria um array de textos preservando a ordem da coleção.
     *
     * @param values textos do array; elementos {@code null} viram
     *               {@link JsonNull#INSTANCE}
     * @return array imutável
     * @throws IllegalArgumentException se {@code values} for {@code null}
     */
    public static JsonArray ofStrings(Collection<String> values) {
        if (values == null) {
            throw new IllegalArgumentException("values não pode ser nulo");
        }
        if (values.isEmpty()) {
            return EMPTY;
        }
        List<JsonValue> copy = new ArrayList<>(values.size());
        for (String value : values) {
            copy.add(value == null ? JsonNull.INSTANCE : new JsonString(value));
        }
        return new JsonArray(copy);
    }

    /**
     * Retorna a quantidade de elementos.
     *
     * @return tamanho do array
     */
    public int size() {
        return values.size();
    }

    /**
     * Informa se o array não possui elementos.
     *
     * @return {@code true} se vazio
     */
    public boolean isEmpty() {
        return values.isEmpty();
    }

    /**
     * Retorna o valor na posição informada.
     *
     * @param index índice baseado em zero
     * @return valor da posição
     * @throws IndexOutOfBoundsException se o índice for inválido
     */
    public JsonValue get(int index) {
        return values.get(index);
    }

    /**
     * Retorna todos os valores em ordem.
     *
     * @return lista imutável de valores
     */
    public List<JsonValue> values() {
        return values;
    }

    @Override
    public Object toJavaObject() {
        List<Object> converted = new ArrayList<>(values.size());
        for (JsonValue value : values) {
            converted.add(value.toJavaObject());
        }
        return Collections.unmodifiableList(converted);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof JsonArray array && values.equals(array.values);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(values);
    }

    @Override
    public String toString() {
        return values.toString();
    }
}
