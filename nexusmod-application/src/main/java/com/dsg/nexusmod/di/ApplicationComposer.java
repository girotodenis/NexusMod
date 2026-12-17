package com.dsg.nexusmod.di;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import com.dsg.nexusmod.osgi.PluginServices;

/**
 * Container de injeção de dependências leve (sem framework externo) montado
 * pelo bootstrap da aplicação.
 *
 * <p>Oferece um conjunto mínimo de recursos de DI baseado em anotações:
 * {@link Service} marca classes que podem ser instanciadas sob demanda,
 * {@link Inject} indica o construtor/campos a serem preenchidos e
 * {@link Provides} declara métodos fábrica. Além disso, suporta a injeção de
 * {@link PluginServices} nas extensões de plugin, tornando os serviços do
 * plugin disponíveis para resolução de campos e parâmetros de lifecycle
 * ({@code @OnInit}/{@code @OnDispose}).</p>
 *
 * <p><strong>Resolução:</strong> {@link #get(Class)} procura primeiro uma
 * instância já registrada (por tipo exato ou atribuível); se não encontrar,
 * procura uma classe registrada via {@link #registerService(Class)} compatível
 * e a instancia via construtor (preferindo o anotado com {@link Inject}, depois
 * o único construtor ou o construtor padrão), resolvendo recursivamente seus
 * parâmetros, ligando interfaces e injetando campos.</p>
 *
 * <p><strong>Threads e concorrência:</strong> as instâncias registradas ficam
 * em um {@link ConcurrentHashMap}; a lista de tipos de serviço é protegida por
 * sincronização no próprio objeto; o estado das extensões fica em um
 * {@link WeakHashMap} sincronizado (referências fracas permitem que extensões
 * descartadas sejam coletadas). O {@link PluginServices} ativo durante a
 * configuração/descarte de uma extensão é mantido em um
 * {@link ThreadLocal}, de modo que chamadas concorrentes em threads distintas
 * não compartilham serviços de plugin.</p>
 *
 * <p><strong>Efeitos colaterais e erros:</strong> registro/bind alteram o mapa
 * interno; {@link #registerProviders(Object)} executa métodos reflexivamente;
 * {@link #configureExtension(Object, PluginServices)} e
 * {@link #disposeExtension(Object)} chamam hooks do usuário. Falhas de
 * reflexão e ausência de binding são traduzidas para
 * {@link IllegalStateException}; {@link #registerService(Class)} rejeita
 * classes sem {@link Service} com {@link IllegalArgumentException}.</p>
 */
public final class ApplicationComposer {

	private final Map<Class<?>, Object> instances = new ConcurrentHashMap<>();
	private final List<Class<?>> serviceTypes = new ArrayList<>();
	private final Map<Object, ExtensionState> extensionStates = Collections
			.synchronizedMap(new WeakHashMap<>());
	private final ThreadLocal<PluginServices> activeServices = new ThreadLocal<>();

	/**
	 * Estado mantido para cada extensão configurada: os serviços do plugin
	 * associados e a marca de descarte idempotente.
	 */
	private static final class ExtensionState {
		PluginServices services;
		boolean disposed;
	}

	/**
	 * Registra uma instância já construída, vinculando-a ao seu tipo concreto e
	 * a todas as interfaces implementadas (incluindo superclasses e
	 * hierarquias de interfaces).
	 *
	 * @param instance instância a registrar; não pode ser {@code null}.
	 * @return este próprio composer, permitindo encadeamento de chamadas.
	 * @throws NullPointerException se {@code instance} for {@code null}.
	 */
	public ApplicationComposer register(Object instance) {
		Objects.requireNonNull(instance, "instance");
		instances.put(instance.getClass(), instance);
		bindInterfaces(instance.getClass(), instance);
		return this;
	}

