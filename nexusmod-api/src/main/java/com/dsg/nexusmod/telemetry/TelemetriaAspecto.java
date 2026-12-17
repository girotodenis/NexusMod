package com.dsg.nexusmod.telemetry;

import java.lang.reflect.Array;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonBoolean;
import com.dsg.nexusmod.json.JsonNull;
import com.dsg.nexusmod.json.JsonNumber;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonString;
import com.dsg.nexusmod.json.JsonValue;

/**
 * Cria proxies que aplicam {@link Telemetria} e {@link Auditoria} em métodos
 * anotados da implementação.
 *
 * <p>Como o proxy é baseado em interface ({@link Proxy}), o plugin declara um
 * contrato de interface para o serviço e o envolve com
 * {@link TelemetryPort#envolver(Class, Object)} ou
 * {@link #envolver(Class, Object, TelemetryPort)}. Os métodos anotados podem
 * estar na implementação ou na interface; {@link AuditoriaInput} marca
 * parâmetros incluídos nos metadados e o valor de retorno é registrado em
 * {@code resultado} (e usado para derivar o alvo quando possui {@code id}).</p>
 *
 * <p>Nenhuma falha de telemetria deve interromper a operação de negócio: erros
 * ao montar métricas/auditoria são ignorados pelo aspecto.</p>
 */
public final class TelemetriaAspecto {

	/** Categoria padrão quando {@link Auditoria#categoria()} está vazia. */
	public static final String CATEGORIA_PADRAO = "NEGOCIO";
	/** Chave de metadados usada para o valor de retorno do método. */
	public static final String METADATA_RESULTADO = "resultado";
	/** Limite de profundidade na conversão de objetos para metadados. */
	private static final int MAX_DEPTH = 3;
	/** Limite de tamanho de textos convertidos para metadados. */
	private static final int MAX_STRING_LENGTH = 256;

	private TelemetriaAspecto() {
	}

	/**
	 * Envolve a implementação em um proxy com a categoria padrão
	 * {@value #CATEGORIA_PADRAO}.
	 *
	 * @param contrato interface pública do serviço
	 * @param alvo     implementação que contém os métodos anotados
	 * @param port     porta de telemetria; {@code null} usa a porta no-op
	 * @param <T>      tipo do contrato
	 * @return proxy instrumentado
	 */
	public static <T> T envolver(Class<T> contrato, T alvo, TelemetryPort port) {
		return envolver(contrato, alvo, port, CATEGORIA_PADRAO);
	}

	/**
	 * Envolve a implementação em um proxy instrumentado.
	 *
	 * @param contrato        interface pública do serviço
	 * @param alvo            implementação que contém os métodos anotados
	 * @param port            porta de telemetria; {@code null} usa a porta no-op
	 * @param categoriaPadrao categoria de auditoria usada quando a anotação não
	 *                        informa uma
	 * @param <T>             tipo do contrato
	 * @return proxy instrumentado
	 * @throws NullPointerException     se o contrato ou o alvo forem nulos
	 * @throws IllegalArgumentException se o contrato não for interface ou o alvo
	 *                                  não o implementar
	 */
	@SuppressWarnings("unchecked")
	public static <T> T envolver(Class<T> contrato, T alvo, TelemetryPort port, String categoriaPadrao) {
		Objects.requireNonNull(contrato, "contrato não pode ser nulo");
		Objects.requireNonNull(alvo, "alvo não pode ser nulo");
		if (!contrato.isInterface()) {
			throw new IllegalArgumentException(
					"O contrato de telemetria deve ser uma interface: " + contrato.getName());
		}
		if (!contrato.isInstance(alvo)) {
			throw new IllegalArgumentException(
					"O alvo " + alvo.getClass().getName() + " não implementa " + contrato.getName());
		}
		TelemetryPort porta = port == null ? TelemetryPort.noop() : port;
		String categoria = categoriaPadrao == null || categoriaPadrao.isBlank()
				? CATEGORIA_PADRAO
				: categoriaPadrao.trim();
		InvocationHandler handler = new Handler(alvo, porta, categoria);
		return (T) Proxy.newProxyInstance(contrato.getClassLoader(), new Class<?>[] { contrato }, handler);
	}

	private static final class Handler implements InvocationHandler {

		private final Object alvo;
		private final TelemetryPort port;
		private final String categoriaPadrao;
		private final ConcurrentMap<Method, MetodoInstrumentado> cache = new ConcurrentHashMap<>();

		private Handler(Object alvo, TelemetryPort port, String categoriaPadrao) {
			this.alvo = alvo;
			this.port = port;
			this.categoriaPadrao = categoriaPadrao;
		}

