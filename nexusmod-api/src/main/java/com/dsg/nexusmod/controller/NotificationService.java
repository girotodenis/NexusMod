package com.dsg.nexusmod.controller;

import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Segregação do envio de notificações visuais expostas aos plugins.
 *
 * <p>Faz parte da agregação {@link UiHost} e permite que plugins informem o
 * usuário sobre o resultado de operações (sucesso, informação, alerta, erro ou
 * pergunta) sem conhecer os componentes Swing usados pela apresentação.</p>
 *
 * @see UiHost
 * @see TaskNotificationType
 */
public interface NotificationService {

	/**
	 * Envia uma notificação ao usuário.
	 *
	 * <p>A implementação padrão não faz nada. A implementação real exibe a
	 * mensagem na área de notificações/log da aplicação com o ícone e a
	 * severidade indicados pelo tipo; notificações do tipo
	 * {@link TaskNotificationType#QUESTION} podem exigir interação do usuário
	 * e, portanto, devem ser disparadas a partir da thread de interface.</p>
	 *
	 * @param message texto da notificação; recomenda-se mensagem não nula e
	 *                legível pelo usuário final
	 * @param type    tipo/severidade da notificação; se {@code null}, a
	 *                implementação decide um padrão (normalmente
	 *                {@link TaskNotificationType#INFO})
	 */
	default void addNotification(String message, TaskNotificationType type) {
	}
}
