package com.dsg.nexusmod.controller;

import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Segregação do envio de notificações visuais expostas aos plugins.
 */
public interface NotificationService {

	default void addNotification(String message, TaskNotificationType type) {
	}
}
