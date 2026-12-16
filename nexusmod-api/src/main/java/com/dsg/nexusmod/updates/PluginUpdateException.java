package com.dsg.nexusmod.updates;

import java.util.Objects;

/**
 * Exceção de runtime lançada pelo subsistema de atualização online de plugins.
 *
 * <p>Carrega sempre um {@link PluginUpdateErrorCode} tipado que categoriza a
 * falha, além da mensagem e causa opcional. É usada em métodos assíncronos por
 * meio de {@link java.util.concurrent.CompletableFuture#failedFuture(Throwable)}
 * (como em {@link DisabledPluginUpdateService}) e em falhas síncronas de
 * validação/configuração.</p>
 *
 * @see PluginUpdateErrorCode
 * @see PluginUpdateService
 */
public class PluginUpdateException extends RuntimeException {

    /** Versão de serialização da classe. */
    private static final long serialVersionUID = 1L;

    /** Código categorizado do erro; nunca {@code null}. */
    private final PluginUpdateErrorCode errorCode;

    /**
     * Cria a exceção com código e mensagem.
     *
     * @param errorCode código categorizado do erro; não pode ser {@code null}
     * @param message   mensagem descritiva
     * @throws NullPointerException se {@code errorCode} for {@code null}
     */
    public PluginUpdateException(PluginUpdateErrorCode errorCode, String message) {
        this(errorCode, message, null);
    }

    /**
     * Cria a exceção com código, mensagem e causa original.
     *
     * @param errorCode código categorizado do erro; não pode ser {@code null}
     * @param message   mensagem descritiva
     * @param cause     causa original; pode ser {@code null}
     * @throws NullPointerException se {@code errorCode} for {@code null}
     */
    public PluginUpdateException(PluginUpdateErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    /**
     * Cria a exceção com código e causa, usando a mensagem da causa.
     *
     * @param errorCode código categorizado do erro; não pode ser {@code null}
     * @param cause     causa original; pode ser {@code null}
     * @throws NullPointerException se {@code errorCode} for {@code null}
     */
    public PluginUpdateException(PluginUpdateErrorCode errorCode, Throwable cause) {
        super(cause == null ? null : cause.getMessage(), cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    /**
     * Retorna o código categorizado do erro.
     *
     * @return código do erro; nunca {@code null}
     */
    public PluginUpdateErrorCode getErrorCode() {
        return errorCode;
    }
}
