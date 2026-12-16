package com.dsg.nexusmod.updates;

import java.time.Instant;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Parser seguro do {@code plugin.xml} publicado no repositório de cada plugin.
 */
final class PluginMetadataParser {

    private PluginMetadataParser() {
    }

    static PluginMetadata parse(
            byte[] xml,
            String expectedPluginId,
            String pageUrl,
            boolean allowLocalHttp) {
        String label = "Metadados do plugin '" + expectedPluginId + "'";
        Document document = XmlSupport.parseDocument(xml, label);
        Element root = document.getDocumentElement();
        if (root == null || !"plugin".equals(root.getTagName())) {
            throw XmlSupport.invalid(label, "elemento raiz deve ser <plugin>");
        }
        String id = root.getAttribute("id");
        if (id == null || id.isBlank()) {
            throw XmlSupport.invalid(label, "campo obrigatório ausente 'id'");
        }
        if (!expectedPluginId.equals(id.trim())) {
            throw XmlSupport.invalid(label,
                    "id '" + id.trim() + "' não corresponde ao plugin do catálogo");
        }

        Element release = XmlSupport.directChild(root, "release");
        if (release == null) {
            throw XmlSupport.invalid(label, "campo obrigatório ausente 'release'");
        }

        String version = release.getAttribute("version");
        if (version == null || version.isBlank()) {
            version = XmlSupport.optionalChildText(root, "version");
        }
        if (version == null || version.isBlank()) {
            throw XmlSupport.invalid(label, "campo obrigatório ausente 'version'");
        }
        version = version.trim();
        if (PluginVersion.tryParse(version).isEmpty()) {
            throw XmlSupport.invalid(label, "campo 'version' inválido (SemVer): " + version);
        }

        String minAppVersion = XmlSupport.optionalChildText(release, "minAppVersion");
        if (minAppVersion == null || minAppVersion.isBlank()) {
            minAppVersion = XmlSupport.optionalChildText(root, "minAppVersion");
        }
        minAppVersion = PluginCatalogParser.parseMinAppVersion(minAppVersion, label);

        String explicitDownloadUrl = XmlSupport.optionalChildText(release, "downloadUrl");
        String downloadUrl;
        try {
            downloadUrl = PluginUpdateUrls.resolveDownloadUrl(
                    pageUrl, expectedPluginId, version, explicitDownloadUrl, allowLocalHttp);
        } catch (IllegalArgumentException ex) {
            String field = explicitDownloadUrl != null && !explicitDownloadUrl.isBlank()
                    ? "downloadUrl" : "url";
            throw XmlSupport.invalid(label, "campo '" + field + "' inválido: " + ex.getMessage());
        }

        String sha256 = XmlSupport.requiredText(release, "sha256", label).trim();
        PluginCatalogParser.validateSha256(sha256, label);

        String rawSize = XmlSupport.requiredText(release, "sizeBytes", label).trim();
        long sizeBytes = PluginCatalogParser.parseSize(label, rawSize);

        String notes = XmlSupport.optionalChildText(release, "notes");
        if (notes == null) {
            notes = XmlSupport.optionalChildText(release, "releaseNotes");
        }
        notes = notes == null ? "" : notes.trim();

        String rawPublishedAt = release.getAttribute("publishedAt");
        if (rawPublishedAt == null || rawPublishedAt.isBlank()) {
            rawPublishedAt = XmlSupport.optionalChildText(release, "publishedAt");
        }
        if (rawPublishedAt == null || rawPublishedAt.isBlank()) {
            rawPublishedAt = XmlSupport.optionalChildText(root, "publishedAt");
        }
        Instant publishedAt = PluginCatalogParser.parseInstant(rawPublishedAt, "publishedAt", label);

        return new PluginMetadata(
                expectedPluginId,
                version,
                minAppVersion,
                downloadUrl,
                sha256,
                sizeBytes,
                notes,
                publishedAt);
    }
}
