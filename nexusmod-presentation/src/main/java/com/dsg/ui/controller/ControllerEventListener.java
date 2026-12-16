package com.dsg.ui.controller;

/**
 * Contrato para componentes com a capacidade de definir tratamento adequado para um evento.
 * 
 * <p>
 *  Em conjunto com <code>AbstractController</code> e {@link AbstractEvent}, esse componente 
 *  é parte do trecho que implementa o design pattern <strong>Observer</strong>.
 * </p>
 * 
 * <p>Implementações atuam como <i>observadores</i>: recebem instâncias de
 * {@link EventoController} contendo o alvo do evento e decidem como atualizar
 * a interface ou disparar novas operações em resposta.</p>
 *
 * @param <M> tipo do Evento que deverá ser tratado.
 * @author Denis Giroto
 * @see EventoController
 * @see AbstractEvent
 */
public interface ControllerEventListener<M extends EventoController<?>> {

	 /**
	  * Trata o evento recebido.
	  *
	  * @param event evento contendo o controller alvo que originou a notificação
	  */
	 public void handleEvent(M event);

}