		@Override
		public Object invoke(Object proxy, Method metodoContrato, Object[] args) throws Throwable {
			if (metodoContrato.getDeclaringClass() == Object.class) {
				return switch (metodoContrato.getName()) {
				case "equals" -> proxy == args[0];
				case "hashCode" -> System.identityHashCode(proxy);
				case "toString" -> "TelemetriaProxy[" + alvo + "]";
				default -> invocar(metodoContrato, args);
				};
			}
			MetodoInstrumentado metodo = cache.computeIfAbsent(metodoContrato, this::resolver);
			if (metodo.telemetria() == null && metodo.auditoria() == null) {
				return invocar(metodo.impl(), args);
			}
			return executar(metodo, metodoContrato, args);
		}

		private Object executar(MetodoInstrumentado metodo, Method metodoContrato, Object[] args) throws Throwable {
			Metricas metricas = abrirMetricas(metodo.telemetria(), metodoContrato.getName());
			long inicio = System.nanoTime();
			try {
				Object resultado = invocar(metodo.impl(), args);
				if (metricas != null) {
					incrementar(metricas.sucesso());
				}
				if (metodo.auditoria() != null) {
					auditarSucesso(metodo, args, resultado, metricas);
				}
				return resultado;
			} catch (Throwable erro) {
				if (metricas != null) {
					incrementar(metricas.falha());
				}
				if (metodo.auditoria() != null) {
					auditarFalha(metodo, args, erro, metricas);
				}
				throw erro;
			} finally {
				if (metricas != null && metricas.timer() != null) {
					registrarTempo(metricas.timer(), System.nanoTime() - inicio);
				}
			}
		}

		private MetodoInstrumentado resolver(Method metodoContrato) {
			Method impl;
			try {
				impl = alvo.getClass().getMethod(metodoContrato.getName(), metodoContrato.getParameterTypes());
			} catch (NoSuchMethodException e) {
				impl = metodoContrato;
			}
			impl.trySetAccessible();

			Telemetria telemetria = impl.getAnnotation(Telemetria.class);
			if (telemetria == null) {
				telemetria = metodoContrato.getAnnotation(Telemetria.class);
			}
			Auditoria auditoria = impl.getAnnotation(Auditoria.class);
			if (auditoria == null) {
				auditoria = metodoContrato.getAnnotation(Auditoria.class);
			}
			List<EntradaParametro> entradas = new ArrayList<>();
			if (auditoria != null) {
				AnnotationData implParametros = new AnnotationData(impl);
				AnnotationData contratoParametros = new AnnotationData(metodoContrato);
				for (int i = 0; i < metodoContrato.getParameterCount(); i++) {
					AuditoriaInput input = implParametros.input(i);
					if (input == null) {
						input = contratoParametros.input(i);
					}
					if (input != null) {
						String chave = input.value();
						if (chave.isBlank()) {
							chave = implParametros.nome(i);
						}
						entradas.add(new EntradaParametro(i, chave));
					}
				}
			}
			return new MetodoInstrumentado(impl, telemetria, auditoria, List.copyOf(entradas));
		}

		private Object invocar(Method impl, Object[] args) throws Throwable {
			try {
				return impl.invoke(alvo, args);
			} catch (InvocationTargetException e) {
				throw e.getCause() == null ? e : e.getCause();
			} catch (IllegalAccessException e) {
				throw new IllegalStateException("Não foi possível invocar " + impl, e);
			}
		}

		private Metricas abrirMetricas(Telemetria telemetria, String nomeMetodo) {
			if (telemetria == null) {
				return null;
			}
			try {
				String recurso = telemetria.value();
				String operacao = telemetria.operacao().isBlank() ? nomeMetodo : telemetria.operacao();
				Timer timer = port.timer(recurso + ".operacao", Map.of("operation", operacao));
				Counter sucesso = port.counter(recurso + ".operacoes",
						Map.of("operation", operacao, "result", "success"));
				Counter falha = port.counter(recurso + ".operacoes",
						Map.of("operation", operacao, "result", "failure"));
				return new Metricas(recurso, operacao, timer, sucesso, falha);
			} catch (Throwable ignored) {
				return null;
			}
		}

