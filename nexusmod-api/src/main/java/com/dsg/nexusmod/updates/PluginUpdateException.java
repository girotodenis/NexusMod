package com.dsg.nexusmod.updates;

import java.util.Objects;

public class PluginUpdateException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final PluginUpdateErrorCode errorCode;

    public PluginUpdateException(PluginUpdateErrorCode errorCode, String message) {
        this(errorCode, message, null);
    }

    public PluginUpdateException(PluginUpdateErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    public PluginUpdateException(PluginUpdateErrorCode errorCode, Throwable cause) {
        super(cause == null ? null : cause.getMessage(), cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    public PluginUpdateErrorCode getErrorCode() {
        return errorCode;
    }
}
