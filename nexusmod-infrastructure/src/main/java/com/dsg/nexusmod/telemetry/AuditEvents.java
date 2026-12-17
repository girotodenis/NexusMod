package com.dsg.nexusmod.telemetry;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.osgi.AppInfo;

/**
 * Utilitário para montar e emitir registros de auditoria do host a partir de
 * decorators e pontos de instrumentação.
 */
public final class AuditEvents {

	/** Categoria de eventos de instalação/remoção de plugins. */
	public static final String CATEGORY_PLUGIN = "PLUGIN";
	/** Categoria de eventos de atualização online de plugins. */
	public static final String CATEGORY_UPDATE = "UPDATE";
	/** Categoria de eventos de ciclo de vida de plugins. */
	public static final String CATEGORY_LIFECYCLE = "PLUGIN_LIFECYCLE";
	/** Categoria de eventos de alteração de configurações. */
	public static final String CATEGORY_SETTINGS = "SETTINGS";
	/** Categoria de eventos de ciclo de vida da aplicação. */
	public static final String CATEGORY_APP = "APP";

	private AuditEvents() {
	}

	/**
	 * Gera um novo identificador de correlação.
	 *
	 * @return UUID textual
	 */
	public static String newCorrelationId() {
		return UUID.randomUUID().toString();
	}

	/**
	 * Constrói um registro de auditoria do host com os campos padrão
	 * ({@code actorType=host}, {@code actorId=host}, versão do app).
	 *
	 * @param clock         relógio para timestamp
	 * @param category      categoria
	 * @param action        ação
	 * @param targetType    tipo do alvo; pode ser nulo
	 * @param targetId      identificador do alvo; pode ser nulo
	 * @param outcome       desfecho
	 * @param severity      severidade
	 * @param correlationId correlação; nula gera novo UUID
	 * @param message       mensagem descritiva
	 * @param metadata      metadados simples (String, Number, Boolean)
	 * @return registro pronto para publicação
	 */
	public static AuditRecord record(Clock clock, String category, String action, String targetType, String targetId,
			Outcome outcome, Severity severity, String correlationId, String message, Map<String, ?> metadata) {
		Clock effectiveClock = clock == null ? Clock.systemUTC() : clock;
		String correlation = correlationId == null || correlationId.isBlank() ? newCorrelationId() : correlationId;
		JsonObject json = toJson(metadata);
		return new AuditRecord(effectiveClock.millis(), "host", "host", "host", category, action,
				targetType == null ? "" : targetType, targetId == null ? "" : targetId,
				outcome == null ? Outcome.SUCCESS : outcome,
				severity == null ? Severity.INFO : severity, correlation, AppInfo.VERSION,
				message == null ? "" : message, json, AuditRecord.CURRENT_SCHEMA_VERSION);
	}

	/**
	 * Emite um registro de auditoria de forma tolerante a falhas. Nunca lança
	 * exceção.
	 *
	 * @param port          porta de telemetria; {@code null} é ignorado
	 * @param record        registro a publicar
	 */
	public static void emit(TelemetryPort port, AuditRecord record) {
		if (port == null || record == null) {
			return;
		}
		try {
			port.audit(record);
		} catch (Throwable ignored) {
			// Telemetria nunca deve interferir na operação original.
		}
	}

	/**
	 * Converte metadados simples em {@link JsonObject}, descartando tipos não
	 * suportados.
	 *
	 * @param metadata mapa original; pode ser {@code null}
	 * @return objeto JSON imutável
	 */
	public static JsonObject toJson(Map<String, ?> metadata) {
		if (metadata == null || metadata.isEmpty()) {
			return JsonObject.empty();
		}
		JsonObject.Builder builder = JsonObject.builder();
		for (Map.Entry<String, ?> entry : metadata.entrySet()) {
			String key = entry.getKey();
			Object value = entry.getValue();
			if (key == null || value == null) {
				continue;
			}
			if (value instanceof String string) {
				builder.put(key, string);
			} else if (value instanceof Boolean bool) {
				builder.put(key, bool.booleanValue());
			} else if (value instanceof Number number) {
				double asDouble = number.doubleValue();
				if (Double.isFinite(asDouble)) {
					builder.put(key, number instanceof BigDecimal decimal
							? decimal
							: BigDecimal.valueOf(asDouble));
				}
			} else if (value instanceof Enum<?> enumValue) {
				builder.put(key, enumValue.name());
			}
		}
		return builder.build();
	}
}
