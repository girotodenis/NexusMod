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
 * Parser seguro do catálogo XML ({@code <plugins schemaVersion="2">}) com
 * suporte legado ao schema v1 com metadados completos inline.
 */
final class PluginCatalogParser {

    static final int LEGACY_SCHEMA_VERSION = 1;
    static final int MINIMAL_SCHEMA_VERSION = 2;
    static final int SUPPORTED_SCHEMA_VERSION = MINIMAL_SCHEMA_VERSION;

    private static final String DOCUMENT_LABEL = "Catálogo XML";
    private static final Pattern PLUGIN_ID = Pattern.compile("^[a-z0-9._-]+$");
    private static final Pattern SHA256 = Pattern.compile("^[0-9a-f]{64}$");

    private PluginCatalogParser() {
    }

    static ParsedCatalog parse(byte[] xml) {
        return parse(xml, false);
    }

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

    static void validateSha256(String sha256, String label) {
        if (sha256 == null || !SHA256.matcher(sha256).matches()) {
            throw invalid(label + ": campo 'sha256' deve ter 64 caracteres hexadecimais minúsculos");
        }
    }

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

    private static PluginUpdateException invalid(String message) {
        return XmlSupport.invalid(DOCUMENT_LABEL, message);
    }
}
