package com.dsg.nexusmod.updates;

import java.time.Instant;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Parser seguro do {@code plugin.xml} publicado no repositório de cada plugin.
 *
 * <p>O arquivo {@code plugin.xml} descreve o release atual do plugin
 * ({@code version}, {@code downloadUrl}, {@code sha256}, {@code sizeBytes},
 * {@code minAppVersion}, {@code notes} e {@code publishedAt}) e é servido
 * pela URL do plugin cadastrada no catálogo central. Esta classe interpreta o
 * documento usando {@link XmlSupport} (que desativa DOCTYPE e entidades
 * externas, prevenindo ataques XXE) e valida os campos obrigatórios, a
 * coerência entre o {@code id} declarado e o {@code expectedPluginId} do
 * catálogo, o formato SemVer da versão e a URL de download via
 * {@link PluginUpdateUrls}.</p>
 *
 * <p>Todas as falhas de validação ou de leitura são convertidas em
 * {@link PluginUpdateException} com o código
 * {@link PluginUpdateErrorCode#CATALOG_INVALID}.</p>
 */
final class PluginMetadataParser {

    /**
     * Construtor privado: a classe é utilitária e expõe apenas métodos
     * estáticos.
     */
    private PluginMetadataParser() {
    }

    /**
     * Faz o parse e a validação do XML de metadados de um plugin.
     *
     * <p>Ordem das validações: elemento raiz {@code <plugin>}, atributo
     * {@code id} igual ao {@code expectedPluginId}, presença de
     * {@code <release>}, versão SemVer (atributo {@code version} do release ou
     * elemento {@code <version>}), {@code minAppVersion} opcional, resolução da
     * URL de download via {@link PluginUpdateUrls#resolveDownloadUrl}, SHA-256
     * obrigatório no formato hexadecimal de 64 caracteres, tamanho em bytes
     * obrigatório, notas opcionais e data de publicação ISO-8601 opcional.</p>
     *
     * @param xml              conteúdo bruto do arquivo {@code plugin.xml}
     * @param expectedPluginId id do plugin esperado (vindo do catálogo);
     *                         deve coincidir com o {@code id} do XML
     * @param pageUrl          URL base da página do plugin, usada para derivar
     *                         a URL de download padrão
     * @param allowLocalHttp   quando {@code true}, permite HTTP apenas para
     *                         hosts de loopback (uso em testes locais)
     * @return os metadados validados do plugin
     * @throws PluginUpdateException se o XML for inválido, malformado ou
     *                               contiver campos ausentes/incompatíveis
     * @see XmlSupport
     * @see PluginUpdateUrls
     */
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
