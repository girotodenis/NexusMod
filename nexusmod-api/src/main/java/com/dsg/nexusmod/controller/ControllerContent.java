package com.dsg.nexusmod.controller;

/**
 * Contrato mínimo de uma tela/controller fornecida por um plugin. O tipo de
 * retorno não é vinculado a Swing: o plugin pode devolver seu próprio
 * componente de UI e o host (presentation) faz a adaptação.
 *
 * <p>Quando um plugin registra uma tela via {@link com.dsg.nexusmod.ui.ScreenProvider},
 * a fábrica da {@link com.dsg.nexusmod.ui.ScreenDefinition} pode devolver uma
 * instância deste contrato; a camada de apresentação inspeciona o objeto e o
 * adapta para um componente Swing. O host também gerencia o ciclo de vida
 * desse objeto, acionando os métodos anotados com
 * {@link com.dsg.nexusmod.ui.lifecycle.OnInit},
 * {@link com.dsg.nexusmod.ui.lifecycle.OnChange},
 * {@link com.dsg.nexusmod.ui.lifecycle.OnHide} e
 * {@link com.dsg.nexusmod.ui.lifecycle.OnDispose}.</p>
 *
 * @param <T> tipo do componente/objeto de UI devolvido por {@link #getPanel()}
 *            (por exemplo, um {@code JPanel} do próprio plugin)
 * @see Controller
 * @see com.dsg.nexusmod.ui.ScreenDefinition
 */
public interface ControllerContent<T> extends Controller {

	/**
	 * Devolve o componente visual associado a este controller.
	 *
	 * <p>A chamada normalmente é feita pelo host no momento em que a tela é
	 * exibida ou criada. Implementações devem ser idempotentes sempre que
	 * possível, devolvendo a mesma instância a cada chamada, para evitar
	 * recriar componentes Swing a cada navegação.</p>
	 *
	 * @return o componente/conteúdo visual da tela; pode ser {@code null} caso
	 *         o controller não tenha UI própria
	 */
	T getPanel();
}
