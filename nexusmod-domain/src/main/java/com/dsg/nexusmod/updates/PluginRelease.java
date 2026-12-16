package com.dsg.nexusmod.updates;

import java.time.Instant;

/**
 * Metadados imutáveis de uma versão (release) publicada de um plugin.
 *
 * <p>Este record pertence ao domínio de atualizações e representa o conteúdo
 * lido de um arquivo {@code plugin.xml} publicado no repositório do plugin
 * (ou reconstruído a partir de um backup local por
 * {@code com.dsg.nexusmod.updates.PluginMetadata}). Ele é utilizado pelo
 * serviço de atualização para comparar a versão instalada com a publicada,
 * validar o artefato (checksum e tamanho) e exibir informações ao usuário.</p>
 *
 * <p>O record é imutável e, portanto, seguro para compartilhamento entre
 * threads. A normalização de {@code name} e {@code description} ocorre no
 * construtor compacto: {@code name} vazio ou nulo assume o valor de
 * {@code pluginId}, e {@code description} nulo vira string vazia.</p>
 *
 * @param pluginId      identificador único do plugin; usado também como nome
 *                      padrão quando {@code name} não é informado.
 * @param version       versão SemVer do release (ex.: {@code 1.2.0}),
 *                      interpretada por {@link com.dsg.nexusmod.updates.PluginVersion}.
 * @param minAppVersion versão mínima do aplicativo host exigida por este
 *                      release; releases acima da versão do app são ignorados.
 * @param pageUrl       URL da página informativa do plugin ou do release.
 * @param downloadUrl   URL HTTPS do JAR implantável.
 * @param sha256        hash SHA-256 esperado do JAR, usado na validação de
 *                      integridade antes da instalação.
 * @param sizeBytes     tamanho esperado do JAR em bytes.
 * @param notes         notas de versão (changelog) exibidas ao usuário.
 * @param publishedAt   instante de publicação do release.
 * @param name          nome de exibição do plugin; normalizado para
 *                      {@code pluginId} quando nulo ou em branco.
 * @param description   descrição curta do plugin; normalizada para string
 *                      vazia quando nula.
 */
public record PluginRelease(
        String pluginId,
        String version,
        String minAppVersion,
        String pageUrl,
        String downloadUrl,
        String sha256,
        long sizeBytes,
        String notes,
        Instant publishedAt,
        String name,
        String description) {

    /**
     * Construtor de conveniência sem nome e descrição explícitos.
     *
     * <p>Delega ao construtor canônico preenchendo {@code name} com o
     * {@code pluginId} e {@code description} com string vazia. Útil em
     * chamadas legadas e em testes que só se importam com os dados técnicos
     * do release.</p>
     *
     * @param pluginId      identificador único do plugin.
     * @param version       versão SemVer do release.
     * @param minAppVersion versão mínima do aplicativo host exigida.
     * @param pageUrl       URL da página informativa do plugin ou do release.
     * @param downloadUrl   URL HTTPS do JAR implantável.
     * @param sha256        hash SHA-256 esperado do JAR.
     * @param sizeBytes     tamanho esperado do JAR em bytes.
     * @param notes         notas de versão exibidas ao usuário.
     * @param publishedAt   instante de publicação do release.
     */
    public PluginRelease(
            String pluginId,
            String version,
            String minAppVersion,
            String pageUrl,
            String downloadUrl,
            String sha256,
            long sizeBytes,
            String notes,
            Instant publishedAt) {
        this(pluginId, version, minAppVersion, pageUrl, downloadUrl, sha256, sizeBytes, notes, publishedAt,
                pluginId, "");
    }

    /**
     * Construtor compacto que normaliza os campos de exibição.
     *
     * <p>Se {@code name} for nulo ou contiver apenas espaços, passa a valer o
     * {@code pluginId}; caso contrário, é aplicado {@code trim()}.
     * {@code description} nulo é convertido em string vazia e, quando
     * presente, é aparada. Os demais campos são mantidos como recebidos.</p>
     *
     * @param pluginId      identificador único do plugin.
     * @param version       versão SemVer do release.
     * @param minAppVersion versão mínima do aplicativo host exigida.
     * @param pageUrl       URL da página informativa do plugin ou do release.
     * @param downloadUrl   URL HTTPS do JAR implantável.
     * @param sha256        hash SHA-256 esperado do JAR.
     * @param sizeBytes     tamanho esperado do JAR em bytes.
     * @param notes         notas de versão exibidas ao usuário.
     * @param publishedAt   instante de publicação do release.
     * @param name          nome de exibição do plugin; normalizado no corpo.
     * @param description   descrição curta do plugin; normalizada no corpo.
     */
    public PluginRelease {
        name = name == null || name.isBlank() ? pluginId : name.trim();
        description = description == null ? "" : description.trim();
    }
}