	/**
	 * Vincula recursivamente todas as interfaces implementadas por um tipo (e
	 * por suas superclasses) à instância fornecida, sem sobrescrever bindings
	 * já existentes.
	 *
	 * @param type     tipo cujas interfaces serão vinculadas.
	 * @param instance instância usada como valor dos bindings.
	 */
	private void bindInterfaces(Class<?> type, Object instance) {
		for (Class<?> current = type; current != null; current = current.getSuperclass()) {
			for (Class<?> iface : current.getInterfaces()) {
				instances.putIfAbsent(iface, instance);
				bindInterfaces(iface, instance);
			}
		}
	}

	/**
	 * Associa explicitamente um tipo (em geral uma interface ou chave de
	 * contrato) a uma instância específica.
	 *
	 * @param type     chave de binding; não pode ser {@code null}.
	 * @param instance instância correspondente; não pode ser {@code null}.
	 * @param <T>      tipo do binding.
	 * @return este próprio composer, permitindo encadeamento de chamadas.
	 * @throws NullPointerException se {@code type} ou {@code instance} forem
	 *                              {@code null}.
	 */
	public <T> ApplicationComposer bind(Class<T> type, T instance) {
		instances.put(Objects.requireNonNull(type, "type"), Objects.requireNonNull(instance, "instance"));
		return this;
	}

	/**
	 * Registra os métodos {@link Provides} declarados em {@code providerSource}
	 * e associa os valores produzidos aos respectivos tipos de retorno.
	 *
	 * <p>Primeiro registra e injeta campos do próprio provedor, depois varre
	 * os métodos declarados da classe (não os herdados) em busca de
	 * {@link Provides}, resolve seus parâmetros pelo container, invoca o
	 * método e, se o resultado não for {@code null}, o vincula ao tipo de
	 * retorno.</p>
	 *
	 * @param providerSource objeto que declara métodos {@link Provides}; não
	 *                       pode ser {@code null}.
	 * @return este próprio composer, permitindo encadeamento de chamadas.
	 * @throws NullPointerException se {@code providerSource} for {@code null}.
	 * @throws IllegalStateException se a criação de dependências ou a invocação
	 *                               de algum método {@link Provides} falhar.
	 */
	public ApplicationComposer registerProviders(Object providerSource) {
		Objects.requireNonNull(providerSource, "providerSource");
		register(providerSource);
		injectFields(providerSource);
		for (Method method : providerSource.getClass().getDeclaredMethods()) {
			if (!method.isAnnotationPresent(Provides.class)) {
				continue;
			}
			try {
				method.setAccessible(true);
				Object[] args = resolveArguments(method.getParameterTypes());
				Object value = method.invoke(providerSource, args);
				if (value != null) {
					bind((Class<Object>) method.getReturnType(), value);
				}
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Falha ao executar @Provides " + method, e);
			}
		}
		return this;
	}

	/**
	 * Registra uma classe anotada com {@link Service} para criação sob demanda
	 * pelo container.
	 *
	 * <p>A classe é apenas adicionada à lista de candidatos; a instância é
	 * criada na primeira vez que {@link #get(Class)} ou a injeção de campo
	 * precisar dela. Registros duplicados são ignorados.</p>
	 *
	 * @param type classe de serviço a registrar.
	 * @param <T>  tipo da classe de serviço.
	 * @return este próprio composer, permitindo encadeamento de chamadas.
	 * @throws IllegalArgumentException se a classe não estiver anotada com
	 *                                  {@link Service}.
	 */
	public <T> ApplicationComposer registerService(Class<T> type) {
		if (!type.isAnnotationPresent(Service.class)) {
			throw new IllegalArgumentException("Classe sem @Service: " + type.getName());
		}
		synchronized (serviceTypes) {
			if (!serviceTypes.contains(type)) {
				serviceTypes.add(type);
			}
		}
		return this;
	}

