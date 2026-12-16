package com.dsg.nexusmod.ui;

/**
 * Chamado quando o controller é descartado definitivamente, por exemplo quando
 * o plugin que o registrou é desativado ou removido. Use este hook para
 * limpar referências estáticas, fechar conexões e encerrar executores.
 */
/**
 * @deprecated use {@link com.dsg.nexusmod.ui.lifecycle.OnDispose} on a method instead.
 */
@Deprecated
public interface OnDispose {

	void onDispose();

}
