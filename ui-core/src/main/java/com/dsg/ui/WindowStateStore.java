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
 */
public class WindowStateStore {

	private boolean initialized;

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
