package com.dsg.nexusmod.json;

/**
 * Valor JSON imutável em memória.
 *
 * <p>É a raiz do modelo JSON mínimo do NexusMod, sem dependências externas e
 * sem parser/escritor textual. Implementações são seladas e imutáveis: podem
 * ser compartilhadas com segurança entre threads e classloaders de plugins,
 * pois vivem no artefato {@code nexusmod-api}.</p>
 *
 * <p>Não há operações de conversão de texto JSON nesta API; quem precisar ler
 * ou escrever JSON textual (HTTP, arquivos etc.) deve fazer isso em seu
 * próprio plugin e converter para este modelo.</p>
 */
public sealed interface JsonValue
        permits JsonObject, JsonArray, JsonString, JsonNumber, JsonBoolean, JsonNull {

    /**
     * Converte este valor para objetos Java padrão.
     *
     * @return {@code Map} imutável, {@code List} imutável, {@code String},
     *         {@code BigDecimal}, {@code Boolean} ou {@code null}
     */
    Object toJavaObject();
}
