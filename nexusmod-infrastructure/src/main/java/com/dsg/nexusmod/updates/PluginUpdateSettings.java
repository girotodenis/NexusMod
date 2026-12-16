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
 *
 * <p>Centraliza as chaves persistidas (URL do catálogo, ETag, última
 * verificação, auto-check, intervalo em horas e retenção de backups), os
 * limites de segurança (tamanho máximo do catálogo XML e do JAR) e os valores
 * padrão. Valores inválidos ou corrompidos no armazenamento caem para o padrão
 * sem lançar exceção. A URL do catálogo é validada por
 * {@link PluginUpdateUrls#validateCatalogUrl(String)} (HTTPS, host presente e
 * sem credenciais); ao alterá-la, o cache HTTP (ETag e última verificação) é
 * limpo para forçar nova consulta.</p>
 */
public class PluginUpdateSettings {

    /** Namespace do {@link SettingsService} usado para estas configurações. */
    public static final String NAMESPACE = "system";

    /** Chave da URL do catálogo persistida. */
    public static final String KEY_CATALOG_URL = "plugins.catalog.url";
    /** Chave do ETag HTTP do último catálogo baixado. */
    public static final String KEY_CATALOG_ETAG = "plugins.catalog.etag";
    /** Chave da data ISO-8601 da última verificação do catálogo. */
    public static final String KEY_LAST_CHECKED_AT = "plugins.catalog.lastCheckedAt";
    /** Chave booleana que habilita a verificação automática. */
    public static final String KEY_UPDATE_AUTO_CHECK = "plugins.update.autoCheck";
    /** Chave do intervalo de verificação automática, em horas. */
    public static final String KEY_UPDATE_INTERVAL_HOURS = "plugins.update.intervalHours";
    /** Chave da quantidade de backups mantidos por plugin. */
    public static final String KEY_BACKUP_KEEP = "plugins.backup.keep";

    /** System property que sobrepõe a URL do catálogo. */
    public static final String SYSTEM_PROPERTY_CATALOG_URL = "plugins.catalog.url";

    /** URL padrão do catálogo central de plugins. */
    public static final String DEFAULT_CATALOG_URL =
            "https://6271798ma.com.br/plugins.xml";
    /** Valor padrão da verificação automática. */
    public static final boolean DEFAULT_AUTO_CHECK = true;
    /** Intervalo padrão de verificação automática, em horas. */
    public static final int DEFAULT_INTERVAL_HOURS = 24;
    /** Retenção padrão de backups por plugin. */
    public static final int DEFAULT_BACKUP_KEEP = 3;
    /** Menor valor permitido para a retenção de backups. */
    public static final int MIN_BACKUP_KEEP = 1;
    /** Maior valor permitido para a retenção de backups. */
    public static final int MAX_BACKUP_KEEP = 20;

    /** Tamanho máximo aceito para o catálogo XML (256 KiB). */
    public static final int MAX_CATALOG_XML_BYTES = 256 * 1024;
    /** Tamanho máximo aceito para um JAR de plugin (50 MiB). */
    public static final long MAX_JAR_BYTES = 50L * 1024 * 1024;

    /** Serviço de configurações chave/valor onde os valores são persistidos. */
    private final SettingsService settingsService;

    /**
     * Cria as configurações de atualização apoiadas no serviço de settings.
     *
     * @param settingsService serviço de configurações persistidas
     * @throws NullPointerException se {@code settingsService} for nulo
     */
    public PluginUpdateSettings(SettingsService settingsService) {
        this.settingsService = Objects.requireNonNull(settingsService, "settingsService");
    }

    /**
     * Retorna a URL padrão do catálogo central.
     *
     * @return constante {@link #DEFAULT_CATALOG_URL}
     */
    public String defaultCatalogUrl() {
        return DEFAULT_CATALOG_URL;
    }

    /**
     * URL efetiva do catálogo, validada (HTTPS, sem credenciais).
     *
     * <p>Precedência: system property {@value #SYSTEM_PROPERTY_CATALOG_URL} se
     * não vazia (validada e propagando erro de configuração), valor persistido
     * (validado; se inválido cai para o padrão) e, por fim,
     * {@link #DEFAULT_CATALOG_URL}.</p>
     *
     * @return URL HTTPS válida do catálogo
     * @throws PluginUpdateException se a system property contiver URL inválida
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
     *
     * @return URL bruta (system property &gt; valor persistido &gt; padrão),
     *         apenas aparada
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

    /**
     * Retorna a URL do catálogo persistida nas configurações, sem considerar
     * system property e sem validá-la.
     *
     * @return URL persistida aparada ou string vazia se ausente
     */
    public String persistedCatalogUrl() {
        String stored = settingsService.get(NAMESPACE, KEY_CATALOG_URL, "");
        return stored == null ? "" : stored.trim();
    }

