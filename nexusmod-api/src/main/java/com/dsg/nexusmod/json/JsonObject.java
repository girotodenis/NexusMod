package com.dsg.nexusmod.json;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Objeto JSON imutável com chaves textuais em ordem de inserção.
 *
 * <p>Construído preferencialmente via {@link #builder()}. As chaves não podem
 * ser {@code null} e um valor {@code null} informado ao builder é normalizado
 * para {@link JsonNull#INSTANCE}. O objeto copia o conteúdo na construção e
 * não mantém referência mutável externa, portanto pode ser compartilhado entre
 * threads e classloaders.</p>
 *
 * <p>Não há parser/escritor textual de JSON nesta classe; a conversão para
 * objetos Java é feita por {@link #toJavaObject()}, que devolve mapas e listas
 * imutáveis.</p>
 */
public final class JsonObject implements JsonValue {

    private static final JsonObject EMPTY = new JsonObject(Map.of());

    private final Map<String, JsonValue> values;

    private JsonObject(Map<String, JsonValue> source) {
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }

    /**
     * Retorna o objeto vazio.
     *
     * @return instância compartilhada de objeto vazio
     */
    public static JsonObject empty() {
        return EMPTY;
    }

    /**
     * Cria um builder vazio.
     *
     * @return novo builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Retorna o valor associado à chave.
     *
     * @param key chave não nula
     * @return valor associado ou {@code null} se a chave não existir
     * @throws IllegalArgumentException se {@code key} for {@code null}
     */
    public JsonValue get(String key) {
        requireKey(key);
        return values.get(key);
    }

    /**
     * Retorna o texto associado à chave, se for do tipo {@link JsonString}.
     *
     * @param key chave não nula
     * @return texto ou {@link Optional#empty()} se ausente ou de outro tipo
     */
    public Optional<String> getString(String key) {
        return asType(key, JsonString.class).map(JsonString::value);
    }

    /**
     * Retorna o objeto associado à chave, se for do tipo {@link JsonObject}.
     *
     * @param key chave não nula
     * @return objeto ou {@link Optional#empty()} se ausente ou de outro tipo
     */
    public Optional<JsonObject> getObject(String key) {
        return asType(key, JsonObject.class);
    }

    /**
     * Retorna o array associado à chave, se for do tipo {@link JsonArray}.
     *
     * @param key chave não nula
     * @return array ou {@link Optional#empty()} se ausente ou de outro tipo
     */
    public Optional<JsonArray> getArray(String key) {
        return asType(key, JsonArray.class);
    }

    /**
     * Retorna o booleano associado à chave, se for do tipo {@link JsonBoolean}.
     *
     * @param key chave não nula
     * @return booleano ou {@link Optional#empty()} se ausente ou de outro tipo
     */
    public Optional<Boolean> getBoolean(String key) {
        return asType(key, JsonBoolean.class).map(JsonBoolean::value);
    }

    /**
     * Retorna o número associado à chave, se for do tipo {@link JsonNumber}.
     *
     * @param key chave não nula
     * @return número ou {@link Optional#empty()} se ausente ou de outro tipo
     */
    public Optional<BigDecimal> getNumber(String key) {
        return asType(key, JsonNumber.class).map(JsonNumber::value);
    }

    /**
     * Informa se a chave existe no objeto.
     *
     * @param key chave não nula
     * @return {@code true} se a chave estiver presente (mesmo com valor {@code null} JSON)
     * @throws IllegalArgumentException se {@code key} for {@code null}
     */
    public boolean contains(String key) {
        requireKey(key);
        return values.containsKey(key);
    }

    /**
     * Retorna as chaves em ordem de inserção.
     *
     * @return conjunto imutável de chaves
     */
    public Set<String> keys() {
        return values.keySet();
    }

    /**
     * Retorna a quantidade de entradas.
     *
     * @return tamanho do objeto
     */
    public int size() {
        return values.size();
    }

    /**
     * Informa se o objeto não possui entradas.
     *
     * @return {@code true} se vazio
     */
    public boolean isEmpty() {
        return values.isEmpty();
    }

    @Override
    public Object toJavaObject() {
        Map<String, Object> converted = new LinkedHashMap<>();
        for (Map.Entry<String, JsonValue> entry : values.entrySet()) {
            converted.put(entry.getKey(), entry.getValue().toJavaObject());
        }
        return Collections.unmodifiableMap(converted);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof JsonObject object && values.equals(object.values);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(values);
    }

    @Override
    public String toString() {
        return values.toString();
    }

    private <T extends JsonValue> Optional<T> asType(String key, Class<T> type) {
        JsonValue value = get(key);
        return type.isInstance(value) ? Optional.of(type.cast(value)) : Optional.empty();
    }

    private static void requireKey(String key) {
        if (key == null) {
            throw new IllegalArgumentException("key não pode ser nula");
        }
    }

    /**
     * Builder mutável para criação de {@link JsonObject}.
     *
     * <p>O builder não é thread-safe; o objeto construído é imutável e
     * independente de alterações posteriores no builder.</p>
     */
    public static final class Builder {

        private final Map<String, JsonValue> values = new LinkedHashMap<>();

        private Builder() {
        }

        /**
         * Adiciona um texto; {@code null} é normalizado para {@link JsonNull}.
         *
         * @param key   chave não nula
         * @param value texto ou {@code null}
         * @return este builder
         */
        public Builder put(String key, String value) {
            requireKey(key);
            values.put(key, value == null ? JsonNull.INSTANCE : new JsonString(value));
            return this;
        }

        /**
         * Adiciona um booleano.
         *
         * @param key   chave não nula
         * @param value valor booleano
         * @return este builder
         */
        public Builder put(String key, boolean value) {
            requireKey(key);
            values.put(key, new JsonBoolean(value));
            return this;
        }

        /**
         * Adiciona um número; {@code null} é normalizado para {@link JsonNull}.
         *
         * @param key   chave não nula
         * @param value número ou {@code null}
         * @return este builder
         */
        public Builder put(String key, BigDecimal value) {
            requireKey(key);
            values.put(key, value == null ? JsonNull.INSTANCE : new JsonNumber(value));
            return this;
        }

        /**
         * Adiciona um valor JSON; {@code null} é normalizado para {@link JsonNull}.
         *
         * @param key   chave não nula
         * @param value valor JSON ou {@code null}
         * @return este builder
         */
        public Builder put(String key, JsonValue value) {
            requireKey(key);
            values.put(key, value == null ? JsonNull.INSTANCE : value);
            return this;
        }

        /**
         * Adiciona um array de textos; elementos {@code null} viram {@link JsonNull}.
         *
         * @param key    chave não nula
         * @param values textos do array; não pode ser {@code null}
         * @return este builder
         */
        public Builder putStrings(String key, Collection<String> values) {
            requireKey(key);
            if (values == null) {
                throw new IllegalArgumentException("values não pode ser nulo");
            }
            List<JsonValue> elements = new ArrayList<>(values.size());
            for (String value : values) {
                elements.add(value == null ? JsonNull.INSTANCE : new JsonString(value));
            }
            this.values.put(key, JsonArray.of(elements.toArray(JsonValue[]::new)));
            return this;
        }

        /**
         * Constrói o objeto imutável copiando as entradas atuais.
         *
         * @return objeto JSON imutável
         */
        public JsonObject build() {
            return values.isEmpty() ? EMPTY : new JsonObject(values);
        }
    }
}
