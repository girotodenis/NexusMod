package com.dsg.nexusmod.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Testes do modelo JSON imutável ({@code com.dsg.nexusmod.json}).
 *
 * <p>Cobre imutabilidade, normalização de {@code null} para {@link JsonNull},
 * getters tipados, {@link JsonArray#ofStrings} e {@link JsonValue#toJavaObject()}.</p>
 */
class JsonModelTest {

    @Test
    void objetoPreservaOrdemNormalizaNulosECopiaBuilder() {
        JsonObject.Builder builder = JsonObject.builder()
                .put("nome", "Nexus")
                .put("ausente", (String) null)
                .put("flag", true)
                .put("numero", new BigDecimal("12.5"))
                .putStrings("escopos", List.of("openid", "profile"))
                .put("vazio", (JsonValue) null);

        JsonObject objeto = builder.build();
        builder.put("nome", "Alterado");

        assertEquals("Nexus", objeto.getString("nome").orElseThrow());
        assertTrue(objeto.contains("ausente"));
        assertEquals(JsonNull.INSTANCE, objeto.get("ausente"));
        assertTrue(objeto.getString("ausente").isEmpty());
        assertEquals(Optional.of(true), objeto.getBoolean("flag"));
        assertEquals(Optional.of(new BigDecimal("12.5")), objeto.getNumber("numero"));
        assertEquals(JsonNull.INSTANCE, objeto.get("vazio"));
        assertEquals(Set.of("nome", "ausente", "flag", "numero", "escopos", "vazio"), objeto.keys());
        assertEquals(List.of("nome", "ausente", "flag", "numero", "escopos", "vazio"),
                List.copyOf(objeto.keys()));
        assertEquals(6, objeto.size());
        assertFalse(objeto.isEmpty());

        assertNull(objeto.get("inexistente"));
        assertTrue(objeto.getString("flag").isEmpty());
        assertTrue(objeto.getObject("nome").isEmpty());
        assertTrue(objeto.getArray("nome").isEmpty());
        assertTrue(objeto.getBoolean("nome").isEmpty());
        assertTrue(objeto.getNumber("nome").isEmpty());

        JsonObject vazio = JsonObject.empty();
        assertTrue(vazio.isEmpty());
        assertEquals(0, vazio.size());
        assertEquals(vazio, JsonObject.builder().build());
    }

    @Test
    void objetoEhImutavelEhConverteParaJavaImutavel() {
        JsonObject aninhado = JsonObject.builder()
                .put("contador", new BigDecimal("7"))
                .build();
        JsonObject objeto = JsonObject.builder()
                .put("nome", "Nexus")
                .put("nulo", (String) null)
                .put("aninhado", aninhado)
                .putStrings("escopos", List.of("openid", "profile"))
                .build();

        assertThrows(UnsupportedOperationException.class, () -> objeto.keys().add("outro"));

        Map<?, ?> javaMap = assertInstanceOf(Map.class, objeto.toJavaObject());
        assertEquals("Nexus", javaMap.get("nome"));
        assertTrue(javaMap.containsKey("nulo"));
        assertNull(javaMap.get("nulo"));
        assertEquals(List.of("openid", "profile"), javaMap.get("escopos"));

        Map<?, ?> javaNested = assertInstanceOf(Map.class, javaMap.get("aninhado"));
        assertEquals(new BigDecimal("7"), javaNested.get("contador"));

        @SuppressWarnings("unchecked")
        Map<String, Object> mutableMap = (Map<String, Object>) javaMap;
        assertThrows(UnsupportedOperationException.class, () -> mutableMap.put("x", "y"));
        @SuppressWarnings("unchecked")
        List<Object> mutableList = (List<Object>) javaMap.get("escopos");
        assertThrows(UnsupportedOperationException.class, () -> mutableList.add("x"));
    }

    @Test
    void arrayNormalizaNulosECopiaEntrada() {
        List<String> original = new ArrayList<>(List.of("a", "b"));
        JsonArray textos = JsonArray.ofStrings(original);
        original.add("c");

        assertEquals(2, textos.size());
        assertFalse(textos.isEmpty());
        assertEquals("a", assertInstanceOf(JsonString.class, textos.get(0)).value());
        assertEquals("b", assertInstanceOf(JsonString.class, textos.get(1)).value());
        assertEquals(JsonArray.of(new JsonString("a"), new JsonString("b")), textos);
        assertThrows(UnsupportedOperationException.class, () -> textos.values().add(JsonNull.INSTANCE));

        JsonArray comNulo = JsonArray.of(new JsonString("x"), null);
        assertEquals(2, comNulo.size());
        assertEquals(JsonNull.INSTANCE, comNulo.get(1));

        assertTrue(JsonArray.empty().isEmpty());
        assertEquals(JsonArray.empty(), JsonArray.of());
        assertEquals(0, JsonArray.ofStrings(List.of()).size());

        @SuppressWarnings("unchecked")
        List<Object> javaList = (List<Object>) comNulo.toJavaObject();
        assertEquals("x", javaList.get(0));
        assertNull(javaList.get(1));
        assertThrows(UnsupportedOperationException.class, () -> javaList.add("y"));
    }

    @Test
    void valoresPrimitivosConvertemParaJava() {
        assertEquals("texto", new JsonString("texto").toJavaObject());
        assertEquals(new BigDecimal("3"), new JsonNumber(new BigDecimal("3")).toJavaObject());
        assertEquals(true, new JsonBoolean(true).toJavaObject());
        assertNull(JsonNull.INSTANCE.toJavaObject());
        assertEquals(JsonNull.INSTANCE, new JsonNull());
    }

    @Test
    void rejeitaChavesEValoresNulosInvalidos() {
        assertThrows(IllegalArgumentException.class, () -> new JsonString(null));
        assertThrows(IllegalArgumentException.class, () -> new JsonNumber(null));
        assertThrows(IllegalArgumentException.class, () -> JsonObject.builder().put((String) null, "x"));
        assertThrows(IllegalArgumentException.class, () -> JsonObject.builder().put(null, true));
        assertThrows(IllegalArgumentException.class, () -> JsonObject.builder().putStrings("k", null));
        assertThrows(IllegalArgumentException.class, () -> JsonObject.empty().get(null));
        assertThrows(IllegalArgumentException.class, () -> JsonObject.empty().contains(null));
        assertThrows(IllegalArgumentException.class, () -> JsonArray.of((JsonValue[]) null));
        assertThrows(IllegalArgumentException.class, () -> JsonArray.ofStrings(null));
    }
}
