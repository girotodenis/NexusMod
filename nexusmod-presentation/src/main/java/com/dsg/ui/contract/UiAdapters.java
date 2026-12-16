package com.dsg.ui.contract;

import java.awt.Component;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

import com.dsg.nexusmod.controller.ControllerContent;

/**
 * Conversores entre contratos descritivos da API e componentes Swing do host.
 */
public final class UiAdapters {

	private UiAdapters() {
	}

	public static Icon icon(String description, String fallbackKey) {
		if (description != null && !description.isBlank()) {
			try {
				Icon icon = UIManager.getIcon(description);
				if (icon != null) {
					return icon;
				}
			} catch (RuntimeException ignored) {
				// descrição pode ser um nome de recurso desconhecido
			}
		}
		Icon fallback = fallbackKey == null ? null : UIManager.getIcon(fallbackKey);
		return fallback != null ? fallback : UIManager.getIcon("FileView.fileIcon");
	}

	public static JComponent view(Object target) {
		Object candidate = target;
		if (candidate instanceof ControllerContent<?> content) {
			candidate = content.getPanel();
		}
		if (candidate instanceof JComponent component) {
			return component;
		}
		if (candidate instanceof Component component) {
			JPanel wrapper = new JPanel();
			wrapper.add(component);
			return wrapper;
		}
		return new JLabel(candidate == null ? "" : String.valueOf(candidate));
	}
}
