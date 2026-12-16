package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.updates.PluginVersion;

/**
 * Metadados estáticos do aplicativo host.
 *
 * <p>Concentra a versão do host (lida da propriedade de sistema
 * {@code app.version} e validada com {@link PluginVersion}) e o valor padrão
 * usado quando nenhuma versão válida é configurada. A versão do host é usada
 * na validação de compatibilidade de plugins ({@code requires}) durante a
 * inspeção e instalação.</p>
 *
 * <p>Esta classe é utilitária e não pode ser instanciada. A resolução ocorre
 * uma única vez na inicialização da classe; alterar {@code app.version} após o
 * carregamento não tem efeito.</p>
 */
public final class AppInfo {

    /**
     * Versão padrão do host, usada quando {@code app.version} não está definida
     * ou possui formato inválido.
     */
    public static final String DEFAULT_VERSION = "0.0.1";
    /**
     * Versão efetiva do host, resolvida uma única vez na inicialização da
     * classe a partir de {@code app.version} (ou {@link #DEFAULT_VERSION}).
     */
    public static final String VERSION = resolveVersion();

    /**
     * Construtor privado para impedir instanciação da classe utilitária.
     */
    private AppInfo() {
    }

    /**
     * Resolve a versão do host a partir da propriedade de sistema
     * {@code app.version}.
     *
     * <p>Se a propriedade estiver ausente, em branco ou não representar uma
     * versão válida segundo {@link PluginVersion#tryParse(String)}, retorna
     * {@link #DEFAULT_VERSION}; caso contrário retorna o valor aparado.</p>
     *
     * @return versão válida do host ou {@link #DEFAULT_VERSION}
     */
    private static String resolveVersion() {
        String configured = System.getProperty("app.version");
        if (configured == null || configured.isBlank()) {
            return DEFAULT_VERSION;
        }
        String trimmed = configured.trim();
        return PluginVersion.tryParse(trimmed).isPresent() ? trimmed : DEFAULT_VERSION;
    }
}