		private void auditarSucesso(MetodoInstrumentado metodo, Object[] args, Object resultado, Metricas metricas) {
			try {
				Auditoria auditoria = metodo.auditoria();
				String alvoTipo = alvoTipo(auditoria, metricas);
				String alvoId = extrairId(resultado);
				if (alvoId.isEmpty()) {
					alvoId = primeiroIdInput(metodo, args);
				}
				String mensagem = !auditoria.mensagem().isBlank()
						? auditoria.mensagem()
						: auditoria.value() + " concluído";
				JsonObject metadata = metadata(metodo, args, resultado, null);
				publicar(auditoria, alvoTipo, alvoId, auditoria.desfecho(), auditoria.gravidade(), mensagem,
						metadata);
			} catch (Throwable ignored) {
				// Telemetria nunca deve interferir na operação original.
			}
		}

		private void auditarFalha(MetodoInstrumentado metodo, Object[] args, Throwable erro, Metricas metricas) {
			try {
				Auditoria auditoria = metodo.auditoria();
				String alvoTipo = alvoTipo(auditoria, metricas);
				String alvoId = primeiroIdInput(metodo, args);
				String mensagem = !auditoria.mensagem().isBlank()
						? auditoria.mensagem()
						: auditoria.value() + " falhou";
				JsonObject metadata = metadata(metodo, args, null, erro);
				publicar(auditoria, alvoTipo, alvoId, auditoria.desfechoFalha(), auditoria.gravidadeFalha(),
						mensagem, metadata);
			} catch (Throwable ignored) {
				// Telemetria nunca deve interferir na operação original.
			}
		}

		private void publicar(Auditoria auditoria, String alvoTipo, String alvoId, Outcome outcome,
				Severity severity, String mensagem, JsonObject metadata) {
			String categoria = !auditoria.categoria().isBlank() ? auditoria.categoria() : categoriaPadrao;
			AuditRecord record = new AuditRecord(System.currentTimeMillis(), "", "plugin", "plugin", categoria,
					auditoria.value(), alvoTipo == null ? "" : alvoTipo, alvoId == null ? "" : alvoId, outcome,
					severity, "", "", mensagem, metadata, AuditRecord.CURRENT_SCHEMA_VERSION);
			port.audit(record);
		}

		private String alvoTipo(Auditoria auditoria, Metricas metricas) {
			if (!auditoria.alvoTipo().isBlank()) {
				return auditoria.alvoTipo();
			}
			return metricas == null ? "" : metricas.recurso();
		}

		private String primeiroIdInput(MetodoInstrumentado metodo, Object[] args) {
			if (args == null) {
				return "";
			}
			for (EntradaParametro entrada : metodo.inputs()) {
				if (entrada.index() < args.length) {
					String id = extrairId(args[entrada.index()]);
					if (!id.isEmpty()) {
						return id;
					}
				}
			}
			return "";
		}

		private JsonObject metadata(MetodoInstrumentado metodo, Object[] args, Object resultado, Throwable erro) {
			JsonObject.Builder builder = JsonObject.builder();
			if (args != null) {
				for (EntradaParametro entrada : metodo.inputs()) {
					if (entrada.index() < args.length) {
						builder.put(entrada.chave(), toJson(args[entrada.index()], 0));
					}
				}
			}
			if (resultado != null) {
				builder.put(METADATA_RESULTADO, toJson(resultado, 0));
			}
			if (erro != null) {
				builder.put("erroTipo", new JsonString(erro.getClass().getSimpleName()));
				String texto = erro.getMessage() == null ? "" : erro.getMessage();
				builder.put("erroMensagem", new JsonString(limitar(texto, 300)));
			}
			JsonObject metadata = builder.build();
			int bytes = AuditRecord.metadataBytes(metadata);
			if (bytes > AuditRecord.MAX_METADATA_BYTES) {
				return JsonObject.builder()
						.put("truncated", true)
						.put("originalBytes", BigDecimal.valueOf(bytes))
						.build();
			}
			return metadata;
		}

		private static void incrementar(Counter counter) {
			try {
				counter.increment();
			} catch (Throwable ignored) {
			}
		}

		private static void registrarTempo(Timer timer, long nanos) {
			try {
				timer.record(nanos);
			} catch (Throwable ignored) {
			}
		}
	}

	private static final class AnnotationData {
		private final java.lang.annotation.Annotation[][] anotacoes;
		private final Parameter[] parametros;

		AnnotationData(Method metodo) {
			this.anotacoes = metodo.getParameterAnnotations();
			this.parametros = metodo.getParameters();
		}

		AuditoriaInput input(int index) {
			if (index >= anotacoes.length) {
				return null;
			}
			for (java.lang.annotation.Annotation anotacao : anotacoes[index]) {
				if (anotacao instanceof AuditoriaInput input) {
					return input;
				}
			}
			return null;
		}