	/**
	 * Obtém uma instância do tipo solicitado, criando-a se necessário.
	 *
	 * <p>A resolução segue esta ordem: (1) instância explicitamente registrada
	 * para o tipo exato; (2) instância registrada que seja atribuível ao tipo;
	 * (3) classe candidata registrada via {@link #registerService(Class)} que
	 * seja atribuível, instanciada por {@link #create(Class)}. Quando o tipo
	 * pedido é interface ou abstrato, a instância criada também é associada a
	 * essa chave para reutilização.</p>
	 *
	 * @param type tipo desejado; não pode ser {@code null}.
	 * @param <T>  tipo desejado.
	 * @return instância registrada ou recém-criada do tipo solicitado.
	 * @throws NullPointerException se {@code type} for {@code null}.
	 * @throws IllegalStateException se nenhum binding compatível existir ou se
	 *                               a instanciação falhar.
	 */
	@SuppressWarnings("unchecked")
	public <T> T get(Class<T> type) {
		Objects.requireNonNull(type, "type");
		Object direct = instances.get(type);
		if (direct != null) {
			return (T) direct;
		}
		for (Object instance : instances.values()) {
			if (type.isInstance(instance)) {
				return (T) instance;
			}
		}
		List<Class<?>> candidates;
		synchronized (serviceTypes) {
			candidates = new ArrayList<>(serviceTypes);
		}
		for (Class<?> candidate : candidates) {
			if (type.isAssignableFrom(candidate)) {
				Object created = create((Class<Object>) candidate);
				if (type.isInterface() || Modifier.isAbstract(type.getModifiers())) {
					instances.put(type, created);
				}
				return (T) created;
			}
		}
		throw new IllegalStateException("Nenhum binding encontrado para " + type.getName());
	}

	/**
	 * Instancia uma classe via reflexão, resolvendo seus argumentos de
	 * construtor pelo container, registrando a instância e injetando campos
	 * anotados com {@link Inject}.
	 *
	 * @param type classe a instanciar.
	 * @param <T>  tipo da classe.
	 * @return nova instância criada.
	 * @throws IllegalStateException se o construtor não puder ser escolhido,
	 *                               os argumentos não puderem ser resolvidos ou
	 *                               a instanciação/injeção falhar.
	 */
	@SuppressWarnings("unchecked")
	private <T> T create(Class<T> type) {
		try {
			Constructor<?> constructor = chooseConstructor(type);
			constructor.setAccessible(true);
			Object[] args = resolveArguments(constructor.getParameterTypes());
			T instance = (T) constructor.newInstance(args);
			instances.putIfAbsent(type, instance);
			bindInterfaces(type, instance);
			injectFields(instance);
			return instance;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Falha ao instanciar " + type.getName(), e);
		}
	}

	/**
	 * Escolhe o construtor a usar para instanciar uma classe.
	 *
	 * <p>Prioriza o primeiro construtor declarado anotado com {@link Inject};
	 * se não houver, usa o único construtor existente; se houver vários sem
	 * anotação, exige o construtor sem argumentos.</p>
	 *
	 * @param type classe cujo construtor será escolhido.
	 * @return construtor selecionado.
	 * @throws NoSuchMethodException se houver múltiplos construtores sem
	 *                               {@link Inject} e não existir um construtor
	 *                               padrão sem argumentos.
	 */
	private Constructor<?> chooseConstructor(Class<?> type) throws NoSuchMethodException {
		for (Constructor<?> constructor : type.getDeclaredConstructors()) {
			if (constructor.isAnnotationPresent(Inject.class)) {
				return constructor;
			}
		}
		Constructor<?>[] constructors = type.getDeclaredConstructors();
		if (constructors.length == 1) {
			return constructors[0];
		}
		return type.getDeclaredConstructor();
	}

	/**
	 * Resolve uma instância para cada tipo de parâmetro, na ordem, usando
	 * {@link #get(Class)}.
	 *
	 * @param parameterTypes tipos dos parâmetros a resolver.
	 * @return array de argumentos prontos para invocação reflexiva.
	 * @throws IllegalStateException se algum tipo não tiver binding.
	 */
	private Object[] resolveArguments(Class<?>[] parameterTypes) {
		Object[] args = new Object[parameterTypes.length];
		for (int i = 0; i < parameterTypes.length; i++) {
			args[i] = get(parameterTypes[i]);
		}
		return args;
	}