    /**
     * Valida, persiste a URL do catálogo e limpa ETag/última verificação
     * quando a URL muda.
     *
     * @param url nova URL do catálogo
     * @throws PluginUpdateException se a URL não for HTTPS/valida ou contiver
     *                               credenciais/host inválido
     */
    public void saveCatalogUrl(String url) {
        String normalized = PluginUpdateUrls.validateCatalogUrl(url);
        String previous = persistedCatalogUrl();
        settingsService.set(NAMESPACE, KEY_CATALOG_URL, normalized);
        if (!normalized.equals(previous)) {
            clearHttpCache();
        }
    }

    /**
     * Retorna o ETag armazenado para o catálogo, usado em requisições
     * condicionais ({@code If-None-Match}).
     *
     * @return ETag aparado ou string vazia se ausente
     */
    public String etag() {
        String value = settingsService.get(NAMESPACE, KEY_CATALOG_ETAG, "");
        return value == null ? "" : value.trim();
    }

    /**
     * Persiste o ETag do catálogo; valores nulos são gravados como vazio.
     *
     * @param etag ETag a salvar (pode ser {@code null})
     */
    public void saveEtag(String etag) {
        settingsService.set(NAMESPACE, KEY_CATALOG_ETAG, etag == null ? "" : etag.trim());
    }

    /**
     * Lê a data/hora da última verificação do catálogo. Valores ausentes ou
     * malformados resultam em {@link Optional#empty()}.
     *
     * @return instante da última verificação, se válido
     */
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

    /**
     * Persiste a data/hora da última verificação do catálogo em formato
     * ISO-8601; {@code null} limpa o valor.
     *
     * @param instant instante a salvar (pode ser {@code null})
     */
    public void saveLastCheckedAt(Instant instant) {
        settingsService.set(NAMESPACE, KEY_LAST_CHECKED_AT, instant == null ? "" : instant.toString());
    }

    /**
     * Limpa o cache HTTP do catálogo, apagando ETag e última verificação para
     * forçar uma nova consulta completa.
     */
    public void clearHttpCache() {
        settingsService.set(NAMESPACE, KEY_CATALOG_ETAG, "");
        settingsService.set(NAMESPACE, KEY_LAST_CHECKED_AT, "");
    }

    /**
     * Indica se a verificação automática do catálogo está habilitada. Aceita
     * apenas {@code true}/{@code false} (sem diferenciar maiúsculas); outros
     * valores ou ausência caem no padrão {@link #DEFAULT_AUTO_CHECK}.
     *
     * @return {@code true} se a verificação automática estiver ativa
     */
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

    /**
     * Retorna o intervalo, em horas, entre verificações automáticas. Valores
     * ausentes, não numéricos ou menores que 1 usam
     * {@link #DEFAULT_INTERVAL_HOURS}.
     *
     * @return intervalo válido em horas
     */
    public int intervalHours() {
        Integer parsed = parseInteger(readRaw(KEY_UPDATE_INTERVAL_HOURS));
        if (parsed == null || parsed < 1) {
            return DEFAULT_INTERVAL_HOURS;
        }
        return parsed;
    }

    /**
     * Retorna a quantidade de backups a manter por plugin, limitada ao
     * intervalo [{@link #MIN_BACKUP_KEEP}, {@link #MAX_BACKUP_KEEP}]. Valores
     * ausentes ou inválidos usam {@link #DEFAULT_BACKUP_KEEP}.
     *
     * @return retenção de backups efetiva
     */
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

    /**
     * Lê um valor bruto respeitando a precedência: system property (se não
     * vazia) e depois {@link SettingsService} no namespace {@link #NAMESPACE}.
     *
     * @param key chave a consultar
     * @return valor bruto ou string vazia se ausente
     */
    private String readRaw(String key) {
        String systemProperty = System.getProperty(key);
        if (systemProperty != null && !systemProperty.isBlank()) {
            return systemProperty;
        }
        return settingsService.get(NAMESPACE, key, "");
    }

    /**
     * Converte uma string em {@link Integer}, retornando {@code null} para
     * valores nulos, em branco ou não numéricos.
     *
     * @param value texto a converter
     * @return inteiro convertido ou {@code null}
     */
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
