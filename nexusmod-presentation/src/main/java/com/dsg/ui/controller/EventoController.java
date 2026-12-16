package com.dsg.ui.controller;

import com.dsg.nexusmod.controller.Controller;

/**
 * Envolve um {@link Controller} alvo para representar a origem de um evento
 * direcionado aos observadores ({@link ControllerEventListener}).
 *
 * <p>Funciona como um envelope tipado: o observador recebe o
 * {@code EventoController} e consulta {@link #target()} para recuperar o
 * controller que originou a ação, evitando que cada evento declare um tipo
 * concreto distinto apenas para o alvo. Os nomes dos tipos preservam o
 * vocabulário original em português do padrão Observer utilizado na base.</p>
 *
 * @param <E> tipo do controller alvo
 * @see ControllerEventListener
 */
public class EventoController<E extends Controller> {
	
	/** Controller alvo associado ao evento. */
	private E controllerAlvo;

	/**
	 * Cria o envelope com o controller alvo.
	 *
	 * @param controllerAlvo controller que originou o evento
	 */
	public EventoController(E controllerAlvo) {
		this.controllerAlvo = controllerAlvo;
	}
	
	/**
	 * Retorna o controller alvo associado ao evento.
	 *
	 * @return controller alvo
	 */
	public E target() {
		return controllerAlvo;
	}
	
}
