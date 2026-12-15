package com.dsg.nexusmod.updates;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser e comparador SemVer ({@code MAJOR.MINOR.PATCH[-prerelease][+build]}).
 */
public final class PluginVersion implements Comparable<PluginVersion> {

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

    private PluginVersion(int major, int minor, int patch, String rawPrerelease, String build) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.rawPrerelease = rawPrerelease;
        this.prerelease = rawPrerelease == null ? List.of() : Arrays.asList(rawPrerelease.split("\\."));
        this.build = build;
    }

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

    private static int parseComponent(String value, String originallyRequested) {
        long parsed = Long.parseLong(value);
        if (parsed > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Versão SemVer inválida: " + originallyRequested);
        }
        return (int) parsed;
    }

    public int major() {
        return major;
    }

    public int minor() {
        return minor;
    }

    public int patch() {
        return patch;
    }

    public List<String> prerelease() {
        return prerelease;
    }

    public String build() {
        return build;
    }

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

    private static boolean isNumeric(String identifier) {
        for (int i = 0; i < identifier.length(); i++) {
            if (!Character.isDigit(identifier.charAt(i))) {
                return false;
            }
        }
        return !identifier.isEmpty();
    }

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

    @Override
    public int hashCode() {
        return Objects.hash(major, minor, patch, prerelease);
    }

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
