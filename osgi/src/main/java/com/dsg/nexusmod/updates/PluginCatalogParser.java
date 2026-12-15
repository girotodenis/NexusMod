package com.dsg.nexusmod.updates;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Parser seguro do catálogo XML v1 ({@code <plugins schemaVersion="1">}).
 */
final class PluginCatalogParser {

    static final int SUPPORTED_SCHEMA_VERSION = 1;

    private static final Pattern PLUGIN_ID = Pattern.compile("^[a-z0-9._-]+$");
    private static final Pattern SHA256 = Pattern.compile("^[0-9a-f]{64}$");

    private PluginCatalogParser() {
    }

    static PluginCatalog parse(byte[] xml) {
        if (xml == null || xml.length == 0) {
            throw invalid("documento XML vazio");
        }
        Document document;
        try {
            DocumentBuilderFactory factory = secureFactory();
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("Entidades externas não são permitidas");
            });
            builder.setErrorHandler(new SilentErrorHandler());
            document = builder.parse(new ByteArrayInputStream(xml));
        } catch (SAXParseException ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_INVALID,
                    "Catálogo XML inválido: XML malformado ou com DOCTYPE não permitido ("
                            + ex.getMessage() + ")",
                    ex);
        } catch (PluginUpdateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new PluginUpdateException(
                    PluginUpdateErrorCode.CATALOG_INVALID,
                    "Catálogo XML inválido: não foi possível interpretar o XML",
                    ex);
        }

        Element root = document.getDocumentElement();
        if (root == null || !"plugins".equals(root.getTagName())) {
            throw invalid("elemento raiz deve ser <plugins>");
        }
        int schemaVersion = parseSchemaVersion(root);
        Instant updatedAt = parseInstant(optionalChildText(root, "updatedAt"), "updatedAt", null);

        List<PluginRelease> releases = new ArrayList<>();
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
            PluginRelease release = parsePlugin(element, seenIds);
            releases.add(release);
        }
        return new PluginCatalog(schemaVersion, updatedAt, releases);
    }

    private static DocumentBuilderFactory secureFactory() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        factory.setValidating(false);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory;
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
        if (version != SUPPORTED_SCHEMA_VERSION) {
            throw invalid("schemaVersion não suportado: " + version);
        }
        return version;
    }

    private static PluginRelease parsePlugin(Element plugin, Set<String> seenIds) {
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
        String pluginLabel = "plugin '" + id + "'";

        String name = requiredText(plugin, "name", pluginLabel);
        if (name.isBlank()) {
            throw invalid(pluginLabel + ": campo 'name' não pode ser vazio");
        }
        String version = requiredText(plugin, "version", pluginLabel).trim();
        if (PluginVersion.tryParse(version).isEmpty()) {
            throw invalid(pluginLabel + ": campo 'version' inválido (SemVer): " + version);
        }
        requiredElement(plugin, "description", pluginLabel);
        String description = textOf(plugin, "description");

        String rawUrl = requiredText(plugin, "url", pluginLabel).trim();
        if (rawUrl.isBlank()) {
            throw invalid(pluginLabel + ": campo 'url' não pode ser vazio");
        }
        String pageUrl;
        try {
            pageUrl = PluginUpdateUrls.normalizePageUrl(rawUrl);
        } catch (IllegalArgumentException ex) {
            throw invalid(pluginLabel + ": campo 'url' inválido: " + ex.getMessage());
        }

        String explicitDownloadUrl = optionalChildText(plugin, "downloadUrl");
        String downloadUrl;
        try {
            downloadUrl = PluginUpdateUrls.resolveDownloadUrl(pageUrl, id, version, explicitDownloadUrl);
        } catch (IllegalArgumentException ex) {
            String field = explicitDownloadUrl != null && !explicitDownloadUrl.isBlank()
                    ? "downloadUrl" : "url";
            throw invalid(pluginLabel + ": campo '" + field + "' inválido: " + ex.getMessage());
        }

        String sha256 = requiredText(plugin, "sha256", pluginLabel).trim();
        if (!SHA256.matcher(sha256).matches()) {
            throw invalid(pluginLabel + ": campo 'sha256' deve ter 64 caracteres hexadecimais minúsculos");
        }

        String rawSize = requiredText(plugin, "sizeBytes", pluginLabel).trim();
        long sizeBytes;
        try {
            sizeBytes = Long.parseLong(rawSize);
        } catch (NumberFormatException ex) {
            throw invalid(pluginLabel + ": campo 'sizeBytes' inválido: " + rawSize);
        }
        if (sizeBytes <= 0L) {
            throw invalid(pluginLabel + ": campo 'sizeBytes' deve ser maior que zero");
        }
        if (sizeBytes > PluginUpdateSettings.MAX_JAR_BYTES) {
            throw invalid(pluginLabel + ": campo 'sizeBytes' excede o limite de "
                    + PluginUpdateSettings.MAX_JAR_BYTES + " bytes");
        }

        String minAppVersion = optionalChildText(plugin, "minAppVersion");
        if (minAppVersion == null || minAppVersion.isBlank()) {
            minAppVersion = "0.0.0";
        } else {
            minAppVersion = minAppVersion.trim();
            if (PluginVersion.tryParse(minAppVersion).isEmpty()) {
                throw invalid(pluginLabel + ": campo 'minAppVersion' inválido (SemVer): " + minAppVersion);
            }
        }

        String notes = optionalChildText(plugin, "releaseNotes");
        notes = notes == null ? "" : notes.trim();

        Instant publishedAt = parseInstant(
                optionalChildText(plugin, "publishedAt"), "publishedAt", pluginLabel);

        return new PluginRelease(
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
    }

    private static String requiredText(Element parent, String tagName, String pluginLabel) {
        Element child = requiredElement(parent, tagName, pluginLabel);
        return child.getTextContent() == null ? "" : child.getTextContent().trim();
    }

    private static Element requiredElement(Element parent, String tagName, String pluginLabel) {
        Element child = directChild(parent, tagName);
        if (child == null) {
            throw invalid(pluginLabel + ": campo obrigatório ausente '" + tagName + "'");
        }
        return child;
    }

    private static String textOf(Element parent, String tagName) {
        Element child = directChild(parent, tagName);
        if (child == null) {
            return "";
        }
        return child.getTextContent() == null ? "" : child.getTextContent().trim();
    }

    private static String optionalChildText(Element parent, String tagName) {
        Element child = directChild(parent, tagName);
        if (child == null) {
            return null;
        }
        return child.getTextContent() == null ? "" : child.getTextContent().trim();
    }

    private static Element directChild(Element parent, String tagName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && tagName.equals(node.getNodeName())) {
                return (Element) node;
            }
        }
        return null;
    }

    private static Instant parseInstant(String raw, String field, String pluginLabel) {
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
        return new PluginUpdateException(
                PluginUpdateErrorCode.CATALOG_INVALID,
                "Catálogo XML inválido: " + message);
    }

    private static final class SilentErrorHandler implements ErrorHandler {

        @Override
        public void warning(SAXParseException exception) {
            // Ignora avisos do parser.
        }

        @Override
        public void error(SAXParseException exception) throws SAXException {
            throw exception;
        }

        @Override
        public void fatalError(SAXParseException exception) throws SAXException {
            throw exception;
        }
    }
}
