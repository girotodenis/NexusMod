package com.dsg.nexusmod.osgi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.updates.PluginVersion;

/**
 * Testes de {@link AppInfo}.
 *
 * <p>Valida que a versão padrão da aplicação é {@code 0.0.1} e que a versão exposta
 * por {@link AppInfo#VERSION} é um SemVer válido segundo {@link PluginVersion}.</p>
 */
class AppInfoTest {

    /**
     * Verifica que a versão padrão e a versão efetiva da aplicação correspondem a
     * {@code 0.0.1} e que {@link PluginVersion#tryParse(String)} a reconhece.
     *
     * <p>Cenário: consulta as constantes {@link AppInfo#DEFAULT_VERSION} e
     * {@link AppInfo#VERSION}. Resultado esperado: ambas valem {@code 0.0.1} e o
     * parse de {@code VERSION} retorna um valor presente.</p>
     */
    @Test
    void versionPadraoEhSemVer() {
        assertEquals("0.0.1", AppInfo.DEFAULT_VERSION);
        assertTrue(PluginVersion.tryParse(AppInfo.VERSION).isPresent());
        assertEquals("0.0.1", AppInfo.VERSION);
    }
}
