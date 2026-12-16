package com.dsg.nexusmod.controller;

import javax.swing.JFrame;
import javax.swing.LookAndFeel;

/**
 * Segregação das operações da janela principal expostas aos plugins.
 */
public interface WindowService {

	JFrame getFrame();

	void updateAll(Class<?> lookAndFeel);

	default void updateAll(LookAndFeel lookAndFeel) {
		if (lookAndFeel != null) {
			updateAll(lookAndFeel.getClass());
		}
	}
}
