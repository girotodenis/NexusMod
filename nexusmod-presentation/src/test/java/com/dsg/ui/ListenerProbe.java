package com.dsg.ui;

import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Map;

/**
 * Sonda (probe) de contagem de listeners usada nos testes de ciclo de vida.
 * <p>
 * Conta assinaturas ativas no {@link HostEventBus} e listeners Swing em uma
 * árvore de componentes, permitindo verificar que controllers e menus não
 * deixam registros pendentes após dispose, unload ou reconstrução da interface.
 */
final class ListenerProbe {

	/**
	 * Construtor privado: a classe fornece apenas métodos utilitários estáticos.
	 */
	private ListenerProbe() {
	}

	/**
	 * Conta o total de assinaturas ativas no barramento informado.
	 * <p>
	 * Acessa por reflexão o campo interno {@code subscriptions} do
	 * {@link HostEventBus}, que mapeia classes de evento para coleções de
	 * assinaturas, e soma o tamanho de todas as coleções.
	 * @param bus barramento de eventos a inspecionar
	 * @return número total de assinaturas registradas
	 * @throws IllegalStateException se o campo interno não puder ser lido ou
	 *         tiver formato inesperado
	 */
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

	/**
	 * Conta listeners Swing registrados em uma árvore de componentes.
	 * <p>
	 * Soma listeners de ação (em botões abstratos), mouse, movimento de mouse,
	 * teclado, componente e propriedades de cada componente, percorrendo
	 * recursivamente os filhos de containers.
	 * @param root componente raiz da árvore; pode ser {@code null}
	 * @return total de listeners encontrados, ou {@code 0} se {@code root} for nulo
	 */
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
