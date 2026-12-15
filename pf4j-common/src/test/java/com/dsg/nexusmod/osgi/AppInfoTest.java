package com.dsg.nexusmod.osgi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.updates.PluginVersion;

class AppInfoTest {

    @Test
    void versionPadraoEhSemVer() {
        assertEquals("0.0.1", AppInfo.DEFAULT_VERSION);
        assertTrue(PluginVersion.tryParse(AppInfo.VERSION).isPresent());
        assertEquals("0.0.1", AppInfo.VERSION);
    }
}