	/**
	 * Injeta em {@code target} todos os campos anotados com {@link Inject},
	 * percorrendo também as superclasses até {@link Object}.
	 *
	 * <p>A resolução de cada campo considera primeiro os
	 * {@link PluginServices} ativos na thread atual (quando a injeção ocorre
	 * durante a configuração/descarte de uma extensão) e, em seguida, o
	 * container global. Campos de tipos diferentes de {@code PluginServices}
	 * voltam ao container normal.</p>
	 *
	 * @param target objeto alvo; se {@code null}, nada é feito.
	 * @throws IllegalStateException se a reflexão falhar ao atribuir um campo
	 *                               ou se o tipo do campo não tiver binding.
	 */
	public void injectFields(Object target) {
		if (target == null) {
			return;
		}
		for (Class<?> current = target.getClass(); current != null && current != Object.class; current = current
				.getSuperclass()) {
			for (Field field : current.getDeclaredFields()) {
				if (!field.isAnnotationPresent(Inject.class)) {
					continue;
				}
				try {
					field.setAccessible(true);
					field.set(target, resolveForField(field.getType()));
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException("Falha ao injetar campo " + field, e);
				}
			}
		}
	}

	/**
	 * Resolve o valor de um campo {@link Inject} considerando o contexto de
	 * extensão atual.
	 *
	 * @param type tipo do campo.
	 * @return serviço extraído de {@link PluginServices} quando compatível, ou
	 *         instância obtida do container global.
	 */
	private Object resolveForField(Class<?> type) {
		Object fromServices = fromServices(type, activeServices.get());
		if (fromServices != null) {
			return fromServices;
		}
		return get(type);
	}

	/**
	 * Procura em {@link PluginServices} um serviço compatível com o tipo
	 * solicitado.
	 *
	 * <p>Verifica primeiro o próprio objeto {@code services} e depois cada
	 * sub-serviço exposto (eventos, configurações, instalação, ambiente,
	 * atualizações, escopo, configurações do plugin, configurações da
	 * aplicação, unidade de trabalho e telemetria).</p>
	 *
	 * @param type     tipo desejado do campo/parâmetro.
	 * @param services serviços do plugin; se {@code null}, não há resultado.
	 * @return o sub-serviço compatível ou {@code null} se nenhum corresponder.
	 */
	private static Object fromServices(Class<?> type, PluginServices services) {
		if (services == null) {
			return null;
		}
		if (type.isInstance(services)) {
			return services;
		}
		if (type.isInstance(services.events())) {
			return services.events();
		}
		if (type.isInstance(services.settings())) {
			return services.settings();
		}
		if (type.isInstance(services.install())) {
			return services.install();
		}
		if (type.isInstance(services.environment())) {
			return services.environment();
		}
		if (type.isInstance(services.updates())) {
			return services.updates();
		}
		if (type.isInstance(services.scope())) {
			return services.scope();
		}
		if (type.isInstance(services.pluginSettings())) {
			return services.pluginSettings();
		}
		if (type.isInstance(services.appSettings())) {
			return services.appSettings();
		}
		if (type.isInstance(services.unitOfWork())) {
			return services.unitOfWork();
		}
		if (type.isInstance(services.telemetry())) {
			return services.telemetry();
		}
		return null;
	}

