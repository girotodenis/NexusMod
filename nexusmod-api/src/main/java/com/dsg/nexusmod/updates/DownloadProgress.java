package com.dsg.nexusmod.updates;

/**
 * Progresso de download de um artefato de plugin (JAR, manifesto etc.).
 *
 * <p>Enviado periodicamente aos consumidores registrados em
 * {@link PluginUpdateService#update(String, Consumer)} e
 * {@link PluginUpdateService#install(String, Consumer)}. Sendo um record, é
 * imutável e seguro para leitura entre threads.</p>
 *
 * @param bytesRead  quantidade de bytes já transferidos
 * @param totalBytes tamanho total esperado em bytes; pode ser {@code -1} ou
 *                   {@code 0} quando desconhecido
 * @param percent    percentual concluído (tipicamente de 0 a 100)
 */
public record DownloadProgress(long bytesRead, long totalBytes, double percent) {
}
