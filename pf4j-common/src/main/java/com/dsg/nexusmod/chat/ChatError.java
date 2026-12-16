package com.dsg.nexusmod.chat;

/**
 * Erro estruturado de uma conversa ou chamada a provedor.
 */
public record ChatError(ChatErrorCode code, String message, Throwable cause) {

	public ChatError {
		code = code == null ? ChatErrorCode.UNKNOWN : code;
		message = message == null ? "" : message;
	}

	public ChatError(ChatErrorCode code, String message) {
		this(code, message, null);
	}

	public static ChatError of(ChatErrorCode code, String message) {
		return new ChatError(code, message, null);
	}

	public static ChatError cancelled() {
		return new ChatError(ChatErrorCode.CANCELLED, "Operação cancelada", null);
	}

	public ChatError withCause(Throwable newCause) {
		return new ChatError(code, message, newCause);
	}

	public ChatError withMessage(String newMessage) {
		return new ChatError(code, newMessage, cause);
	}

	public boolean isCancelled() {
		return code == ChatErrorCode.CANCELLED;
	}
}
