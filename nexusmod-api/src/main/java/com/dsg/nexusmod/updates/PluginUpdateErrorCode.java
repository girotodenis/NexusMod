package com.dsg.nexusmod.updates;

/**
 * Códigos de erro do subsistema de atualização online de plugins.
 *
 * <p>Usados em {@link PluginUpdateException#getErrorCode()} e nos status de
 * atualização para que a UI e os plugins identifiquem a natureza da falha
 * (catálogo, download, checksum, instalação, rollback etc.) de forma estável e
 * independente de texto.</p>
 *
 * @see PluginUpdateException
 * @see PluginUpdateService
 * @see PluginUpdateStatus
 */
public enum PluginUpdateErrorCode {
/**
 * O catálogo de plugins não pôde ser obtido do servidor.
 */
    CATALOG_UNAVAILABLE,
/**
 * O catálogo obtido não é um XML válido ou não segue o esquema esperado.
 */
    CATALOG_INVALID,
/**
 * O catálogo excedeu o tamanho máximo permitido.
 */
    CATALOG_TOO_LARGE,
/**
 * Configuração do serviço de atualização inválida (URL, caminhos etc.).
 */
    INVALID_CONFIGURATION,
/**
 * Falha ao baixar um artefato do repositório do plugin.
 */
    DOWNLOAD_FAILED,
/**
 * O arquivo baixado excedeu o limite máximo de tamanho.
 */
    DOWNLOAD_TOO_LARGE,
/**
 * O hash SHA-256 do artefato baixado não confere com o esperado.
 */
    CHECKSUM_MISMATCH,
/**
 * O tamanho do artefato baixado difere do informado no manifesto.
 */
    SIZE_MISMATCH,
/**
 * O artefato baixado ou publicado é inválido (jar/descritor malformado).
 */
    INVALID_ARTIFACT,
/**
 * Não há atualização disponível ou o serviço está desabilitado.
 */
    UPDATE_NOT_AVAILABLE,
/**
 * Não há instalação remota disponível para o plugin solicitado.
 */
    INSTALL_NOT_AVAILABLE,
/**
 * Não há versão anterior disponível para rollback.
 */
    ROLLBACK_UNAVAILABLE,
/**
 * Já existe uma operação de atualização/instalação em andamento.
 */
    OPERATION_IN_PROGRESS,
/**
 * Falha ao instalar a nova versão do plugin.
 */
    INSTALL_FAILED,
/**
 * Falha ao restaurar a versão anterior durante o rollback.
 */
    ROLLBACK_FAILED,
/**
 * Erro de entrada/saída no manuseio de arquivos locais.
 */
    IO_ERROR
}
