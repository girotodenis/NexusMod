package com.dsg.nexusmod.osgi;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.Observer;
import com.dsg.nexusmod.events.Subscription;

/**
 * Varre instâncias de extensão em busca de métodos {@link Observer}, valida a
 * assinatura e os assina no {@link EventBus} do host com referência fraca ao
 * alvo e tag de plugin para desassinatura no stop/unload.
 * <p>
 * Responsabilidades principais:
 * <ul>
 * <li>descobrir métodos anotados com {@link Observer} na hierarquia da classe
 * da extensão, ignorando métodos sintéticos e de bridge;</li>
 * <li>validar a assinatura (método não estático e com exatamente um
 * parâmetro);</li>
 * <li>assinar o listener no {@link EventBus} usando uma
 * {@link WeakReference} para o alvo, de modo que a extensão possa ser
 * coletada sem manter o plugin vivo;</li>
 * <li>entregar eventos de forma síncrona (padrão) ou em thread virtual quando
 * {@link Observer#async()} é {@code true};</li>
 * <li>agrupar as assinaturas por {@code pluginId} para permitir
 * desassinatura em lote;</li>
 * <li>isolar falhas de observer, registrando-as em log sem propagar ao
 * publicador do evento.</li>
 * </ul>
 * <p>
 * Concorrência: o mapa de assinaturas é um
 * {@link ConcurrentHashMap} de listas {@link CopyOnWriteArrayList}, portanto o
 * registro e a desassinatura podem ocorrer concorrentemente com o despacho de
 * eventos. Se o alvo da referência fraca já tiver sido coletado, o listener se
 * auto-cancela na próxima entrega.
 *
 * @see Observer
 * @see EventBus
 * @see Subscription
 */
public class ObserverRegistrar {

	private static final Logger log = LoggerFactory.getLogger(ObserverRegistrar.class);

	/** Barramento onde os listeners são assinados. */
	private final EventBus eventBus;
	/** Assinaturas ativas agrupadas por identificador de plugin. */
	private final Map<String, List<Subscription>> subscriptionsByPlugin = new ConcurrentHashMap<>();

	/**
	 * Cria o registrador sobre o barramento de eventos informado.
	 *
	 * @param eventBus barramento de eventos do host; não pode ser {@code null}
	 * @throws NullPointerException se {@code eventBus} for {@code null}
	 */
	public ObserverRegistrar(EventBus eventBus) {
		this.eventBus = Objects.requireNonNull(eventBus, "eventBus");
	}

	/**
	 * Escaneia a classe da extensão em busca de métodos {@link Observer}, valida
	 * cada assinatura e assina os métodos aceitos no barramento de eventos.
	 * <p>
	 * Entradas nulas ou com {@code pluginId} em branco são ignoradas
	 * silenciosamente. Métodos com assinatura inválida ou inacessíveis são
	 * registrados em log em nível {@code WARN} e ignorados, sem interromper o
	 * registro dos demais.
	 *
	 * @param pluginId  identificador do plugin dono da extensão, usado para
	 *                  agrupar as assinaturas
	 * @param extension instância de extensão cujos métodos serão assinados
	 */
	public void register(String pluginId, Object extension) {
		if (pluginId == null || pluginId.isBlank() || extension == null) {
			return;
		}
		for (Method method : findObserverMethods(extension.getClass())) {
			Observer annotation = method.getAnnotation(Observer.class);
			if (!isValid(method, annotation)) {
				continue;
			}
			try {
				method.setAccessible(true);
			} catch (RuntimeException e) {
				log.warn("Não foi possível acessar observer {}.{} do plugin {}",
						extension.getClass().getName(), method.getName(), pluginId, e);
				continue;
			}
			subscribe(pluginId, extension, method, annotation.async());
		}
	}

