package com.dsg.nexusmod.ui;

/**
 * Severidade/categoria de uma notificação visual enviada ao
 * {@link com.dsg.nexusmod.controller.NotificationService}.
 *
 * <p>Define como a apresentação deve sinalizar a mensagem ao usuário
 * (ícone, cor e, eventualmente, comportamento interativo).</p>
 *
 * @see com.dsg.nexusmod.controller.NotificationService
 */
public enum TaskNotificationType {
	/**
	 * Operação concluída com sucesso.
	 */
	SUCCESS,
	/**
	 * Mensagem informativa neutra.
	 */
	INFO,
	/**
	 * Solicitação de decisão/confirmação ao usuário.
	 */
	QUESTION,
	/**
	 * Alerta sobre uma condição potencialmente problemática.
	 */
	WARN,
	/**
	 * Indicação de falha/erro em uma operação.
	 */
	ERROR
}
