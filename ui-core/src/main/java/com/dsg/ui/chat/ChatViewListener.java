package com.dsg.ui.chat;

/**
 * Listener de atualizações do painel de chat. Deve ser acionado na EDT.
 */
@FunctionalInterface
public interface ChatViewListener {

	void onStateChanged(ChatViewState state);
}
