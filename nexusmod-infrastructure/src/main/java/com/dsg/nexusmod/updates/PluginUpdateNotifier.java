package com.dsg.nexusmod.updates;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mantém o estado publicado de atualizações e notifica os listeners
 * registrados.
 *
 * <p>Funciona como um barramento estado+evento: guarda o último
 * {@link PluginUpdateStatus} por plugin em um {@link ConcurrentHashMap} e
 * propaga cada atualização para os listeners registrados em uma
 * {@link CopyOnWriteArrayList}, evitando {@link java.util.ConcurrentModificationException}
 * quando listeners se registram/removem durante a notificação. Os updates são
 * disparados em threads de background (threads virtuais do serviço); cabe aos
 * listeners da UI despachar para a EDT, por exemplo com
 * {@code SwingUtilities.invokeLater}.</p>
 *
 * <p>Exceções lançadas por um listener são capturadas e registradas em log
 * para não interromper os demais listeners nem o fluxo de atualização. O
 * acesso à mutação do mapa é serializado por {@code statusLock} para que
 * verificações de catálogo incompletas não deixem o mapa em estado parcial.</p>
 */
public class PluginUpdateNotifier {

	/** Logger para falhas de listeners. */
	private static final Logger log = LoggerFactory.getLogger(PluginUpdateNotifier.class);

	/** Último status conhecido por id de plugin. */
	private final ConcurrentHashMap<String, PluginUpdateStatus> statuses = new ConcurrentHashMap<>();
	/** Lista concorrente de observadores de mudanças de status. */
	private final CopyOnWriteArrayList<Consumer<PluginUpdateStatus>> listeners = new CopyOnWriteArrayList<>();
	/** Cadeado que serializa operações de atualização em lote no mapa. */
	private final Object statusLock = new Object();

	/**
	 * Retorna o status publicado de um plugin.
	 *
	 * @param pluginId id do plugin (pode ser {@code null})
	 * @return o status atual ou {@code null} se ausente ou se o id for nulo
	 */
	public PluginUpdateStatus statusOf(String pluginId) {
		return pluginId == null ? null : statuses.get(pluginId);
	}

	/**
	 * Retorna uma cópia imutável de todos os status publicados.
	 *
	 * @return snapshot do mapa de status por plugin
	 */
	public Map<String, PluginUpdateStatus> statuses() {
		return Map.copyOf(statuses);
	}

	/**
	 * Registra um listener que será invocado a cada novo status publicado.
	 * Valores nulos são ignorados.
	 *
	 * @param listener consumidor de status
	 */
	public void addListener(Consumer<PluginUpdateStatus> listener) {
		if (listener != null) {
			listeners.add(listener);
		}
	}

	/**
	 * Remove um listener previamente registrado. Valores nulos são ignorados.
	 *
	 * @param listener consumidor a remover
	 */
	public void removeListener(Consumer<PluginUpdateStatus> listener) {
		if (listener != null) {
			listeners.remove(listener);
		}
	}

	/**
	 * Limpa todos os status publicados, sem notificar os listeners.
	 */
	public void clear() {
		synchronized (statusLock) {
			statuses.clear();
		}
	}

	/**
	 * Publica o status de um plugin e notifica os listeners.
	 *
	 * @param status novo status do plugin
	 */
	public void publishStatus(PluginUpdateStatus status) {
		synchronized (statusLock) {
			statuses.put(status.pluginId(), status);
		}
		notifyListeners(status);
	}

	/**
	 * Substitui o conjunto de status pelos resultados de uma verificação de
	 * catálogo: remove plugins que não estão mais em {@code computed}, insere
	 * ou atualiza os demais e notifica os listeners apenas após liberar o
	 * cadeado, um status por vez.
	 *
	 * @param computed mapa de status recém-calculados por id de plugin
	 */
	public void publishCatalogStatuses(Map<String, PluginUpdateStatus> computed) {
		List<PluginUpdateStatus> changed = new ArrayList<>();
		synchronized (statusLock) {
			statuses.keySet().removeIf(pluginId -> !computed.containsKey(pluginId));
			for (Map.Entry<String, PluginUpdateStatus> entry : computed.entrySet()) {
				statuses.put(entry.getKey(), entry.getValue());
				changed.add(entry.getValue());
			}
		}
		changed.forEach(this::notifyListeners);
	}

	/**
	 * Notifica todos os listeners, isolando falhas para que um listener com
	 * defeito não impeça os demais de receberem o status.
	 *
	 * @param status status a ser entregue
	 */
	private void notifyListeners(PluginUpdateStatus status) {
		for (Consumer<PluginUpdateStatus> listener : listeners) {
			try {
				listener.accept(status);
			} catch (RuntimeException ex) {
				log.warn("Listener de atualização de plugins lançou exceção", ex);
			}
		}
	}
}
