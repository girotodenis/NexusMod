package com.dsg.nexusmod.chat;

import java.util.Objects;

/**
 * Exceção tipada lançada pelo provedor de chat.
 */
public class ChatProviderException extends Exception {

	private static final long serialVersionUID = 1L;

	private final ChatError error;

	public ChatProviderException(ChatError error) {
		super(Objects.requireNonNull(error, "error").message(), error.cause());
		this.error = error;
	}

	public ChatProviderException(ChatErrorCode code, String message) {
		this(new ChatError(code, message, null));
	}

	public ChatProviderException(ChatErrorCode code, String message, Throwable cause) {
		this(new ChatError(code, message, cause));
	}

	public ChatError error() {
		return error;
	}

	public ChatError getError() {
		return error;
	}

	public ChatErrorCode code() {
		return error.code();
	}
}
