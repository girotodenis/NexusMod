package com.dsg.ui.controller;


/**
 * Define um componente básico como estrutura de evento. 
 * 
 * <p>
 *  Um evento é um objeto que está relacionado a alguma ação no sistema, 
 *  que normalmente ocasiona em um reação na interface gráfica.
 * </p>
 *
 * <p>
 *  O <code>AbstractEvent</code>, quando gerado deve ser encaminhado a algum
 *  {@link ControllerEventListener}.
 *  Ambos os componentes implementam o design pattern <strong>Observer</strong>.
 * </p>
 * 
 * <p>O evento carrega o <code>target</code> (origem do evento) para que o
 * observador possa identificar qual componente disparou a ação, sem
 * acoplamento direto ao componente de UI.</p>
 *
 * @param <Target> tipo do elemento relacionado a geração do evento.
 * @author Denis Giroto
 * @see ControllerEventListener
 * @see EventoController
 */
public abstract class AbstractEvent<Target> {

	/** Origem (alvo) que disparou o evento. */
	private Target target;

	/**
	 * Cria o evento associado a um alvo.
	 *
	 * @param target elemento que originou o evento
	 */
	public AbstractEvent(Target target) {
		this.target = target;
	}
	
	/**
	 * Retorna o alvo que originou o evento.
	 *
	 * @return o {@code target} informado na construção
	 */
	public Target getTarget() {
		return target;
	}
}