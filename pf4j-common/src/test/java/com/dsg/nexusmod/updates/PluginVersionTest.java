package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PluginVersionTest {

    @Test
    void numericOrderingComparesEachComponentNumerically() {
        assertTrue(PluginVersion.parse("1.10.0").compareTo(PluginVersion.parse("1.9.0")) > 0);
        assertTrue(PluginVersion.parse("1.9.0").compareTo(PluginVersion.parse("1.10.0")) < 0);
        assertTrue(PluginVersion.parse("2.0.0").compareTo(PluginVersion.parse("1.99.99")) > 0);
        assertTrue(PluginVersion.parse("1.2.10").compareTo(PluginVersion.parse("1.2.9")) > 0);
        assertEquals(0, PluginVersion.parse("1.2.3").compareTo(PluginVersion.parse("1.2.3")));
    }

    @Test
    void equalityAndToString() {
        PluginVersion version = PluginVersion.parse("1.2.3");
        assertEquals(PluginVersion.parse("1.2.3"), version);
        assertEquals(PluginVersion.parse("1.2.3").hashCode(), version.hashCode());
        assertEquals("1.2.3", version.toString());
        assertEquals("1.2.3-beta.1+build.7", PluginVersion.parse("1.2.3-beta.1+build.7").toString());
    }

    @Test
    void prereleaseIsLowerThanFinal() {
        assertTrue(PluginVersion.parse("1.0.0").compareTo(PluginVersion.parse("1.0.0-beta")) > 0);
        assertTrue(PluginVersion.parse("1.0.0-beta").compareTo(PluginVersion.parse("1.0.0")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-alpha").compareTo(PluginVersion.parse("1.0.0-alpha.1")) < 0);
    }

    @Test
    void prereleaseIdentifiersAreComparedPerSemVer() {
        assertTrue(PluginVersion.parse("1.0.0-beta.2").compareTo(PluginVersion.parse("1.0.0-beta.10")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-beta.2").compareTo(PluginVersion.parse("1.0.0-beta.alpha")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-alpha").compareTo(PluginVersion.parse("1.0.0-beta")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-alpha.1").compareTo(PluginVersion.parse("1.0.0-alpha.beta")) < 0);
        assertTrue(PluginVersion.parse("1.0.0-beta").compareTo(PluginVersion.parse("1.0.0-beta.2")) < 0);
    }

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

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "1", "1.2", "v1.0.0", "1.0.0-", "1.0.0+", "1.0", "1.0.0.0", "01.0.0", "1.0.0-01"})
    void invalidVersionsAreRejected(String input) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PluginVersion.parse(input));
        assertTrue(error.getMessage() != null && !error.getMessage().isBlank());
        assertTrue(PluginVersion.tryParse(input).isEmpty());
    }

    @Test
    void nullVersionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> PluginVersion.parse(null));
        assertTrue(PluginVersion.tryParse(null).isEmpty());
    }

    @Test
    void tryParseReturnsParsedVersionForValidInput() {
        assertTrue(PluginVersion.tryParse("1.4.0-rc.1+abc").isPresent());
        assertFalse(PluginVersion.tryParse("invalid").isPresent());
    }
}
