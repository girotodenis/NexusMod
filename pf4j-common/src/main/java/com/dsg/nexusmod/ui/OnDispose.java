package com.dsg.nexusmod.ui;

/**
 * Chamado quando o controller é descartado definitivamente, por exemplo quando
 * o plugin que o registrou é desativado ou removido. Use este hook para
 * limpar referências estáticas, fechar conexões e encerrar executores.
 */
public interface OnDispose {

	void onDispose();

}
