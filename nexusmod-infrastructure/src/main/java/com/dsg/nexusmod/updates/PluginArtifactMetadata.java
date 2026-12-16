package com.dsg.nexusmod.updates;

import java.util.List;

/**
 * Metadados extraídos do descritor {@code plugin.properties} de um JAR de
 * plugin durante a validação feita por
 * {@link PluginArtifactValidator#validateDownloadedJar(java.nio.file.Path, PluginRelease)}.
 *
 * <p>Além de confirmar que o descritor interno corresponde ao plugin e à
 * versão anunciados (proteção contra arquivos trocados), o objeto expõe as
 * dependências declaradas em {@code plugin.dependencies}. O
 * {@link DefaultPluginUpdateService} usa essas dependências para baixar e
 * instalar, antes do plugin solicitado, as dependências obrigatórias ausentes,
 * ignorando dependências opcionais e rejeitando ciclos ou versões
 * incompatíveis.</p>
 *
 * @param pluginId valor de {@code plugin.id} lido do descritor
 * @param version valor de {@code plugin.version} lido do descritor
 * @param className valor de {@code plugin.class}, classe principal do plugin
 * @param homepage valor de {@code plugin.homepage}, ou {@code null}
 * @param dependencies dependências declaradas, em lista imutável
 */
public record PluginArtifactMetadata(
        String pluginId,
        String version,
        String className,
        String homepage,
        List<Dependency> dependencies) {

    /**
     * Construtor canônico do registro; normaliza a lista de dependências para
     * uma cópia imutável e nunca nula.
     */
    public PluginArtifactMetadata {
        dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
    }

    /**
     * Construtor de conveniência para artefatos sem dependências declaradas.
     *
     * @param pluginId valor de {@code plugin.id}
     * @param version valor de {@code plugin.version}
     * @param className valor de {@code plugin.class}
     * @param homepage valor de {@code plugin.homepage}, ou {@code null}
     */
    public PluginArtifactMetadata(String pluginId, String version, String className, String homepage) {
        this(pluginId, version, className, homepage, List.of());
    }

    /**
     * Dependência declarada por um plugin em {@code plugin.dependencies}.
     *
     * @param pluginId identificador da dependência
     * @param versionSupport restrição de versão no formato PF4J, por exemplo
     *        {@code >=1.0.0} ou {@code *}
     * @param optional {@code true} quando a sintaxe {@code id?} marca a
     *        dependência como opcional
     */
    public record Dependency(String pluginId, String versionSupport, boolean optional) {
    }
}
