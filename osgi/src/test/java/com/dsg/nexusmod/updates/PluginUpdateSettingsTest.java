package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PluginUpdateSettingsTest {

    private InMemorySettingsService settingsService;
    private PluginUpdateSettings settings;

    @BeforeEach
    void setUp() {
        clearSystemProperties();
        settingsService = new InMemorySettingsService();
        settings = new PluginUpdateSettings(settingsService);
    }

    @AfterEach
    void tearDown() {
        clearSystemProperties();
    }

    private static void clearSystemProperties() {
        System.clearProperty(PluginUpdateSettings.KEY_CATALOG_URL);
        System.clearProperty(PluginUpdateSettings.KEY_UPDATE_AUTO_CHECK);
        System.clearProperty(PluginUpdateSettings.KEY_UPDATE_INTERVAL_HOURS);
        System.clearProperty(PluginUpdateSettings.KEY_BACKUP_KEEP);
    }

    @Test
    void usaPadroesQuandoNadaConfigurado() {
        assertEquals(PluginUpdateSettings.DEFAULT_CATALOG_URL, settings.catalogUrl());
        assertEquals("https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml",
                settings.defaultCatalogUrl());
        assertEquals(24, settings.intervalHours());
        assertTrue(settings.autoCheck());
        assertEquals(3, settings.backupKeep());
        assertEquals("", settings.etag());
        assertTrue(settings.lastCheckedAt().isEmpty());
        assertEquals(256 * 1024, PluginUpdateSettings.MAX_CATALOG_XML_BYTES);
        assertEquals(50L * 1024 * 1024, PluginUpdateSettings.MAX_JAR_BYTES);
    }

    @Test
    void systemPropertyTemPrecedenciaSobrePersistido() {
        settings.saveCatalogUrl("https://girotodenis.github.io/outro/plugins.xml");
        System.setProperty(PluginUpdateSettings.KEY_CATALOG_URL,
                "https://girotodenis.github.io/system/plugins.xml");
        assertEquals("https://girotodenis.github.io/system/plugins.xml", settings.catalogUrl());

        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_UPDATE_INTERVAL_HOURS, "12");
        System.setProperty(PluginUpdateSettings.KEY_UPDATE_INTERVAL_HOURS, "6");
        assertEquals(6, settings.intervalHours());
    }

    @Test
    void persisteUrlValidaEClassificaPersistencia() {
        String url = "https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml";
        settings.saveCatalogUrl("  " + url + "  ");
        assertEquals(url, settings.persistedCatalogUrl());
        assertEquals(url, settings.catalogUrl());
        assertEquals(url, settingsService.get(
                PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_CATALOG_URL, ""));
    }

    @Test
    void rejeitaUrlInvalidaSemPersistir() {
        settings.saveCatalogUrl("https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml");

        PluginUpdateException httpError = assertThrows(PluginUpdateException.class,
                () -> settings.saveCatalogUrl("http://girotodenis.github.io/catalogo.xml"));
        assertEquals(PluginUpdateErrorCode.INVALID_CONFIGURATION, httpError.getErrorCode());

        PluginUpdateException credsError = assertThrows(PluginUpdateException.class,
                () -> settings.saveCatalogUrl("https://user:pass@girotodenis.github.io/catalogo.xml"));
        assertEquals(PluginUpdateErrorCode.INVALID_CONFIGURATION, credsError.getErrorCode());

        assertThrows(PluginUpdateException.class, () -> settings.saveCatalogUrl("não é url"));
        assertEquals("https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml",
                settings.persistedCatalogUrl());
    }

    @Test
    void trocarUrlLimpaEtagEUltimaVerificacao() {
        settings.saveCatalogUrl("https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml");
        settings.saveEtag("\"abc\"");
        Instant checked = Instant.parse("2026-12-15T12:00:00Z");
        settings.saveLastCheckedAt(checked);

        assertEquals("\"abc\"", settings.etag());
        assertEquals(checked, settings.lastCheckedAt().orElseThrow());

        settings.saveCatalogUrl("https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml");
        assertEquals("\"abc\"", settings.etag());
        assertEquals(checked, settings.lastCheckedAt().orElseThrow());

        settings.saveCatalogUrl("https://girotodenis.github.io/outro/plugins.xml");
        assertEquals("", settings.etag());
        assertTrue(settings.lastCheckedAt().isEmpty());
        assertEquals("https://girotodenis.github.io/outro/plugins.xml", settings.catalogUrl());
    }

    @Test
    void aplicaLimitesDeConfiguracao() {
        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_BACKUP_KEEP, "0");
        assertEquals(1, settings.backupKeep());

        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_BACKUP_KEEP, "99");
        assertEquals(20, settings.backupKeep());

        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_BACKUP_KEEP, "5");
        assertEquals(5, settings.backupKeep());

        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_BACKUP_KEEP, "abc");
        assertEquals(3, settings.backupKeep());

        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_BACKUP_KEEP, "8");
        System.setProperty(PluginUpdateSettings.KEY_BACKUP_KEEP, "2");
        assertEquals(2, settings.backupKeep());

        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_UPDATE_INTERVAL_HOURS, "-5");
        assertEquals(24, settings.intervalHours());

        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_UPDATE_INTERVAL_HOURS, "48");
        assertEquals(48, settings.intervalHours());

        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_UPDATE_AUTO_CHECK, "false");
        assertFalse(settings.autoCheck());

        settingsService.set(PluginUpdateSettings.NAMESPACE, PluginUpdateSettings.KEY_UPDATE_AUTO_CHECK, "talvez");
        assertTrue(settings.autoCheck());

        System.setProperty(PluginUpdateSettings.KEY_UPDATE_AUTO_CHECK, "false");
        assertFalse(settings.autoCheck());
    }
}
