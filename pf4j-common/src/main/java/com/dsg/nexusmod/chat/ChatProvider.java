package com.dsg.nexusmod.chat;

/**
 * Contrato neutro de provedor de chat com streaming e cancelamento
 * cooperativo. Implementações de rede devem rodar fora da EDT.
 */
public interface ChatProvider {

	default String id() {
		return getClass().getName();
	}

	/**
	 * Envia a requisição, publicando eventos incrementais no listener e
	 * respeitando o token de cancelamento. Erros são reportados como
	 * {@link ChatProviderException} tipada.
	 */
	ChatResponse complete(ChatRequest request, ChatStreamListener listener, ChatCancellation cancellation)
			throws ChatProviderException;

	default ChatResponse complete(ChatRequest request) throws ChatProviderException {
		return complete(request, ChatStreamListener.noop(), new ChatCancellation());
	}

	default ChatResponse complete(ChatRequest request, ChatStreamListener listener) throws ChatProviderException {
		return complete(request, listener, new ChatCancellation());
	}
}
