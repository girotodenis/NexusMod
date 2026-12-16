package com.dsg.nexusmod.controller;

import javax.swing.JFrame;
import javax.swing.JPanel;

import com.dsg.nexusmod.ui.TaskNotificationType;

public interface ControllerRoot  {
	
	/**
	 * Aciona o <code>AbstractEventListener</code> relacionado ao
	 * <code>AbstractEvent</code> para que o <code>listener</code> trate o evento.
	 * 
	 * @param event referÃªncia do evento gerado
	 */
	<T> void fireEvent(T event);
	
	/**
	 * Aciona o <code>AbstractEventListener</code> relacionado ao
	 * <code>AbstractEvent</code> para que o <code>listener</code> trate o evento.
	 * 
	 * @param event referÃªncia do evento gerado
	 */
	@Deprecated
	<T> void fireEvent(String event, T date );
	
	/**
	 * Aciona o <code>AbstractEventListener</code> relacionado ao
	 * <code>AbstractEvent</code> para que o <code>listener</code> trate o evento.
	 * 
	 * @param event referÃªncia do evento gerado
	 */
	<T> void menuEvent(String menu, String event, T date );
	
	/**
	 * Registra um <code>listener</code> que deve ser acionado de acordo com o tipo
	 * do <code>evento</code>.
	 * 
	 * @param eventClass    tipo do evento
	 * @param eventListener tratador (<code>listener</code>) do evento
	 */
	<T> void registerEvent(Class<T> eventClass, AbstractEventListener<T> eventListener);
	
	/**
	 * Registra um <code>listener</code> que deve ser acionado de acordo com o tipo
	 * do <code>evento</code>.
	 * 
	 * @param eventClass    tipo do evento
	 * @param eventListener tratador (<code>listener</code>) do evento
	 */
	@Deprecated
	<T> void registerEvent(String event, AbstractEventListener<T> eventListener);
	
	
	/**
	 * @param menuItem
	 */
	void addMenuItem(MenuItem menuItem);
	
	void showContent(ControllerContent<? extends JPanel> controller);
	 
	void addNotification(String message, TaskNotificationType type);

	void removeMenu(String string);

	/**
	 * Remove todos os itens de menu e controllers registrados pelo plugin
	 * indicado. Usado quando um plugin é desativado ou removido.
	 */
	void removeMenuByPlugin(String pluginId);

	JFrame getFrame();
	
	public void updateAll(Class lookAndFeel);

	/**
	 * Atualiza a renderização das ações de rodapé contribuídas por plugins.
	 */
	default void refreshFooterActions() {
	}

	/**
	 * Abre o painel lateral identificado por {@code id}.
	 */
	default void openSidePanel(String id) {
	}

	/**
	 * Fecha o painel lateral atualmente aberto.
	 */
	default void closeSidePanel() {
	}

	/**
	 * Alterna a abertura do painel lateral identificado por {@code id}.
	 */
	default void toggleSidePanel(String id) {
	}

	/**
	 * Recolhe o painel lateral atual, se for colapsável.
	 */
	default void collapseSidePanel() {
	}

	/**
	 * Expande o painel lateral recolhido.
	 */
	default void expandSidePanel() {
	}

	/**
	 * Indica se há um painel lateral aberto.
	 */
	default boolean isSidePanelOpen() {
		return false;
	}

	/**
	 * Indica se o painel lateral está recolhido.
	 */
	default boolean isSidePanelCollapsed() {
		return false;
	}

}
