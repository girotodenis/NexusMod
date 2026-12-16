package com.dsg.nexusmod.updates;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser e comparador de versões no formato SemVer
 * ({@code MAJOR.MINOR.PATCH[-prerelease][+build]}).
 *
 * <p>Esta classe de domínio implementa as regras de precedência do
 * <em>Semantic Versioning 2.0.0</em> sem dependências externas: pré-releases
 * são menores que a versão final correspondente, identificadores numéricos de
 * pré-release são comparados numericamente, identificadores não numéricos em
 * ordem lexicográfica e metadados de build ({@code +build}) são ignorados na
 * comparação e na igualdade.</p>
 *
 * <p>É utilizada pelo subsistema de atualização para decidir se um release do
 * catálogo é mais recente que a versão instalada. As instâncias são imutáveis
 * e seguras para uso concorrente. Não há efeitos colaterais.</p>
 *
 * <p>Exemplos: {@code 1.2.3} &lt; {@code 1.2.4}; {@code 1.0.0-alpha} &lt;
 * {@code 1.0.0-alpha.1} &lt; {@code 1.0.0-beta} &lt; {@code 1.0.0};
 * {@code 1.0.0+build.7} é igual a {@code 1.0.0}.</p>
 */
public final class PluginVersion implements Comparable<PluginVersion> {

    /** Expressão regular que valida e captura os componentes de uma versão SemVer. */
    private static final Pattern SEMVER = Pattern.compile(
            "^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)"
                    + "(?:-((?:0|[1-9]\\d*|\\d*[A-Za-z-][0-9A-Za-z-]*)"
                    + "(?:\\.(?:0|[1-9]\\d*|\\d*[A-Za-z-][0-9A-Za-z-]*))*))?"
                    + "(?:\\+([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?$");

    private final int major;
    private final int minor;
    private final int patch;
    private final List<String> prerelease;
    private final String build;
    private final String rawPrerelease;

