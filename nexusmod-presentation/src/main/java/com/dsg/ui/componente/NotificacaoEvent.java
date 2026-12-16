package com.dsg.ui.componente;

import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Evento simples publicado no {@link com.dsg.nexusmod.events.EventBus} para
 * solicitar a exibição de uma notificação visual ao usuário.
 *
 * <p>O {@code AppController} assina este evento e repassa a mensagem e o tipo
 * ao {@link TaskNotificationManager}, que exibe o cartão de notificação
 * empilhado no canto superior direito da janela. Os campos são mutáveis e não
 * sincronizados; assume-se que o evento seja publicado e consumido na EDT.</p>
 *
 * @see TaskNotificationManager
 * @see com.dsg.nexusmod.ui.TaskNotificationType
 */
public class NotificacaoEvent {
	/**
	 * Texto exibido no corpo da notificação.
	 */
	private String mensagem;
	/**
	 * Tipo da notificação, que determina cor, ícone e título do cartão.
	 */
	private TaskNotificationType tipo;

	/**
	 * Cria um novo evento de notificação.
	 *
	 * @param mensagem texto a exibir na notificação
	 * @param tipo tipo visual da notificação (pode ser {@code null})
	 */
	public NotificacaoEvent(String mensagem, TaskNotificationType tipo) {
		super();
		this.mensagem = mensagem;
		this.tipo = tipo;
	}

	/**
	 * Retorna o texto da notificação.
	 *
	 * @return a mensagem associada ao evento
	 */
	public String getMensagem() {
		return mensagem;
	}

	/**
	 * Retorna o tipo visual da notificação.
	 *
	 * @return o tipo da notificação, ou {@code null} se não informado
	 */
	public TaskNotificationType getTipo() {
		return tipo;
	}

}