	/**
	 * Assina um único método observer no {@link EventBus}, usando referência
	 * fraca ao alvo e agrupando a assinatura sob o {@code pluginId}.
	 *
	 * @param pluginId  identificador do plugin dono da extensão
	 * @param extension instância que possui o método observer
	 * @param method    método observer validado, com exatamente um parâmetro
	 * @param async     se {@code true}, a invocação ocorre em thread virtual;
	 *                  caso contrário, na thread que publicou o evento
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	private void subscribe(String pluginId, Object extension, Method method, boolean async) {
		Class<?> eventType = method.getParameterTypes()[0];
		WeakReference<Object> targetRef = new WeakReference<>(extension);
		AtomicReference<Subscription> subscriptionRef = new AtomicReference<>();
		String label = extension.getClass().getName() + "#" + method.getName();
		Consumer<Object> listener = event -> {
			Object target = targetRef.get();
			if (target == null) {
				Subscription current = subscriptionRef.get();
				if (current != null) {
					current.unsubscribe();
				}
				return;
			}
			Runnable delivery = () -> invoke(pluginId, label, target, method, event);
			if (async) {
				Thread.ofVirtual().name("observer-" + pluginId + "-" + method.getName()).start(delivery);
			} else {
				delivery.run();
			}
		};
		Subscription subscription = eventBus.subscribe((Class) eventType, (Consumer) listener);
		subscriptionRef.set(subscription);
		subscriptionsByPlugin.computeIfAbsent(pluginId, key -> new CopyOnWriteArrayList<>()).add(subscription);
		log.debug("Observer registrado: plugin={} método={} evento={} async={}",
				pluginId, label, eventType.getName(), async);
	}

	/**
	 * Valida a assinatura de um método candidato a observer.
	 *
	 * @param method     método anotado encontrado na hierarquia da extensão
	 * @param annotation anotação {@link Observer} presente no método
	 * @return {@code true} se o método for de instância e tiver exatamente um
	 *         parâmetro; {@code false} caso contrário
	 */
	private boolean isValid(Method method, Observer annotation) {
		if (annotation == null) {
			return false;
		}
		if (Modifier.isStatic(method.getModifiers())) {
			log.warn("Observer ignorado: método estático não é suportado ({}.{})",
					method.getDeclaringClass().getName(), method.getName());
			return false;
		}
		if (method.getParameterCount() != 1) {
			log.warn("Observer ignorado: método deve ter exatamente 1 parâmetro ({}.{} possui {})",
					method.getDeclaringClass().getName(), method.getName(), method.getParameterCount());
			return false;
		}
		return true;
	}

	/**
	 * Coleta os métodos anotados com {@link Observer} ao longo da hierarquia de
	 * superclasses do tipo informado, ignorando métodos sintéticos, de bridge e
	 * duplicados por assinatura (sobrescritas).
	 *
	 * @param type classe da extensão a inspecionar
	 * @return lista de métodos observer válidos como candidatos
	 */
	private List<Method> findObserverMethods(Class<?> type) {
		List<Method> result = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
			for (Method method : current.getDeclaredMethods()) {
				if (method.isSynthetic() || method.isBridge() || !method.isAnnotationPresent(Observer.class)) {
					continue;
				}
				String signature = method.getName() + Arrays.toString(method.getParameterTypes());
				if (seen.add(signature)) {
					result.add(method);
				}
			}
		}
		return result;
	}

	/**
	 * Invoca o método observer sobre o alvo, isolando qualquer falha.
	 *
	 * @param pluginId identificador do plugin, usado apenas em log
	 * @param label    rótulo {@code Classe#metodo} do observer, usado em log
	 * @param target   instância de extensão alvo da invocação
	 * @param method   método observer a invocar
	 * @param event    objeto de evento a entregar
	 */
	private void invoke(String pluginId, String label, Object target, Method method, Object event) {
		try {
			method.invoke(target, event);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause() != null ? e.getCause() : e;
			log.error("Erro no observer {} do plugin {}", label, pluginId, cause);
		} catch (Throwable t) {
			log.error("Erro ao executar observer {} do plugin {}", label, pluginId, t);
		}
	}

	/**
	 * Remove e cancela todas as assinaturas registradas para o plugin
	 * informado. Falhas de cancelamento são registradas em log e não
	 * interrompem o cancelamento das demais assinaturas.
	 *
	 * @param pluginId identificador do plugin; se {@code null}, nada é feito
	 */
	public void unregister(String pluginId) {
		if (pluginId == null) {
			return;
		}
		List<Subscription> subscriptions = subscriptionsByPlugin.remove(pluginId);
		if (subscriptions == null) {
			return;
		}
		for (Subscription subscription : subscriptions) {
			try {
				subscription.unsubscribe();
			} catch (RuntimeException e) {
				log.warn("Erro ao desassinar observer do plugin {}", pluginId, e);
			}
		}
		log.debug("Observers desregistrados do plugin {}: {}", pluginId, subscriptions.size());
	}

	/**
	 * Remove e cancela as assinaturas de todos os plugins conhecidos.
	 */
	public void unregisterAll() {
		for (String pluginId : new ArrayList<>(subscriptionsByPlugin.keySet())) {
			unregister(pluginId);
		}
	}

	/**
	 * Consulta quantas assinaturas ativas existem para o plugin informado.
	 *
	 * @param pluginId identificador do plugin
	 * @return número de assinaturas registradas; {@code 0} se o plugin não tiver
	 *         assinaturas ou for desconhecido
	 */
	public int subscriptionCount(String pluginId) {
		List<Subscription> subscriptions = subscriptionsByPlugin.get(pluginId);
		return subscriptions == null ? 0 : subscriptions.size();
	}
}
