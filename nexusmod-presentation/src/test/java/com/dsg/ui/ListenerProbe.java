package com.dsg.ui;

import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Map;

/**
 * Probe de contagem de listeners usado nos testes de ciclo de vida: conta
 * assinaturas ativas no {@link HostEventBus} e listeners Swing de uma árvore
 * de componentes.
 */
final class ListenerProbe {

	private ListenerProbe() {
	}

	static int eventBusSubscriptions(HostEventBus bus) {
		try {
			Field field = HostEventBus.class.getDeclaredField("subscriptions");
			field.setAccessible(true);
			Object value = field.get(bus);
			if (!(value instanceof Map<?, ?> map)) {
				throw new IllegalStateException("Campo subscriptions inesperado");
			}
			int total = 0;
			for (Object entry : map.values()) {
				if (entry instanceof Collection<?> collection) {
					total += collection.size();
				}
			}
			return total;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Não foi possível ler assinaturas do EventBus", e);
		}
	}

	static int swingListeners(Component root) {
		if (root == null) {
			return 0;
		}
		int total = (root instanceof javax.swing.AbstractButton button ? button.getActionListeners().length : 0)
				+ root.getMouseListeners().length
				+ root.getMouseMotionListeners().length
				+ root.getKeyListeners().length
				+ root.getComponentListeners().length
				+ root.getPropertyChangeListeners().length;
		if (root instanceof Container container) {
			for (Component child : container.getComponents()) {
				total += swingListeners(child);
			}
		}
		return total;
	}
}
