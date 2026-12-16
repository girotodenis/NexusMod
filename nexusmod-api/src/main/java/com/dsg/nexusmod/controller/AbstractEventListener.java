package com.dsg.nexusmod.controller;

/**
 * Contrato para componentes capazes de tratar eventos de um tipo específico.
 *
 * <p>Em conjunto com conceitos como {@code AbstractController} e
 * {@code AbstractEvent}, este componente é parte do trecho que implementa o
 * padrão de projeto <strong>Observer</strong>: {@code AbstractEventListener}
 * atua como <i>observador</i> de eventos do tipo {@code M}.</p>
 *
 * <p>Para o barramento de eventos tipado da plataforma, prefira
 * {@link com.dsg.nexusmod.events.EventBus} com assinaturas de
 * {@link com.dsg.nexusmod.events.Subscription}. Este contrato é mantido para
 * compatibilidade com controllers e plugins legados que registram listeners
 * diretamente.</p>
 *
 * <p>A execução de {@link #handleEvent(Object)} ocorre na thread que disparar
 * o evento; implementações que atualizam UI devem garantir a troca para a
 * thread de interface (EDT) ou usar eventos assíncronos do barramento.</p>
 *
 * @param <M> tipo do evento que deverá ser tratado
 * @author Denis Giroto
 */
public interface AbstractEventListener<M> {

	 /**
	  * Trata um evento recebido pelo listener.
	  *
	  * <p>Implementações deve tratar o evento de forma rápida e não-bloqueante;
	  * operações de I/O ou longas devem ser delegadas a outra thread. Exceções
	  * lançadas podem interromper o despacho do evento no emissor.</p>
	  *
	  * @param event evento a ser tratado; a origem define se pode ser {@code null}
	  */
	 public void handleEvent(M event);

}
