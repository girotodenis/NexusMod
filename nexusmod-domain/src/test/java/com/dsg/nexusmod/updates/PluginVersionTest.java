package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Testes de {@link PluginVersion}.
 *
 * <p>Valida a implementação de versionamento semântico (SemVer): ordenação numérica
 * dos componentes, igualdade e representação textual, precedência de pré-releases e
 * identificadores, ignorância de metadados de build e rejeição de entradas inválidas.</p>
 */
class PluginVersionTest {

    /**
     * Verifica que cada componente numérico é comparado como número, e não como texto.
     *
     * <p>Cenário: compara versões como {@code 1.10.0} e {@code 1.9.0}, entre outras.
     * Resultado esperado: {@code 1.10.0} é maior que {@code 1.9.0}, {@code 2.0.0} é
     * maior que {@code 1.99.99}, versões iguais resultam em comparação zero.</p>
     */
    @Test
    void numericOrderingComparesEachComponentNumerically() {
        assertTrue(PluginVersion.parse("1.10.0").compareTo(PluginVersion.parse("1.9.0")) > 0);
        assertTrue(PluginVersion.parse("1.9.0").compareTo(PluginVersion.parse("1.10.0")) < 0);
        assertTrue(PluginVersion.parse("2.0.0").compareTo(PluginVersion.parse("1.99.99")) > 0);
        assertTrue(PluginVersion.parse("1.2.10").compareTo(PluginVersion.parse("1.2.9")) > 0);
        assertEquals(0, PluginVersion.parse("1.2.3").compareTo(PluginVersion.parse("1.2.3")));
    }

    /**
     * Verifica igualdade, {@code hashCode} e {@code toString} de {@link PluginVersion}.
     *
     * <p>Cenário: analisa {@code 1.2.3} e uma versão com pré-release e build. Resultado
     * esperado: versões iguais são {@code equals} com o mesmo {@code hashCode}, e
     * {@code toString()} preserva a forma canônica incluindo prefixo e metadados.</p>
     */
    @Test
    void equalityAndToString() {
        PluginVersion version = PluginVersion.parse("1.2.3");
        assertEquals(PluginVersion.parse("1.2.3"), version);
        assertEquals(PluginVersion.parse("1.2.3").hashCode(), version.hashCode());
        assertEquals("1.2.3", version.toString());
        assertEquals("1.2.3-beta.1+build.7", PluginVersion.parse("1.2.3-beta.1+build.7").toString());
    }

    /**
     * Verifica que uma versão com pré-release precede a versão final correspondente.
     *
     * <p>Cenário: compara {@code 1.0.0} com {@code 1.0.0-beta} e {@code 1.0.0-alpha}
     * com {@code 1.0.0-alpha.1}. Resultado esperado: a final é maior que a
     * pré-release, e a pré-release com menor número de identificadores é menor.</p>
     */
    @Test
    void prereleaseIsLowerThanFinal() {
        assertTrue(PluginVersion.parse("1.0.0").compareTo(PluginVersion.parse("1.0.0-beta")) > 0);
        assertTrue(PluginVersion.parse("1.0.0-beta").compareTo(PluginVersion.parse("1.0.0")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-alpha").compareTo(PluginVersion.parse("1.0.0-alpha.1")) < 0);
    }

    /**
     * Verifica a comparação de identificadores de pré-release conforme a SemVer.
     *
     * <p>Cenário: compara identificadores numéricos, alfanuméricos e mistos, como
     * {@code beta.2} versus {@code beta.10}, {@code beta.alpha} e {@code beta}. Resultado
     * esperado: identificadores numéricos são comparados numericamente, numéricos são
     * menores que alfanuméricos e um conjunto menor de identificadores precede um
     * conjunto maior quando o prefixo é igual.</p>
     */
    @Test
    void prereleaseIdentifiersAreComparedPerSemVer() {
        assertTrue(PluginVersion.parse("1.0.0-beta.2").compareTo(PluginVersion.parse("1.0.0-beta.10")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-beta.2").compareTo(PluginVersion.parse("1.0.0-beta.alpha")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-alpha").compareTo(PluginVersion.parse("1.0.0-beta")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-alpha.1").compareTo(PluginVersion.parse("1.0.0-alpha.beta")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-beta").compareTo(PluginVersion.parse("1.0.0-beta.2")) < 0);
    }

    /**
     * Verifica que metadados de build são ignorados na precedência, igualdade e hash.
     *
     * <p>Cenário: compara {@code 1.0.0+build.1} com {@code 1.0.0+build.2} e versões com
     * pré-release e builds distintos. Resultado esperado: {@code compareTo} retorna
     * zero, os objetos são iguais e possuem o mesmo {@code hashCode}.</p>
     */
    @Test
    void buildMetadataIsIgnored() {
        PluginVersion left = PluginVersion.parse("1.0.0+build.1");
        PluginVersion right = PluginVersion.parse("1.0.0+build.2");
        assertEquals(0, left.compareTo(right));
        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(0, PluginVersion.parse("1.0.0-beta+exp.sha.5114f85")
                .compareTo(PluginVersion.parse("1.0.0-beta+other")));
    }

    /**
     * Verifica que entradas inválidas são rejeitadas com mensagem de erro informativa.
     *
     * <p>Cenário: executa {@code parse} e {@code tryParse} para diferentes textos
     * inválidos, como strings vazias, versões incompletas, prefixo {@code v}, sufixos
     * vazios, zeros à esquerda e identificadores numéricos com zero inicial. Resultado
     * esperado: {@code parse} lança {@link IllegalArgumentException} com mensagem não
     * vazia e {@code tryParse} retorna um {@code Optional} vazio.</p>
     *
     * @param input texto de versão inválido fornecido pelo {@link ValueSource}
     */
    @ParameterizedTest
    @ValueSource(strings = {"", " ", "1", "1.2", "v1.0.0", "1.0.0-", "1.0.0+", "1.0", "1.0.0.0", "01.0.0", "1.0.0-01"})
    void invalidVersionsAreRejected(String input) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PluginVersion.parse(input));
        assertTrue(error.getMessage() != null && !error.getMessage().isBlank());
        assertTrue(PluginVersion.tryParse(input).isEmpty());
    }

    /**
     * Verifica que valores nulos são rejeitados.
     *
     * <p>Cenário: chama {@code parse(null)} e {@code tryParse(null)}. Resultado
     * esperado: {@code parse} lança {@link IllegalArgumentException} e {@code tryParse}
     * retorna um {@code Optional} vazio.</p>
     */
    @Test
    void nullVersionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> PluginVersion.parse(null));
        assertTrue(PluginVersion.tryParse(null).isEmpty());
    }

    /**
     * Verifica que {@link PluginVersion#tryParse(String)} retorna valor presente para
     * entrada válida e vazio para entrada inválida.
     *
     * <p>Cenário: analisa {@code 1.4.0-rc.1+abc} e {@code invalid}. Resultado esperado:
     * o primeiro retorno está presente e o segundo está vazio.</p>
     */
    @Test
    void tryParseReturnsParsedVersionForValidInput() {
        assertTrue(PluginVersion.tryParse("1.4.0-rc.1+abc").isPresent());
        assertFalse(PluginVersion.tryParse("invalid").isPresent());
    }
}
