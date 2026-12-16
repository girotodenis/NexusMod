package com.dsg.ui;

import java.awt.Frame;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import com.dsg.ui.settings.AppearanceSettings;

/**
 * Persiste e restaura o estado inicial da janela principal conforme as
 * preferências de aparência.
 *
 * <p>Atua como ponte entre o {@link JFrame} e
 * {@link AppearanceSettings}: aplica o modo de inicialização configurado
 * (maximizado ou normal) e registra listeners que gravam o estado sempre que
 * ele muda ou a janela é fechada recorrendo a
 * {@link AppearanceSettings#rememberWindowState(boolean)}.</p>
 *
 * <p>Todas as operações de Swing são agendadas na EDT via
 * {@link SwingUtilities#invokeLater(Runnable)}. A aplicação ocorre apenas uma
 * vez por instância ({@code initialized}), evitando listeners duplicados em
 * reaplicações de tema/configuração.</p>
 *
 * @see AppearanceSettings
 */
public class WindowStateStore {

	/** Garante que listeners e estado inicial sejam aplicados apenas uma vez. */
	private boolean initialized;

	/**
	 * Aplica o estado inicial da janela e registra os listeners de persistência.
	 *
	 * <p>Se {@code frame} ou {@code appearance} forem {@code null}, ou se
	 * {@link #apply(JFrame, AppearanceSettings)} já tiver sido chamado, o
	 * método retorna sem efeito. Caso contrário, na EDT:</p>
	 * <ul>
	 *   <li>Registra um {@link java.awt.event.WindowStateListener} que grava a
	 *       preferência quando o estado maximizado muda;</li>
	 *   <li>Registra um {@link WindowAdapter} que grava o estado no
	 *       fechamento da janela;</li>
	 *   <li>Aplica maximização ou estado normal conforme
	 *       {@link AppearanceSettings#initialWindowMaximized()} e
	 *       {@link AppearanceSettings#windowStartupMode()}.</li>
	 * </ul>
	 *
	 * @param frame janela principal a ser gerenciada
	 * @param appearance fonte e destino das preferências de janela
	 */
	public void apply(JFrame frame, AppearanceSettings appearance) {
		if (frame == null || appearance == null || initialized) {
			return;
		}
		initialized = true;
		SwingUtilities.invokeLater(() -> {
			frame.addWindowStateListener(e -> {
				boolean wasMaximized = (e.getOldState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
				boolean nowMaximized = (e.getNewState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
				if (wasMaximized != nowMaximized) {
					appearance.rememberWindowState(nowMaximized);
				}
			});
			frame.addWindowListener(new WindowAdapter() {
				/**
				 * Persiste o estado de maximização no momento em que a janela
				 * está sendo fechada.
				 *
				 * @param e evento de fechamento da janela
				 */
				@Override
				public void windowClosing(WindowEvent e) {
					boolean maximized = (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
					appearance.rememberWindowState(maximized);
				}
			});
			if (appearance.initialWindowMaximized()) {
				frame.setExtendedState(frame.getExtendedState() | Frame.MAXIMIZED_BOTH);
			} else if (appearance.windowStartupMode() == AppearanceSettings.WindowStartupMode.NORMAL) {
				frame.setExtendedState(Frame.NORMAL);
			}
		});
	}
}
