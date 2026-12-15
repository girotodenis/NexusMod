package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PluginUpdateUrlsTest {

    @Test
    void allowlistAceitaHostsPermitidos() {
        assertTrue(PluginUpdateUrls.isAllowedHost("girotodenis.github.io"));
        assertTrue(PluginUpdateUrls.isAllowedHost("sub.foo.github.io"));
        assertTrue(PluginUpdateUrls.isAllowedHost("github.com"));
        assertTrue(PluginUpdateUrls.isAllowedHost("raw.githubusercontent.com"));
        assertTrue(PluginUpdateUrls.isAllowedHost("objects.githubusercontent.com"));
        assertTrue(PluginUpdateUrls.isAllowedHost("6271798ma.com.br"));
        assertTrue(PluginUpdateUrls.isAllowedHost("6271798MA.COM.BR"));
        assertTrue(PluginUpdateUrls.isAllowedHost("GITHUB.COM"));
    }

    @Test
    void allowlistRejeitaHostsDesconhecidos() {
        assertFalse(PluginUpdateUrls.isAllowedHost("github.io"));
        assertFalse(PluginUpdateUrls.isAllowedHost("evil.com"));
        assertFalse(PluginUpdateUrls.isAllowedHost("evilgithub.io"));
        assertFalse(PluginUpdateUrls.isAllowedHost("evil6271798ma.com.br"));
        assertFalse(PluginUpdateUrls.isAllowedHost(""));
        assertFalse(PluginUpdateUrls.isAllowedHost(null));
    }

    @Test
    void normalizaUrlDaPaginaComBarraFinal() {
        assertEquals(
                "https://girotodenis.github.io/nexusmod-plugin-renda/",
                PluginUpdateUrls.normalizePageUrl("  https://girotodenis.github.io/nexusmod-plugin-renda  "));
    }

    @Test
    void resolveFallbackDeDownload() {
        String download = PluginUpdateUrls.resolveDownloadUrl(
                "https://girotodenis.github.io/nexusmod-plugin-renda/",
                "renda-plugin",
                "1.0.0",
                null);
        assertEquals(
                "https://girotodenis.github.io/nexusmod-plugin-renda/releases/renda-plugin-1.0.0.jar",
                download);
    }

    @Test
    void usaDownloadUrlExplicitoQuandoPresente() {
        String explicit = "https://github.com/girotodenis/plugin-renda/releases/download/v1.0.0/renda.jar";
        String download = PluginUpdateUrls.resolveDownloadUrl(
                "https://girotodenis.github.io/nexusmod-plugin-renda/",
                "renda-plugin",
                "1.0.0",
                explicit);
        assertEquals(explicit, download);
    }

    @Test
    void rejeitaHttpCredenciaisEHostsDesconhecidos() {
        assertThrows(IllegalArgumentException.class,
                () -> PluginUpdateUrls.normalizePageUrl("http://girotodenis.github.io/plugin/"));
        assertThrows(IllegalArgumentException.class,
                () -> PluginUpdateUrls.normalizePageUrl("https://user:pass@girotodenis.github.io/plugin/"));
        assertThrows(IllegalArgumentException.class,
                () -> PluginUpdateUrls.normalizePageUrl("https://evil.com/plugin/"));
        assertThrows(IllegalArgumentException.class,
                () -> PluginUpdateUrls.normalizeDownloadUrl("http://github.com/a/b.jar"));
        assertThrows(IllegalArgumentException.class,
                () -> PluginUpdateUrls.normalizePageUrl("not a url"));
    }

    @Test
    void validaUrlDoCatalogo() {
        assertEquals(
                "https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml",
                PluginUpdateUrls.validateCatalogUrl(
                        "https://girotodenis.github.io/nexusmod-plugins-index/plugins.xml"));

        PluginUpdateException httpError = assertThrows(PluginUpdateException.class,
                () -> PluginUpdateUrls.validateCatalogUrl("http://example.com/plugins.xml"));
        assertEquals(PluginUpdateErrorCode.INVALID_CONFIGURATION, httpError.getErrorCode());

        PluginUpdateException credsError = assertThrows(PluginUpdateException.class,
                () -> PluginUpdateUrls.validateCatalogUrl("https://user:secret@example.com/plugins.xml"));
        assertEquals(PluginUpdateErrorCode.INVALID_CONFIGURATION, credsError.getErrorCode());

        PluginUpdateException malformedError = assertThrows(PluginUpdateException.class,
                () -> PluginUpdateUrls.validateCatalogUrl("https://exa mple.com/plugins.xml"));
        assertEquals(PluginUpdateErrorCode.INVALID_CONFIGURATION, malformedError.getErrorCode());
    }
}
