package com.dsg.nexusmod.controller;

import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Interface agregadora histórica do controller raiz.
 *
 * @deprecated use as interfaces segregadas {@link MenuHost},
 *             {@link SidePanelHost}, {@link NotificationService},
 *             {@link WindowService} e {@link ThemeService}.
 */
@Deprecated
public interface ControllerRoot extends MenuHost, SidePanelHost, NotificationService, WindowService, ThemeService {

	/**
	 * Publica um evento tipado no barramento do host.
	 */
	<T> void fireEvent(T event);

	/**
	 * Registra um listener tipado para o evento informado.
	 */
	<T> void registerEvent(Class<T> eventClass, AbstractEventListener<T> eventListener);
}
