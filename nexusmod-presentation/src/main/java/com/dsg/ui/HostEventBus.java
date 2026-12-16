package com.dsg.ui;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.Subscription;

/**
 * Implementação padrão do {@link EventBus} do host. Mantém listeners ativos
 * por assinatura e isola exceções por listener.
 *
 * <p>O barramento é tipado pela classe do evento: as assinaturas são
 * armazenadas em um {@link Map} cuja chave é o nome totalmente qualificado do
 * tipo do evento ({@code eventType.getName()}). Cada chave aponta para uma
 * {@link CopyOnWriteArrayList}, o que permite adicionar/remover listeners
 * durante uma entrega sem {@link java.util.ConcurrentModificationException}.</p>
 *
 * <p>A entrega ({@link #publish(Object)}) é <strong>síncrona</strong>: os
 * listeners são invocados na thread do publicador. Exceções lançadas por um
 * listener são capturadas e registradas em log, não interrompendo os demais
 * listeners. Listeners que se inscrevem em um tipo recebem apenas eventos
 * compatíveis (verificação por {@link Class#isInstance(Object)}).</p>
 *
 * <p>Uso típico pela UI ({@link AppController}, menu lateral, rodapé): assinar
 * eventos da API e guardar o {@link Subscription} para cancelar em
 * {@code @OnHide}/{@code @OnDispose}. Eventos publicados por plugins devem
 * ocorrer preferencialmente fora da EDT quando o processamento for custoso;
 * listeners que tocam componentes Swing devem usar
 * {@link javax.swing.SwingUtilities#invokeLater(Runnable)}.</p>
 *
 * <p>Thread-safe para inscrição, cancelamento e publicação concorrentes.</p>
 *
 * @see EventBus
 * @see Subscription
 */
public class HostEventBus implements EventBus {

	private static final Logger log = LoggerFactory.getLogger(HostEventBus.class);

	/** Mapa do nome do tipo de evento para a lista concorrente de assinaturas. */
	private final Map<String, CopyOnWriteArrayList<SubscriptionImpl>> subscriptions = new ConcurrentHashMap<>();

	/**
	 * Assina um tipo de evento e retorna o cancelamento correspondente.
	 *
	 * <p>O consumidor recebe apenas instâncias de {@code eventType}; eventos de
	 * outro tipo são ignorados com aviso em log. O retorno possibilita
	 * cancelar a assinatura de forma explícita via
	 * {@link Subscription#unsubscribe()}, liberando a referência ao listener.</p>
	 *
	 * @param <T> tipo concreto do evento
	 * @param eventType classe do evento assinado; não pode ser {@code null}
	 * @param listener consumidor invocado a cada publicação compatível
	 * @return assinatura cancelável correspondente
	 * @throws IllegalArgumentException se {@code eventType} ou {@code listener}
	 *                                  forem {@code null}
	 */
	@Override
	public <T> Subscription subscribe(Class<T> eventType, Consumer<T> listener) {
		if (eventType == null) {
			throw new IllegalArgumentException("eventType não pode ser nulo");
		}
		if (listener == null) {
			throw new IllegalArgumentException("listener não pode ser nulo");
		}
		Consumer<Object> consumer = event -> {
			if (!eventType.isInstance(event)) {
				log.warn("Evento {} ignorado pelo listener de {}", event == null ? "null" : event.getClass().getName(),
						eventType.getName());
				return;
			}
			listener.accept(eventType.cast(event));
		};
		return subscribeKey(eventType.getName(), consumer);
	}

	/**
	 * Publica um evento de forma síncrona para todos os listeners inscritos na
	 * classe concreta do objeto.
	 *
	 * <p>Eventos {@code null} são ignorados silenciosamente. A chave de
	 * despacho é {@code event.getClass().getName()}, portanto subclasses não
	 * herdam assinaturas da superclasse. A iteração percorre a cópia snapshot
	 * da lista e isola falhas individuais de cada listener.</p>
	 *
	 * @param <T> tipo do evento
	 * @param event instância do evento a ser entregue; pode ser {@code null}
	 */
	@Override
	public <T> void publish(T event) {
		if (event == null) {
			return;
		}
		publishKey(event.getClass().getName(), event);
	}

	/**
	 * Auxiliar interno que cria e registra a assinatura sob a chave informada.
	 *
	 * @param key nome do tipo de evento usado como chave no mapa
	 * @param consumer consumidor bruto responsável por filtrar/converter o
	 *                 evento
	 * @return assinatura criada
	 */
	private Subscription subscribeKey(String key, Consumer<Object> consumer) {
		SubscriptionImpl subscription = new SubscriptionImpl(key, consumer);
		subscriptions.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(subscription);
		return subscription;
	}

	/**
	 * Auxiliar interno que entrega o dado a todas as assinaturas ativas de uma
	 * chave, ignorando assinaturas já canceladas e capturando qualquer
	 * {@link Throwable} lançado por um listener.
	 *
	 * @param key nome do tipo de evento
	 * @param data objeto do evento
	 */
	private void publishKey(String key, Object data) {
		if (key == null) {
			return;
		}
		CopyOnWriteArrayList<SubscriptionImpl> list = subscriptions.get(key);
		if (list == null || list.isEmpty()) {
			return;
		}
		for (SubscriptionImpl subscription : list) {
			if (subscription.isClosed()) {
				continue;
			}
			try {
				subscription.consumer.accept(data);
			} catch (Throwable t) {
				log.error("Erro ao entregar evento '{}' para listener {}", key,
						subscription.consumer.getClass().getName(), t);
			}
		}
	}

	/**
	 * Assinatura concreta gerenciada por {@link HostEventBus}. Guarda a chave
	 * do evento, o consumidor e um indicador atômico de cancelamento para
	 * tornar {@link #unsubscribe()} idempotente.
	 */
	private final class SubscriptionImpl implements Subscription {

		/** Chave do evento no mapa do barramento. */
		private final String key;
		/** Consumidor bruto que entrega o evento ao listener tipado. */
		private final Consumer<Object> consumer;
		/** Flag atômico que evita cancelamentos duplicados. */
		private final AtomicBoolean closed = new AtomicBoolean();

		/**
		 * Cria uma assinatura interna.
		 *
		 * @param key chave do evento no mapa
		 * @param consumer consumidor bruto do evento
		 */
		private SubscriptionImpl(String key, Consumer<Object> consumer) {
			this.key = key;
			this.consumer = consumer;
		}

		/**
		 * Cancela a assinatura removendo-a do barramento.
		 *
		 * <p>É idempotente: chamadas subsequentes não têm efeito. Quando a
		 * lista de uma chave fica vazia, a entrada é removida do mapa para
		 * evitar acúmulo de listas vazias.</p>
		 */
		@Override
		public void unsubscribe() {
			if (!closed.compareAndSet(false, true)) {
				return;
			}
			CopyOnWriteArrayList<SubscriptionImpl> list = subscriptions.get(key);
			if (list != null) {
				list.remove(this);
				if (list.isEmpty()) {
					subscriptions.remove(key, list);
				}
			}
		}

		/**
		 * Indica se a assinatura já foi cancelada.
		 *
		 * @return {@code true} se cancelada; {@code false} caso contrário
		 */
		private boolean isClosed() {
			return closed.get();
		}
	}
}