	/**
	 * Configura uma extensão de plugin: injeta os campos anotados com
	 * {@link Inject} e executa os métodos {@code @OnInit} declarados nela.
	 *
	 * <p>Durante a configuração, o {@link PluginServices} informado fica
	 * associado à thread atual, de modo que campos compatíveis com os serviços
	 * do plugin sejam resolvidos a partir dele, e não do container global. O
	 * estado associado à extensão é guardado em mapa de referências fracas
	 * para permitir o descarte posterior. Chamadas concorrentes para extensões
	 * diferentes são isoladas pelo {@link ThreadLocal}.</p>
	 *
	 * @param extension extensão a configurar; se {@code null}, nada é feito.
	 * @param services  serviços do plugin a disponibilizar para injeção; pode
	 *                  ser {@code null}.
	 * @throws IllegalStateException se a injeção de campos ou a execução de um
	 *                               método {@code @OnInit} falhar.
	 */
	public void configureExtension(Object extension, PluginServices services) {
		if (extension == null) {
			return;
		}
		ExtensionState state = new ExtensionState();
		state.services = services;
		extensionStates.put(extension, state);
		activeServices.set(services);
		try {
			injectFields(extension);
			invokeLifecycle(extension, com.dsg.nexusmod.ui.lifecycle.OnInit.class, services);
		} finally {
			activeServices.remove();
		}
	}

	/**
	 * Descarta uma extensão de plugin previamente configurada, executando os
	 * métodos {@code @OnDispose} declarados nela.
	 *
	 * <p>A operação é idempotente: o estado é removido do mapa de forma
	 * sincronizada e a flag de descarte garante que os hooks sejam executados
	 * no máximo uma vez, mesmo sob chamadas concorrentes. Durante o descarte,
	 * os serviços originais do plugin são restaurados no contexto da thread
	 * para resolução de parâmetros e campos.</p>
	 *
	 * @param extension extensão a descartar; se {@code null} ou se já tiver
	 *                  sido descartada, nenhuma ação é realizada.
	 * @throws IllegalStateException se a execução de um método
	 *                               {@code @OnDispose} falhar.
	 */
	public void disposeExtension(Object extension) {
		if (extension == null) {
			return;
		}
		ExtensionState state;
		synchronized (extensionStates) {
			state = extensionStates.remove(extension);
			if (state == null || state.disposed) {
				return;
			}
			state.disposed = true;
		}
		activeServices.set(state.services);
		try {
			invokeLifecycle(extension, com.dsg.nexusmod.ui.lifecycle.OnDispose.class, state.services);
		} finally {
			activeServices.remove();
		}
	}

	/**
	 * Invoca métodos declarados na classe concreta de {@code target} que
	 * estejam anotados com a anotação de lifecycle informada.
	 *
	 * <p>Métodos estáticos são ignorados. Métodos sem parâmetros são chamados
	 * diretamente; métodos com um parâmetro recebem {@code services} se o tipo
	 * do parâmetro for compatível, ou têm o argumento resolvido via
	 * {@link #resolveForField(Class)}. Métodos com mais de um parâmetro não
	 * são invocados.</p>
	 *
	 * @param target     instância que contém os métodos de lifecycle.
	 * @param annotation anotação que identifica o hook ({@code @OnInit} ou
	 *                   {@code @OnDispose}).
	 * @param services   serviços do plugin usados na resolução de argumentos.
	 * @throws IllegalStateException se um hook lançar exceção (a causa original
	 *                               é preservada) ou se a invocação reflexiva
	 *                               falhar.
	 */
	private void invokeLifecycle(Object target, Class<? extends Annotation> annotation, PluginServices services) {
		for (Method method : target.getClass().getDeclaredMethods()) {
			if (!method.isAnnotationPresent(annotation) || Modifier.isStatic(method.getModifiers())) {
				continue;
			}
			try {
				method.setAccessible(true);
				if (method.getParameterCount() == 0) {
					method.invoke(target);
				} else if (method.getParameterCount() == 1) {
					Class<?> param = method.getParameterTypes()[0];
					Object argument = param.isInstance(services) ? services : resolveForField(param);
					method.invoke(target, argument);
				}
			} catch (InvocationTargetException e) {
				throw new IllegalStateException("Erro em " + annotation.getSimpleName() + " de " + target.getClass(),
						e.getCause());
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Falha ao chamar " + annotation.getSimpleName(), e);
			}
		}
	}
}
