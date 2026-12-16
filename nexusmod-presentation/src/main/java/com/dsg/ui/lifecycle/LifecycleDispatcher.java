package com.dsg.ui.lifecycle;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Despacha os hooks de ciclo de vida anotados com
 * {@code com.dsg.nexusmod.ui.lifecycle.*}. Sem estado estático: cada host
 * instancia seu próprio dispatcher. Os hooks {@code hide} e {@code dispose} são
 * idempotentes.
 *
 * <p>Os hooks suportados são {@code @OnInit}, {@code @OnChange},
 * {@code @OnHide} e {@code @OnDispose}, descobertos por reflexão na classe
 * concreta e nas superclasses. O método anotado pode receber zero parâmetros
 * ou um único parâmetro compatível com o {@code root} informado (por exemplo,
 * o {@code UiHost}), facilitando injeção de dependências sem acoplamento.</p>
 *
 * <p>O ciclo típico de uma tela/painel é: {@link #init(Object, Object)} na
 * primeira exibição, {@link #change(Object, Object)} a cada nova exibição,
 * {@link #hide(Object, Object)} ao sair e {@link #dispose(Object, Object)} ao
 * descartar. O estado por alvo é mantido em um {@link WeakHashMap}, evitando
 * vazamento de memória para controllers já coletados; a flag {@code hidden}
 * impede chamadas duplicadas de {@code OnHide} e a flag {@code disposed}
 * impede chamadas duplicadas de {@code OnDispose}, mas {@code init} e
 * {@code change} redefinem {@code hidden} para {@code false}.</p>
 *
 * <p>Os hooks são invocados na thread chamadora (normalmente a EDT, conforme o
 * {@code AppController}); exceções de hooks são propagadas, preservando o
 * {@link RuntimeException} original quando aplicável.</p>
 *
 * @see com.dsg.nexusmod.ui.lifecycle.OnInit
 * @see com.dsg.nexusmod.ui.lifecycle.OnChange
 * @see com.dsg.nexusmod.ui.lifecycle.OnHide
 * @see com.dsg.nexusmod.ui.lifecycle.OnDispose
 */
public final class LifecycleDispatcher {

	private static final Logger log = LoggerFactory.getLogger(LifecycleDispatcher.class);

	/**
	 * Estado de ciclo de vida associado a um alvo. Mantido apenas enquanto o
	 * alvo estiver fortemente referenciado em virtude do {@link WeakHashMap}.
	 */
	private static final class State {
		/** Indica se o hook {@code OnHide} já foi disparado. */
		boolean hidden;
		/** Indica se o hook {@code OnDispose} já foi disparado. */
		boolean disposed;
	}

	/** Estados por alvo; chaves fracas evitam retenção de controllers descartados. */
	private final Map<Object, State> states = Collections.synchronizedMap(new WeakHashMap<>());

	/**
	 * Executa o hook {@code @OnInit} do alvo e reinicializa seu estado de
	 * ciclo de vida ({@code hidden} e {@code disposed} como {@code false}).
	 *
	 * @param target objeto cujos métodos anotados serão invocados; {@code null}
	 *               é ignorado
	 * @param root objeto opcional injetado em hooks que recebem um parâmetro
	 *             compatível
	 */
	public void init(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (states) {
			state.hidden = false;
			state.disposed = false;
		}
		invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnInit.class, root);
	}

	/**
	 * Executa o hook {@code @OnChange} do alvo e marca o alvo como visível
	 * ({@code hidden = false}).
	 *
	 * @param target objeto cujos métodos anotados serão invocados; {@code null}
	 *               é ignorado
	 * @param root objeto opcional injetado no hook
	 */
	public void change(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (states) {
			state.hidden = false;
		}
		invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnChange.class, root);
	}

	/**
	 * Executa o hook {@code @OnHide} do alvo de forma idempotente: chamadas
	 * repetidas sem um {@link #init(Object, Object)} ou
	 * {@link #change(Object, Object)} intermediários não disparam novamente o
	 * hook.
	 *
	 * @param target objeto cujos métodos anotados serão invocados; {@code null}
	 *               é ignorado
	 * @param root objeto opcional injetado no hook
	 */
	public void hide(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (states) {
			if (state.hidden) {
				return;
			}
			state.hidden = true;
		}
		invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnHide.class, root);
	}

	/**
	 * Executa o hook {@code @OnDispose} do alvo de forma idempotente: apenas a
	 * primeira chamada dispara o hook.
	 *
	 * @param target objeto cujos métodos anotados serão invocados; {@code null}
	 *               é ignorado
	 * @param root objeto opcional injetado no hook
	 */
	public void dispose(Object target, Object root) {
		if (target == null) {
			return;
		}
		State state = state(target);
		synchronized (states) {
			if (state.disposed) {
				return;
			}
			state.disposed = true;
		}
		invokeAnnotated(target, com.dsg.nexusmod.ui.lifecycle.OnDispose.class, root);
	}

	/**
	 * Obtém (criando se necessário) o estado de ciclo de vida do alvo, de
	 * forma sincronizada sobre o mapa.
	 *
	 * @param target alvo do ciclo de vida
	 * @return estado associado ao alvo
	 */
	private State state(Object target) {
		synchronized (states) {
			return states.computeIfAbsent(target, key -> new State());
		}
	}

	/**
	 * Localiza e invoca todos os métodos do alvo anotados com a anotação
	 * indicada.
	 *
	 * @param target instância alvo
	 * @param annotation anotação de ciclo de vida procurada
	 * @param root objeto injetado nos hooks de um parâmetro
	 */
	private void invokeAnnotated(Object target, Class<? extends Annotation> annotation, Object root) {
		for (Method method : findAnnotatedMethods(target.getClass(), annotation)) {
			invoke(target, method, root);
		}
	}

	/**
	 * Coleta os métodos anotados na hierarquia da classe, da mais derivada
	 * para a superclasse, ignorando métodos sintéticos/bridge e eliminando
	 * duplicatas por assinatura (nome + parâmetros).
	 *
	 * @param type classe do alvo
	 * @param annotation anotação procurada
	 * @return lista de métodos anotados encontrados
	 */
	private List<Method> findAnnotatedMethods(Class<?> type, Class<? extends Annotation> annotation) {
		List<Method> result = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
			for (Method method : current.getDeclaredMethods()) {
				if (method.isSynthetic() || method.isBridge() || !method.isAnnotationPresent(annotation)) {
					continue;
				}
				String signature = method.getName() + java.util.Arrays.toString(method.getParameterTypes());
				if (seen.add(signature)) {
					result.add(method);
				}
			}
		}
		return result;
	}

	/**
	 * Invoca um método de hook por reflexão, respeitando a assinatura:
	 * zero parâmetros ou um parâmetro compatível com {@code root}.
	 *
	 * <p>Assinaturas incompatíveis são apenas registradas em log com aviso.
	 * Exceções do hook são desembrulhadas de
	 * {@link InvocationTargetException}: {@link RuntimeException} é relançada
	 * diretamente; demais causas são embrulhadas em {@link RuntimeException}.
	 * Falhas de acesso/reflexão também resultam em {@link RuntimeException}.</p>
	 *
	 * @param target instância onde o método será invocado
	 * @param method método anotado a executar
	 * @param root objeto passado ao método quando ele aceita um parâmetro
	 * @throws RuntimeException se o hook falhar ou não puder ser invocado
	 */
	private void invoke(Object target, Method method, Object root) {
		Class<?>[] parameterTypes = method.getParameterTypes();
		try {
			method.setAccessible(true);
			if (parameterTypes.length == 0) {
				method.invoke(target);
			} else if (parameterTypes.length == 1 && (root == null || parameterTypes[0].isInstance(root))) {
				method.invoke(target, root);
			} else {
				log.warn("Hook de ciclo de vida ignorado por assinatura incompatível: {}.{}",
						target.getClass().getName(), method.getName());
			}
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();
			if (cause instanceof RuntimeException runtimeException) {
				throw runtimeException;
			}
			throw new RuntimeException("Erro ao executar hook de ciclo de vida " + method.getName(), cause);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException("Não foi possível executar hook de ciclo de vida " + method.getName(), e);
		}
	}
}
