package com.dsg.ui.chat;

/**
 * Estado visual de um cartão de chamada de ferramenta no painel de chat.
 */
public enum ToolCardStatus {
	WAITING_APPROVAL("Aguardando aprovação"),
	RUNNING("Executando"),
	SUCCESS("Sucesso"),
	FAILURE("Falha");

	private final String label;

	ToolCardStatus(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
