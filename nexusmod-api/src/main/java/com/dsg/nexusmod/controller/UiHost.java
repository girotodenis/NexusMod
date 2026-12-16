package com.dsg.nexusmod.controller;

/**
 * Agregação dos serviços de UI do host (navegação, painéis laterais e
 * notificações) exposta aos plugins. Implementada pela apresentação.
 *
 * <p>Os plugins recebem uma instância via
 * {@link com.dsg.nexusmod.osgi.PluginServices} ou pelas ações de rodapé
 * ({@link com.dsg.nexusmod.ui.FooterActionDefinition.Item#action()}). A API
 * permanece livre de Swing e de {@code java.sql}: a apresentação adapta as
 * chamadas para os componentes reais.</p>
 *
 * @see MenuHost
 * @see SidePanelHost
 * @see NotificationService
 */
public interface UiHost extends MenuHost, SidePanelHost, NotificationService {
}
