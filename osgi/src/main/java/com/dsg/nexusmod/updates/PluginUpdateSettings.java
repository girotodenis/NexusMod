package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.Optional;

import com.dsg.nexusmod.ui.SettingsService;

/**
 * Configurações da atualização online de plugins, persistidas no namespace
 * {@code system}. Precedência: system property &gt; {@link SettingsService} &gt;
 * valor padrão.
 */
public class PluginUpdateSettings {

    public static final String NAMESPACE = "system";

    public static final String KEY_CATALOG_URL = "plugins.catalog.url";
    public static final String KEY_CATALOG_ETAG = "plugins.catalog.etag";
    public static final String KEY_LAST_CHECKED_AT = "plugins.catalog.lastCheckedAt";
    public static final String KEY_UPDATE_AUTO_CHECK = "plugins.update.autoCheck";
    public static final String KEY_UPDATE_INTERVAL_HOURS = "plugins.update.intervalHours";
    public static final String KEY_BACKUP_KEEP = "plugins.backup.keep";

    public static final String SYSTEM_PROPERTY_CATALOG_URL = "plugins.catalog.url";

    public static final String DEFAULT_CATALOG_URL =
            "https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml";
    public static final boolean DEFAULT_AUTO_CHECK = true;
    public static final int DEFAULT_INTERVAL_HOURS = 24;
    public static final int DEFAULT_BACKUP_KEEP = 3;
    public static final int MIN_BACKUP_KEEP = 1;
    public static final int MAX_BACKUP_KEEP = 20;

    public static final int MAX_CATALOG_XML_BYTES = 256 * 1024;
    public static final long MAX_JAR_BYTES = 50L * 1024 * 1024;

    private final SettingsService settingsService;

    public PluginUpdateSettings(SettingsService settingsService) {
        this.settingsService = Objects.requireNonNull(settingsService, "settingsService");
    }

    public String defaultCatalogUrl() {
        return DEFAULT_CATALOG_URL;
    }

    /**
     * URL efetiva do catálogo, validada (HTTPS, sem credenciais).
     */
    public String catalogUrl() {
        String systemProperty = System.getProperty(SYSTEM_PROPERTY_CATALOG_URL);
        if (systemProperty != null && !systemProperty.isBlank()) {
            return PluginUpdateUrls.validateCatalogUrl(systemProperty);
        }
        String stored = settingsService.get(NAMESPACE, KEY_CATALOG_URL, "");
        if (stored != null && !stored.isBlank()) {
            try {
                return PluginUpdateUrls.validateCatalogUrl(stored);
            } catch (PluginUpdateException ex) {
                return DEFAULT_CATALOG_URL;
            }
        }
        return DEFAULT_CATALOG_URL;
    }

    /**
     * URL efetiva sem validação de esquema/host; uso interno e testes locais.
     */
    String rawCatalogUrl() {
        String systemProperty = System.getProperty(SYSTEM_PROPERTY_CATALOG_URL);
        if (systemProperty != null && !systemProperty.isBlank()) {
            return systemProperty.trim();
        }
        String stored = settingsService.get(NAMESPACE, KEY_CATALOG_URL, "");
        if (stored != null && !stored.isBlank()) {
            return stored.trim();
        }
        return DEFAULT_CATALOG_URL;
    }

    public String persistedCatalogUrl() {
        String stored = settingsService.get(NAMESPACE, KEY_CATALOG_URL, "");
        return stored == null ? "" : stored.trim();
    }

    /**
     * Valida, persiste a URL do catálogo e limpa ETag/última verificação
     * quando a URL muda.
     */
    public void saveCatalogUrl(String url) {
        String normalized = PluginUpdateUrls.validateCatalogUrl(url);
        String previous = persistedCatalogUrl();
        settingsService.set(NAMESPACE, KEY_CATALOG_URL, normalized);
        if (!normalized.equals(previous)) {
            clearHttpCache();
        }
    }

    public String etag() {
        String value = settingsService.get(NAMESPACE, KEY_CATALOG_ETAG, "");
        return value == null ? "" : value.trim();
    }

    public void saveEtag(String etag) {
        settingsService.set(NAMESPACE, KEY_CATALOG_ETAG, etag == null ? "" : etag.trim());
    }

    public Optional<Instant> lastCheckedAt() {
        String value = settingsService.get(NAMESPACE, KEY_LAST_CHECKED_AT, "");
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Instant.parse(value.trim()));
        } catch (DateTimeParseException ex) {
            return Optional.empty();
        }
    }

    public void saveLastCheckedAt(Instant instant) {
        settingsService.set(NAMESPACE, KEY_LAST_CHECKED_AT, instant == null ? "" : instant.toString());
    }

    public void clearHttpCache() {
        settingsService.set(NAMESPACE, KEY_CATALOG_ETAG, "");
        settingsService.set(NAMESPACE, KEY_LAST_CHECKED_AT, "");
    }

    public boolean autoCheck() {
        String raw = readRaw(KEY_UPDATE_AUTO_CHECK);
        if (raw == null || raw.isBlank()) {
            return DEFAULT_AUTO_CHECK;
        }
        String trimmed = raw.trim();
        if ("true".equalsIgnoreCase(trimmed)) {
            return true;
        }
        if ("false".equalsIgnoreCase(trimmed)) {
            return false;
        }
        return DEFAULT_AUTO_CHECK;
    }

    public int intervalHours() {
        Integer parsed = parseInteger(readRaw(KEY_UPDATE_INTERVAL_HOURS));
        if (parsed == null || parsed < 1) {
            return DEFAULT_INTERVAL_HOURS;
        }
        return parsed;
    }

    public int backupKeep() {
        Integer parsed = parseInteger(readRaw(KEY_BACKUP_KEEP));
        if (parsed == null) {
            return DEFAULT_BACKUP_KEEP;
        }
        if (parsed < MIN_BACKUP_KEEP) {
            return MIN_BACKUP_KEEP;
        }
        if (parsed > MAX_BACKUP_KEEP) {
            return MAX_BACKUP_KEEP;
        }
        return parsed;
    }

    private String readRaw(String key) {
        String systemProperty = System.getProperty(key);
        if (systemProperty != null && !systemProperty.isBlank()) {
            return systemProperty;
        }
        return settingsService.get(NAMESPACE, key, "");
    }

    private static Integer parseInteger(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
