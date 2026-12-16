package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Valida as regras de allowlist, normalização e resolução de URLs usadas pelo
 * mecanismo de atualização de plugins, incluindo rejeição de esquemas inseguros,
 * credenciais embutidas e hosts não permitidos.
 */
class PluginUpdateUrlsTest {

    /**
     * Verifica que hosts explicitamente permitidos são aceitos pela allowlist,
     * incluindo subdomínios de {@code github.io}, domínios do GitHub e o domínio do
     * projeto, sem diferenciar maiúsculas de minúsculas.
     */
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

    /**
     * Verifica que hosts fora da allowlist, entradas vazias e {@code null} são
     * rejeitados pela validação de host.
     */
    @Test
    void allowlistRejeitaHostsDesconhecidos() {
        assertFalse(PluginUpdateUrls.isAllowedHost("github.io"));
        assertFalse(PluginUpdateUrls.isAllowedHost("evil.com"));
        assertFalse(PluginUpdateUrls.isAllowedHost("evilgithub.io"));
        assertFalse(PluginUpdateUrls.isAllowedHost("evil6271798ma.com.br"));
        assertFalse(PluginUpdateUrls.isAllowedHost(""));
        assertFalse(PluginUpdateUrls.isAllowedHost(null));
    }

    /**
     * Verifica que a URL da página do plugin é normalizada removendo espaços nas
     * extremidades e garantindo uma barra final.
     */
    @Test
    void normalizaUrlDaPaginaComBarraFinal() {
        assertEquals(
                "https://girotodenis.github.io/nexusmod-plugin-renda/",
                PluginUpdateUrls.normalizePageUrl("  https://girotodenis.github.io/nexusmod-plugin-renda  "));
    }

    /**
     * Verifica que, na ausência de URL explícita de download, o endereço do JAR é
     * derivado da página do plugin no padrão
     * {@code releases/<plugin>-<versao>.jar}.
     */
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

    /**
     * Verifica que uma URL explícita de download, quando fornecida, é preservada
     * sem ser substituída pelo fallback.
     */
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

    /**
     * Verifica que a normalização e a resolução de URLs lançam
     * {@link IllegalArgumentException} para esquemas HTTP, credenciais embutidas,
     * hosts desconhecidos e URLs malformadas.
     */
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

    /**
     * Verifica a validação da URL do catálogo: aceita URLs HTTPS permitidas e
     * rejeita HTTP, credenciais embutidas e hosts malformados com
     * {@link PluginUpdateException} contendo o código
     * {@link PluginUpdateErrorCode#INVALID_CONFIGURATION}.
     */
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