    /**
     * Construtor privado usado por {@link #parse(String)} após a validação.
     *
     * <p>Divide a parte de pré-release em identificadores separados por ponto;
     * quando ausente, a lista fica vazia (versão final). Não realiza validação
     * adicional, pois os dados já foram validados pelo parser.</p>
     *
     * @param major         componente principal (MAJOR) já validado.
     * @param minor         componente secundário (MINOR) já validado.
     * @param patch         componente de correção (PATCH) já validado.
     * @param rawPrerelease texto original do pré-release, ou {@code null} se
     *                      a versão for final.
     * @param build         metadados de build (parte após {@code +}), ou
     *                      {@code null} quando ausentes.
     */
    private PluginVersion(int major, int minor, int patch, String rawPrerelease, String build) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.rawPrerelease = rawPrerelease;
        this.prerelease = rawPrerelease == null ? List.of() : Arrays.asList(rawPrerelease.split("\\."));
        this.build = build;
    }

    /**
     * Faz o parse estrito de uma string de versão SemVer.
     *
     * <p>Ignora espaços nas extremidades, mas rejeita formatos parciais (como
     * {@code 1.2}), zeros à esquerda em componentes numéricos e componentes
     * que excedam {@link Integer#MAX_VALUE}. Método utilitário sem efeitos
     * colaterais e seguro para uso concorrente.</p>
     *
     * @param version texto da versão, por exemplo {@code 1.2.3-rc.1+build.5}.
     * @return nova instância imutável representando a versão.
     * @throws IllegalArgumentException se {@code version} for nula, vazia,
     *                                  inválida ou tiver componente numérico
     *                                  fora do intervalo de {@code int}.
     */
    public static PluginVersion parse(String version) {
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("Versão SemVer inválida: vazia ou nula");
        }
        Matcher matcher = SEMVER.matcher(version.trim());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Versão SemVer inválida: " + version);
        }
        try {
            int major = parseComponent(matcher.group(1), version);
            int minor = parseComponent(matcher.group(2), version);
            int patch = parseComponent(matcher.group(3), version);
            return new PluginVersion(major, minor, patch, matcher.group(4), matcher.group(5));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Versão SemVer inválida: " + version, ex);
        }
    }

    /**
     * Tenta fazer o parse de uma versão SemVer sem lançar exceção.
     *
     * <p>Útil em contextos onde a versão pode estar ausente ou ser legada, como
     * metadados de backups ou descritores antigos: em vez de falhar, retorna
     * {@link Optional#empty()}.</p>
     *
     * @param version texto da versão a interpretar; pode ser nulo ou em branco.
     * @return a versão interpretada quando válida, ou {@link Optional#empty()}
     *         para entradas nulas, em branco ou inválidas.
     */
    public static Optional<PluginVersion> tryParse(String version) {
        if (version == null || version.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(parse(version));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    /**
     * Converte um componente numérico da versão para {@code int}, garantindo
     * que ele caiba no tipo.
     *
     * @param value             texto numérico já validado pela expressão
     *                          regular (sem sinal e sem zeros à esquerda).
     * @param originallyRequested string original solicitada, usada na
     *                          mensagem de exceção.
     * @return o valor convertido como {@code int}.
     * @throws IllegalArgumentException se o valor exceder
     *                                  {@link Integer#MAX_VALUE}.
     */
    private static int parseComponent(String value, String originallyRequested) {
        long parsed = Long.parseLong(value);
        if (parsed > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Versão SemVer inválida: " + originallyRequested);
        }
        return (int) parsed;
    }

    /**
     * Retorna o componente principal (MAJOR) da versão.
     *
     * @return número inteiro não negativo da parte MAJOR.
     */
    public int major() {
        return major;
    }

    /**
     * Retorna o componente secundário (MINOR) da versão.
     *
     * @return número inteiro não negativo da parte MINOR.
     */
    public int minor() {
        return minor;
    }

    /**
     * Retorna o componente de correção (PATCH) da versão.
     *
     * @return número inteiro não negativo da parte PATCH.
     */
    public int patch() {
        return patch;
    }

    /**
     * Retorna os identificadores de pré-release, na ordem em que aparecem.
     *
     * @return lista imutável (ou visão fixa) de identificadores; vazia quando
     *         a versão é final.
     */
    public List<String> prerelease() {
        return prerelease;
    }

    /**
     * Retorna os metadados de build da versão (parte após {@code +}).
     *
     * @return texto dos metadados de build, ou {@code null} quando ausentes.
     *         Esses metadados não participam da comparação nem da igualdade.
     */
    public String build() {
        return build;
    }

    /**
     * Compara esta versão com outra seguindo a precedência SemVer.
     *
     * <p>Compara MAJOR, MINOR e PATCH nessa ordem; uma versão final (sem
     * pré-release) é considerada maior que uma pré-release com os mesmos
     * números. Entre pré-releases, os identificadores são comparados da
     * esquerda para a direita (numéricos antes de não numéricos) e uma lista
     * mais longa é maior quando os prefixos coincidem. Os metadados de build
     * são ignorados.</p>
     *
     * @param other outra versão a comparar; não pode ser {@code null}.
     * @return valor negativo, zero ou positivo se esta versão for,
     *         respectivamente, menor, igual ou maior que {@code other}.
     * @throws NullPointerException se {@code other} for {@code null}.
     */
    @Override
    public int compareTo(PluginVersion other) {
        Objects.requireNonNull(other, "other");
        int result = Integer.compare(major, other.major);
        if (result != 0) {
            return result;
        }
        result = Integer.compare(minor, other.minor);
        if (result != 0) {
            return result;
        }
        result = Integer.compare(patch, other.patch);
        if (result != 0) {
            return result;
        }
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) {
            return 0;
        }
        if (prerelease.isEmpty()) {
            return 1;
        }
        if (other.prerelease.isEmpty()) {
            return -1;
        }
        int size = Math.min(prerelease.size(), other.prerelease.size());
        for (int i = 0; i < size; i++) {
            result = compareIdentifier(prerelease.get(i), other.prerelease.get(i));
            if (result != 0) {
                return result;
            }
        }
        return Integer.compare(prerelease.size(), other.prerelease.size());
    }

    /**
     * Compara dois identificadores de pré-release conforme as regras SemVer.
     *
     * <p>Quando ambos são numéricos, a comparação é numérica (implementada por
     * tamanho do texto e depois lexicograficamente, evitando estouro de
     * {@code int}); identificadores numéricos têm precedência menor que
     * identificadores alfanuméricos; dois alfanuméricos são comparados em
     * ordem lexicográfica.</p>
     *
     * @param left  primeiro identificador.
     * @param right segundo identificador.
     * @return valor negativo, zero ou positivo conforme {@code left} seja menor,
     *         igual ou maior que {@code right}.
     */
    private static int compareIdentifier(String left, String right) {
        boolean leftNumeric = isNumeric(left);
        boolean rightNumeric = isNumeric(right);
        if (leftNumeric && rightNumeric) {
            int byLength = Integer.compare(left.length(), right.length());
            return byLength != 0 ? byLength : left.compareTo(right);
        }
        if (leftNumeric) {
            return -1;
        }
        if (rightNumeric) {
            return 1;
        }
        return left.compareTo(right);
    }

    /**
     * Indica se o identificador é composto exclusivamente por dígitos.
     *
     * @param identifier texto a verificar; não pode ser {@code null}.
     * @return {@code true} se o texto não for vazio e contiver apenas dígitos
     *         ({@link Character#isDigit(char)}); {@code false} caso contrário.
     */
    private static boolean isNumeric(String identifier) {
        for (int i = 0; i < identifier.length(); i++) {
            if (!Character.isDigit(identifier.charAt(i))) {
                return false;
            }
        }
        return !identifier.isEmpty();
    }

    /**
     * Compara esta versão com outro objeto por igualdade SemVer.
     *
     * <p>Considera iguais MAJOR, MINOR, PATCH e a lista de identificadores de
     * pré-release. Os metadados de build ({@code +build}) são ignorados, assim
     * como a forma textual original do pré-release.</p>
     *
     * @param obj objeto a comparar; pode ser {@code null}.
     * @return {@code true} se {@code obj} for uma {@code PluginVersion} com os
     *         mesmos componentes e pré-release; {@code false} caso contrário.
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof PluginVersion other)) {
            return false;
        }
        return major == other.major
                && minor == other.minor
                && patch == other.patch
                && prerelease.equals(other.prerelease);
    }

    /**
     * Calcula o código de hash coerente com {@link #equals(Object)}.
     *
     * @return hash baseado em MAJOR, MINOR, PATCH e na lista de pré-release,
     *         ignorando os metadados de build.
     */
    @Override
    public int hashCode() {
        return Objects.hash(major, minor, patch, prerelease);
    }

    /**
     * Retorna a representação textual da versão no formato SemVer.
     *
     * <p>Inclui MAJOR.MINOR.PATCH, o sufixo {@code -prerelease} quando
     * presente e o sufixo {@code +build} quando presente, preservando os
     * textos originais recebidos no parse.</p>
     *
     * @return versão formatada, por exemplo {@code 2.1.0-beta.1+exp.sha.5114f85}.
     */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder()
                .append(major).append('.').append(minor).append('.').append(patch);
        if (rawPrerelease != null) {
            sb.append('-').append(rawPrerelease);
        }
        if (build != null) {
            sb.append('+').append(build);
        }
        return sb.toString();
    }
}
