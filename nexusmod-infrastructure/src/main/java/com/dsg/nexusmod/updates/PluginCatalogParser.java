package com.dsg.nexusmod.updates;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Parser seguro do catálogo XML central de plugins.
 *
 * <p>Suporta o schema atual ({@code <plugins schemaVersion="2">}), no qual cada
 * {@code <plugin>} contém apenas dados de descoberta ({@code id}, {@code name},
 * {@code description} e {@code url}), e o schema legado
 * {@code schemaVersion="1"}, em que os metadados completos do release
 * ({@code version}, {@code downloadUrl}, {@code sha256}, {@code sizeBytes},
 * {@code minAppVersion}, {@code releaseNotes} e {@code publishedAt}) vêm
 * embutidos no próprio catálogo.</p>
 *
 * <p>Toda a leitura passa por {@link XmlSupport}, que desabilita DOCTYPE e
 * entidades externas antes de criar o DOM, evitando XXE e expansão de
 * entidades. Em seguida este parser aplica validações adicionais:
 * <ul>
 *   <li>elemento raiz obrigatoriamente {@code <plugins>} com
 *       {@code schemaVersion} numérico suportado;</li>
 *   <li>{@code id} de plugin único, no formato {@code [a-z0-9._-]+};</li>
 *   <li>URLs normalizadas e restritas à allowlist por
 *       {@link PluginUpdateUrls};</li>
 *   <li>{@code sha256} com 64 dígitos hexadecimais minúsculos;</li>
 *   <li>{@code sizeBytes} positivo e limitado a
 *       {@link PluginUpdateSettings#MAX_JAR_BYTES};</li>
 *   <li>versões SemVer válidas e datas ISO-8601.</li>
 * </ul>
 * Qualquer violação gera {@link PluginUpdateException} com código
 * {@link PluginUpdateErrorCode#CATALOG_INVALID}.</p>
 */
final class PluginCatalogParser {

    /** Versão do schema legado com metadados completos inline. */
    static final int LEGACY_SCHEMA_VERSION = 1;
    /** Versão do schema atual, em que apenas a URL da página do plugin é publicada. */
    static final int MINIMAL_SCHEMA_VERSION = 2;
    /** Maior versão de schema aceita pelo parser. */
    static final int SUPPORTED_SCHEMA_VERSION = MINIMAL_SCHEMA_VERSION;

    private static final String DOCUMENT_LABEL = "Catálogo XML";
    private static final Pattern PLUGIN_ID = Pattern.compile("^[a-z0-9._-]+$");
    private static final Pattern SHA256 = Pattern.compile("^[0-9a-f]{64}$");

    /**
     * Construtor privado para utilitário estático; não deve ser instanciado.
     */
    private PluginCatalogParser() {
    }

    /**
     * Analisa um catálogo XML com a política padrão de URLs (somente HTTPS em
     * hosts permitidos).
     *
     * @param xml conteúdo bruto do arquivo {@code plugins.xml}
     * @return catálogo analisado com schema, data de atualização e entradas
     * @throws PluginUpdateException se o XML for inválido ou não atender ao
     *         formato suportado
     */
    static ParsedCatalog parse(byte[] xml) {
        return parse(xml, false);
    }

    /**
     * Analisa um catálogo XML permitindo, opcionalmente, URLs HTTP/HTTPS em
     * loopback para testes locais.
     *
     * @param xml conteúdo bruto do arquivo {@code plugins.xml}
     * @param allowLocalHttp {@code true} para aceitar hosts de loopback em
     *        HTTP/HTTPS durante a normalização das URLs
     * @return catálogo analisado com schema, data de atualização e entradas
     * @throws PluginUpdateException se o XML for inválido ou contiver URLs,
     *         versões, hash ou tamanho fora das regras
     */
    static ParsedCatalog parse(byte[] xml, boolean allowLocalHttp) {
        Document document = XmlSupport.parseDocument(xml, DOCUMENT_LABEL);
        Element root = document.getDocumentElement();
        if (root == null || !"plugins".equals(root.getTagName())) {
            throw invalid("elemento raiz deve ser <plugins>");
        }
        int schemaVersion = parseSchemaVersion(root);
        Instant updatedAt = parseInstant(
                XmlSupport.optionalChildText(root, "updatedAt"), "updatedAt", null);

        List<CatalogEntry> entries = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        NodeList children = root.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }
            Element element = (Element) node;
            if (!"plugin".equals(element.getTagName())) {
                continue;
            }
            CatalogEntry entry = schemaVersion == LEGACY_SCHEMA_VERSION
                    ? parseLegacyPlugin(element, seenIds, allowLocalHttp)
                    : parseMinimalPlugin(element, seenIds, allowLocalHttp);
            entries.add(entry);
        }
        return new ParsedCatalog(schemaVersion, updatedAt, entries);
    }

    /**
     * Lê e valida o atributo {@code schemaVersion} do elemento raiz.
     *
     * @param root elemento {@code <plugins>}
     * @return versão do schema (1 ou 2)
     * @throws PluginUpdateException se o atributo estiver ausente ou não for
     *         um schema suportado
     */
    private static int parseSchemaVersion(Element root) {
        String raw = root.getAttribute("schemaVersion");
        if (raw == null || raw.isBlank()) {
            throw invalid("atributo schemaVersion ausente em <plugins>");
        }
        int version;
        try {
            version = Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            throw invalid("schemaVersion inválido: " + raw);
        }
        if (version != LEGACY_SCHEMA_VERSION && version != MINIMAL_SCHEMA_VERSION) {
            throw invalid("schemaVersion não suportado: " + version);
        }
        return version;
    }

    /**
     * Analisa uma entrada de plugin no schema v2 (apenas dados de descoberta).
     *
     * @param plugin elemento {@code <plugin>}
     * @param seenIds conjunto usado para rejeitar identificadores duplicados
     * @param allowLocalHttp permite URLs de loopback para testes
     * @return entrada com os dados do catálogo e {@code legacyRelease} nulo
     * @throws PluginUpdateException se algum campo obrigatório for inválido
     */
    private static CatalogEntry parseMinimalPlugin(
            Element plugin,
            Set<String> seenIds,
            boolean allowLocalHttp) {
        String id = parsePluginId(plugin, seenIds);
        String pluginLabel = "plugin '" + id + "'";

        String name = XmlSupport.requiredText(plugin, "name", pluginLabel);
        if (name.isBlank()) {
            throw invalid(pluginLabel + ": campo 'name' não pode ser vazio");
        }
        XmlSupport.requiredElement(plugin, "description", pluginLabel);
        String description = XmlSupport.textOf(plugin, "description");

        String rawUrl = XmlSupport.requiredText(plugin, "url", pluginLabel).trim();
        if (rawUrl.isBlank()) {
            throw invalid(pluginLabel + ": campo 'url' não pode ser vazio");
        }
        String pageUrl;
        try {
            pageUrl = PluginUpdateUrls.normalizePageUrl(rawUrl, allowLocalHttp);
        } catch (IllegalArgumentException ex) {
            throw invalid(pluginLabel + ": campo 'url' inválido: " + ex.getMessage());
        }

        return new CatalogEntry(id, name, description, pageUrl, null);
    }

    /**
     * Analisa uma entrada de plugin no schema legado v1, incluindo os
     * metadados completos do release.
     *
     * @param plugin elemento {@code <plugin>}
     * @param seenIds conjunto usado para rejeitar identificadores duplicados
     * @param allowLocalHttp permite URLs de loopback para testes
     * @return entrada legada contendo o {@link PluginRelease} embutido
     * @throws PluginUpdateException se algum campo obrigatório for inválido
     */
    private static CatalogEntry parseLegacyPlugin(
            Element plugin,
            Set<String> seenIds,
            boolean allowLocalHttp) {
        String id = parsePluginId(plugin, seenIds);
        String pluginLabel = "plugin '" + id + "'";

        String name = XmlSupport.requiredText(plugin, "name", pluginLabel);
        if (name.isBlank()) {
            throw invalid(pluginLabel + ": campo 'name' não pode ser vazio");
        }
        String version = XmlSupport.requiredText(plugin, "version", pluginLabel).trim();
        if (PluginVersion.tryParse(version).isEmpty()) {
            throw invalid(pluginLabel + ": campo 'version' inválido (SemVer): " + version);
        }
        XmlSupport.requiredElement(plugin, "description", pluginLabel);
        String description = XmlSupport.textOf(plugin, "description");

        String rawUrl = XmlSupport.requiredText(plugin, "url", pluginLabel).trim();
        if (rawUrl.isBlank()) {
            throw invalid(pluginLabel + ": campo 'url' não pode ser vazio");
        }
        String pageUrl;
        try {
            pageUrl = PluginUpdateUrls.normalizePageUrl(rawUrl, allowLocalHttp);
        } catch (IllegalArgumentException ex) {
            throw invalid(pluginLabel + ": campo 'url' inválido: " + ex.getMessage());
        }

        String explicitDownloadUrl = XmlSupport.optionalChildText(plugin, "downloadUrl");
        String downloadUrl;
        try {
            downloadUrl = PluginUpdateUrls.resolveDownloadUrl(
                    pageUrl, id, version, explicitDownloadUrl, allowLocalHttp);
        } catch (IllegalArgumentException ex) {
            String field = explicitDownloadUrl != null && !explicitDownloadUrl.isBlank()
                    ? "downloadUrl" : "url";
            throw invalid(pluginLabel + ": campo '" + field + "' inválido: " + ex.getMessage());
        }

        String sha256 = XmlSupport.requiredText(plugin, "sha256", pluginLabel).trim();
        if (!SHA256.matcher(sha256).matches()) {
            throw invalid(pluginLabel + ": campo 'sha256' deve ter 64 caracteres hexadecimais minúsculos");
        }

        String rawSize = XmlSupport.requiredText(plugin, "sizeBytes", pluginLabel).trim();
        long sizeBytes = parseSize(pluginLabel, rawSize);

        String minAppVersion = parseMinAppVersion(
                XmlSupport.optionalChildText(plugin, "minAppVersion"), pluginLabel);

        String notes = XmlSupport.optionalChildText(plugin, "releaseNotes");
        notes = notes == null ? "" : notes.trim();

        Instant publishedAt = parseInstant(
                XmlSupport.optionalChildText(plugin, "publishedAt"), "publishedAt", pluginLabel);

        PluginRelease release = new PluginRelease(
                id,
                version,
                minAppVersion,
                pageUrl,
                downloadUrl,
                sha256,
                sizeBytes,
                notes,
                publishedAt,
                name,
                description);
        return CatalogEntry.fromLegacyRelease(release);
    }

    /**
     * Extrai, valida no padrão permitido e deduplica o atributo {@code id} de
     * um plugin.
     *
     * @param plugin elemento {@code <plugin>}
     * @param seenIds conjunto de identificadores já encontrados
     * @return identificador válido e único
     * @throws PluginUpdateException se o atributo faltar, tiver caracteres
     *         inválidos ou estiver duplicado
     */
    private static String parsePluginId(Element plugin, Set<String> seenIds) {
        String id = plugin.getAttribute("id");
        if (id == null || id.isBlank()) {
            throw invalid("plugin sem atributo id");
        }
        id = id.trim();
        if (!PLUGIN_ID.matcher(id).matches()) {
            throw invalid("plugin '" + id + "': id inválido");
        }
        if (!seenIds.add(id)) {
            throw invalid("plugin '" + id + "': id duplicado");
        }
        return id;
    }

    /**
     * Valida a versão mínima do aplicativo, usando {@code 0.0.0} quando
     * ausente.
     *
     * @param raw texto lido do campo, possivelmente {@code null}
     * @param label rótulo do plugin para compor mensagens de erro
     * @return versão SemVer validada
     * @throws PluginUpdateException se o valor informado não for SemVer válido
     */
    static String parseMinAppVersion(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            return "0.0.0";
        }
        String value = raw.trim();
        if (PluginVersion.tryParse(value).isEmpty()) {
            throw invalid(label + ": campo 'minAppVersion' inválido (SemVer): " + value);
        }
        return value;
    }

    /**
     * Converte e valida o tamanho esperado do JAR em bytes.
     *
     * @param label rótulo do plugin para compor mensagens de erro
     * @param rawSize valor textual de {@code sizeBytes}
     * @return tamanho positivo em bytes
     * @throws PluginUpdateException se o valor não for numérico, não for
     *         positivo ou exceder {@link PluginUpdateSettings#MAX_JAR_BYTES}
     */
    static long parseSize(String label, String rawSize) {
        long sizeBytes;
        try {
            sizeBytes = Long.parseLong(rawSize);
        } catch (NumberFormatException ex) {
            throw invalid(label + ": campo 'sizeBytes' inválido: " + rawSize);
        }
        if (sizeBytes <= 0L) {
            throw invalid(label + ": campo 'sizeBytes' deve ser maior que zero");
        }
        if (sizeBytes > PluginUpdateSettings.MAX_JAR_BYTES) {
            throw invalid(label + ": campo 'sizeBytes' excede o limite de "
                    + PluginUpdateSettings.MAX_JAR_BYTES + " bytes");
        }
        return sizeBytes;
    }

    /**
     * Confirma que um hash SHA-256 tem exatamente 64 caracteres hexadecimais
     * minúsculos.
     *
     * @param sha256 valor a validar
     * @param label rótulo do plugin para compor mensagens de erro
     * @throws PluginUpdateException se o hash for nulo ou estiver fora do
     *         formato esperado
     */
    static void validateSha256(String sha256, String label) {
        if (sha256 == null || !SHA256.matcher(sha256).matches()) {
            throw invalid(label + ": campo 'sha256' deve ter 64 caracteres hexadecimais minúsculos");
        }
    }

    /**
     * Converte um texto ISO-8601 no instante correspondente, tolerando valor
     * ausente/vazio.
     *
     * @param raw texto lido do XML
     * @param field nome do campo para compor a mensagem de erro
     * @param pluginLabel rótulo do plugin; quando {@code null}, usa o catálogo
     *        como prefixo
     * @return instante convertido, ou {@code null} quando {@code raw} é vazio
     * @throws PluginUpdateException se o texto não for uma data ISO-8601
     *         válida
     */
    static Instant parseInstant(String raw, String field, String pluginLabel) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            String prefix = pluginLabel == null ? "catálogo" : pluginLabel;
            throw invalid(prefix + ": campo '" + field + "' com data ISO-8601 inválida: " + raw);
        }
    }

    /**
     * Cria uma exceção de catálogo inválido com o rótulo deste documento.
     *
     * @param message detalhe do erro de formato
     * @return exceção tipada com {@link PluginUpdateErrorCode#CATALOG_INVALID}
     */
    private static PluginUpdateException invalid(String message) {
        return XmlSupport.invalid(DOCUMENT_LABEL, message);
    }
}