		String nome(int index) {
			String nome = index < parametros.length ? parametros[index].getName() : null;
			if (nome == null || nome.isBlank() || nome.matches("arg\\d+")) {
				return index == 0 ? "input" : "input" + index;
			}
			return nome;
		}
	}

	private record Metricas(String recurso, String operacao, Timer timer, Counter sucesso, Counter falha) {
	}

	private record EntradaParametro(int index, String chave) {
	}

	private record MetodoInstrumentado(Method impl, Telemetria telemetria, Auditoria auditoria,
			List<EntradaParametro> inputs) {
	}

	private static JsonValue toJson(Object value, int depth) {
		if (value == null || value instanceof JsonNull) {
			return JsonNull.INSTANCE;
		}
		if (value instanceof JsonValue json) {
			return json;
		}
		if (value instanceof String || value instanceof CharSequence) {
			return new JsonString(limitar(value.toString(), MAX_STRING_LENGTH));
		}
		if (value instanceof Boolean bool) {
			return new JsonBoolean(bool.booleanValue());
		}
		if (value instanceof BigDecimal decimal) {
			return new JsonNumber(decimal);
		}
		if (value instanceof Number numero) {
			double valor = numero.doubleValue();
			if (!Double.isFinite(valor)) {
				return JsonNull.INSTANCE;
			}
			try {
				return new JsonNumber(new BigDecimal(numero.toString()));
			} catch (NumberFormatException e) {
				return new JsonNumber(BigDecimal.valueOf(valor));
			}
		}
		if (value instanceof Enum<?> enumValue) {
			return new JsonString(enumValue.name());
		}
		if (value instanceof TemporalAccessor || value instanceof UUID || value instanceof Path) {
			return new JsonString(limitar(value.toString(), MAX_STRING_LENGTH));
		}
		if (depth >= MAX_DEPTH) {
			return new JsonString(limitar(String.valueOf(value), MAX_STRING_LENGTH));
		}
		if (value instanceof Map<?, ?> map) {
			JsonObject.Builder builder = JsonObject.builder();
			for (Map.Entry<?, ?> entry : map.entrySet()) {
				if (entry.getKey() != null) {
					builder.put(String.valueOf(entry.getKey()), toJson(entry.getValue(), depth + 1));
				}
			}
			return builder.build();
		}
		if (value instanceof Iterable<?> iterable) {
			List<JsonValue> itens = new ArrayList<>();
			for (Object item : iterable) {
				itens.add(toJson(item, depth + 1));
			}
			return JsonArray.of(itens.toArray(JsonValue[]::new));
		}
		if (value.getClass().isArray()) {
			int tamanho = Array.getLength(value);
			JsonValue[] itens = new JsonValue[tamanho];
			for (int i = 0; i < tamanho; i++) {
				itens[i] = toJson(Array.get(value, i), depth + 1);
			}
			return JsonArray.of(itens);
		}
		if (value.getClass().isRecord()) {
			JsonObject.Builder builder = JsonObject.builder();
			for (RecordComponent componente : value.getClass().getRecordComponents()) {
				try {
					Method accessor = componente.getAccessor();
					accessor.trySetAccessible();
					builder.put(componente.getName(), toJson(accessor.invoke(value), depth + 1));
				} catch (Throwable ignored) {
				}
			}
			return builder.build();
		}
		return new JsonString(limitar(String.valueOf(value), MAX_STRING_LENGTH));
	}

	private static String extrairId(Object value) {
		if (value == null) {
			return "";
		}
		if (value instanceof Number || value instanceof String || value instanceof UUID) {
			return String.valueOf(value);
		}
		if (value instanceof Map<?, ?> map && map.get("id") != null) {
			return String.valueOf(map.get("id"));
		}
		if (value.getClass().isRecord()) {
			for (RecordComponent componente : value.getClass().getRecordComponents()) {
				if ("id".equals(componente.getName())) {
					try {
						Method accessor = componente.getAccessor();
						accessor.trySetAccessible();
						Object id = accessor.invoke(value);
						return id == null ? "" : String.valueOf(id);
					} catch (Throwable ignored) {
						return "";
					}
				}
			}
		}
		for (String nome : List.of("getId", "id")) {
			try {
				Method metodo = value.getClass().getMethod(nome);
				metodo.trySetAccessible();
				Object id = metodo.invoke(value);
				return id == null ? "" : String.valueOf(id);
			} catch (Throwable ignored) {
			}
		}
		return "";
	}

	private static String limitar(String value, int max) {
		if (value == null) {
			return "";
		}
		return value.length() <= max ? value : value.substring(0, max);
	}
}
