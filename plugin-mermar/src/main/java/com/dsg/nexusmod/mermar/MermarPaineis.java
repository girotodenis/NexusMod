package com.dsg.nexusmod.mermar;

import com.dsg.nexusmod.controller.UiHost;

/**
 * Identificadores e operações comuns dos painéis laterais contribuídos pelo
 * plugin Mermar.
 */
final class MermarPaineis {

	static final String ACOES = "mermar.acoes";
	static final String INFORMACOES = "mermar.informacoes";

	private MermarPaineis() {
	}

	static void fecharSeVisiveis(UiHost host, MermarEstadoJogo estado) {
		if (host == null || estado == null) {
			return;
		}
		boolean visivel = estado.painelAcoesVisivel() || estado.painelInformacoesVisivel();
		estado.definirPainelAcoesVisivel(false);
		estado.definirPainelInformacoesVisivel(false);
		if (visivel) {
			host.closeSidePanel();
		}
	}
}
