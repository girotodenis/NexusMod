package com.dsg.ui;

import java.awt.Dimension;
import java.awt.Frame;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import com.dsg.ui.settings.AppearanceSettings;

/**
 * Persiste e restaura o estado inicial da janela principal conforme as
 * preferências de aparência.
 *
 * <p>Atua como ponte entre o {@link JFrame} e
 * {@link AppearanceSettings}: aplica o modo de inicialização configurado
 * (maximizado ou normal) e, no modo {@link AppearanceSettings.WindowStartupMode#REMEMBER},
 * restaura também o último tamanho normal salvo. Registra listeners que gravam
 * o estado sempre que ele muda ou a janela é fechada recorrendo a
 * {@link AppearanceSettings#rememberWindowState(boolean)} e
 * {@link AppearanceSettings#rememberWindowSize(int, int)}.</p>
 *
 * <p>Todas as operações de Swing são agendadas na EDT via
 * {@link SwingUtilities#invokeLater(Runnable)}. A aplicação ocorre apenas uma
 * vez por instância ({@code initialized}), evitando listeners duplicados em
 * reaplicações de tema/configuração.</p>
 *
 * @see AppearanceSettings
 */
public class WindowStateStore {

	/** Atraso (ms) para consolidar redimensionamentos antes de persistir o tamanho. */
	private static final int RESIZE_PERSIST_DELAY_MS = 250;

	/** Garante que listeners e estado inicial sejam aplicados apenas uma vez. */
	private boolean initialized;

	/**
	 * Aplica o estado inicial da janela e registra os listeners de persistência.
	 *
	 * <p>Se {@code frame} ou {@code appearance} forem {@code null}, ou se
	 * {@link #apply(JFrame, AppearanceSettings)} já tiver sido chamado, o
	 * método retorna sem efeito. Caso contrário, na EDT:</p>
	 * <ul>
	 *   <li>Aplica o tamanho lembrado e o estado maximizado/normal conforme as
	 *       preferências;</li>
	 *   <li>Registra um {@link java.awt.event.WindowStateListener} que grava a
	 *       preferência quando o estado maximizado muda;</li>
	 *   <li>Registra um {@link ComponentAdapter} que grava o tamanho normal
	 *       após o redimensionamento;</li>
	 *   <li>Registra um {@link WindowAdapter} que grava estado e tamanho no
	 *       fechamento da janela.</li>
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
			Dimension savedSize = appearance.initialWindowSize();
			if (savedSize != null) {
				frame.setSize(savedSize);
			}
			if (appearance.initialWindowMaximized()) {
				frame.setExtendedState(frame.getExtendedState() | Frame.MAXIMIZED_BOTH);
			} else if (appearance.windowStartupMode() == AppearanceSettings.WindowStartupMode.NORMAL) {
				frame.setExtendedState(Frame.NORMAL);
			}

			Timer resizeTimer = new Timer(RESIZE_PERSIST_DELAY_MS, e -> persistSize(frame, appearance));
			resizeTimer.setRepeats(false);

			frame.addComponentListener(new ComponentAdapter() {
				/**
				 * Agenda a persistência do tamanho após o usuário redimensionar a
				 * janela, ignorando o estado maximizado.
				 *
				 * @param e evento de redimensionamento
				 */
				@Override
				public void componentResized(ComponentEvent e) {
					if (!isMaximized(frame)) {
						resizeTimer.restart();
					}
				}
			});
			frame.addWindowStateListener(e -> {
				boolean wasMaximized = (e.getOldState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
				boolean nowMaximized = (e.getNewState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
				if (wasMaximized != nowMaximized) {
					appearance.rememberWindowState(nowMaximized);
				}
			});
			frame.addWindowListener(new WindowAdapter() {
				/**
				 * Persiste o estado de maximização e o tamanho normal no momento
				 * em que a janela está sendo fechada.
				 *
				 * @param e evento de fechamento da janela
				 */
				@Override
				public void windowClosing(WindowEvent e) {
					resizeTimer.stop();
					boolean maximized = isMaximized(frame);
					appearance.rememberWindowState(maximized);
					if (!maximized) {
						persistSize(frame, appearance);
					}
				}
			});
		});
	}

	/**
	 * Grava o tamanho atual da janela quando ela está em estado normal.
	 *
	 * @param frame janela principal
	 * @param appearance destino das preferências
	 */
	private static void persistSize(JFrame frame, AppearanceSettings appearance) {
		if (isMaximized(frame)) {
			return;
		}
		appearance.rememberWindowSize(frame.getWidth(), frame.getHeight());
	}

	/**
	 * Verifica se a janela está maximizada.
	 *
	 * @param frame janela principal
	 * @return {@code true} quando o estado inclui {@link Frame#MAXIMIZED_BOTH}
	 */
	private static boolean isMaximized(JFrame frame) {
		return (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
	}
}
