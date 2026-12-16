package com.dsg.nexusmod.ui;

/**
 * Chamado quando a tela associada ao controller deixa de ser exibida (o usuário
 * navegou para outra tela). Use este hook para liberar recursos que só fazem
 * sentido enquanto a tela está visível, como timers, listeners, observers e
 * tarefas em segundo plano.
 *
 * <p>O controller pode ser exibido novamente depois; nesse caso
 * {@link OnChange} é chamado de novo. Para liberação definitiva (plugin
 * desativado ou removido) use {@link OnDispose}.</p>
 */
/**
 * @deprecated use {@link com.dsg.nexusmod.ui.lifecycle.OnHide} on a method instead.
 */
@Deprecated
public interface OnHide {

	void onHide();

}
