package com.dsg.nexusmod.controller;

/**
 * Agregação dos serviços de UI do host (navegação, painéis laterais e
 * notificações) exposta aos plugins. Implementada pela apresentação.
 */
public interface UiHost extends MenuHost, SidePanelHost, NotificationService {
}
