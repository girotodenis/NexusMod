package com.dsg.nexusmod.telemetry;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import com.dsg.nexusmod.json.JsonObject;

/**
 * Registro imutável de auditoria produzido pelo host ou por plugins.
 *
 * <p>Campos obrigatórios são validados no construtor compacto. Mensagens são
 * truncadas em {@link #MAX_MESSAGE_LENGTH} caracteres, metadados nulos são
 * normalizados para {@link JsonObject#empty()} e versões de schema menores que
 * um assumem {@link #CURRENT_SCHEMA_VERSION}. O payload de metadados é limitado
 * a {@link #MAX_METADATA_BYTES} bytes UTF-8.</p>
 *
 * @param timestampEpochMs instante do evento em epoch millis
 * @param sessionId        identificador da sessão do plugin/host
 * @param actorType        tipo do ator ({@code plugin}, {@code host}, ...)
 * @param actorId          identificador do ator (ex.: {@code pluginId})
 * @param category         categoria do evento (ex.: {@code PLUGIN}, {@code SETTINGS})
 * @param action           ação executada (ex.: {@code INSTALL}, {@code SET})
 * @param targetType       tipo do alvo; pode ser vazio
 * @param targetId         identificador do alvo; pode ser vazio
 * @param outcome          desfecho da operação
 * @param severity         severidade do registro
 * @param correlationId    correlação entre eventos da mesma operação
 * @param appVersion       versão do host no momento do evento
 * @param message          mensagem descritiva (truncada)
 * @param metadata         metadados JSON simples e imutáveis
 * @param schemaVersion    versão do schema do registro
 */
public record AuditRecord(
		long timestampEpochMs,
		String sessionId,
		String actorType,
		String actorId,
		String category,
		String action,
		String targetType,
		String targetId,
		Outcome outcome,
		Severity severity,
		String correlationId,
		String appVersion,
		String message,
		JsonObject metadata,
		int schemaVersion) {

	/** Versão atual do schema de auditoria. */
	public static final int CURRENT_SCHEMA_VERSION = 1;
	/** Tamanho máximo da mensagem, em caracteres. */
	public static final int MAX_MESSAGE_LENGTH = 1024;
	/** Tamanho máximo do JSON de metadados, em bytes UTF-8. */
	public static final int MAX_METADATA_BYTES = 4096;

	/**
	 * Valida e normaliza os campos do registro.
	 *
	 * @throws IllegalArgumentException se {@code timestampEpochMs} for negativo,
	 *                                  campos obrigatórios estiverem vazios ou os
	 *                                  metadados excederem o limite
	 */
	public AuditRecord {
		if (timestampEpochMs < 0) {
			throw new IllegalArgumentException("timestampEpochMs não pode ser negativo");
		}
		actorType = requireText(actorType, "actorType");
		actorId = requireText(actorId, "actorId");
		category = requireText(category, "category");
		action = requireText(action, "action");
		sessionId = sessionId == null ? "" : sessionId;
		targetType = targetType == null ? "" : targetType;
		targetId = targetId == null ? "" : targetId;
		outcome = outcome == null ? Outcome.SUCCESS : outcome;
		severity = severity == null ? Severity.INFO : severity;
		correlationId = correlationId == null ? "" : correlationId;
		appVersion = appVersion == null ? "" : appVersion;
		message = truncate(message == null ? "" : message, MAX_MESSAGE_LENGTH);
		metadata = metadata == null ? JsonObject.empty() : metadata;
		schemaVersion = schemaVersion <= 0 ? CURRENT_SCHEMA_VERSION : schemaVersion;
		if (metadataBytes(metadata) > MAX_METADATA_BYTES) {
			throw new IllegalArgumentException("metadata excede " + MAX_METADATA_BYTES + " bytes");
		}
	}

	/**
	 * Cria um registro de auditoria preenchendo campos opcionais com padrões
	 * seguros.
	 *
	 * @param timestampEpochMs instante em epoch millis
	 * @param actorType        tipo do ator
	 * @param actorId          identificador do ator
	 * @param category         categoria
	 * @param action           ação
	 * @param outcome          desfecho
	 * @param severity         severidade
	 * @param message          mensagem
	 * @return novo registro normalizado
	 */
	public static AuditRecord of(long timestampEpochMs, String actorType, String actorId, String category,
			String action, Outcome outcome, Severity severity, String message) {
		return new AuditRecord(timestampEpochMs, "", actorType, actorId, category, action, "", "",
				outcome, severity, "", "", message, JsonObject.empty(), CURRENT_SCHEMA_VERSION);
	}

	/**
	 * Calcula o tamanho aproximado do JSON em bytes UTF-8.
	 *
	 * @param value objeto JSON; pode ser {@code null}
	 * @return tamanho em bytes; zero para {@code null}
	 */
	public static int metadataBytes(JsonObject value) {
		return value == null ? 0 : value.toString().getBytes(StandardCharsets.UTF_8).length;
	}

	/**
	 * Trunca um texto ao limite informado.
	 *
	 * @param value   texto original; nulo vira vazio
	 * @param maxLen  limite em caracteres; deve ser maior que zero
	 * @return texto truncado
	 */
	static String truncate(String value, int maxLen) {
		if (value == null) {
			return "";
		}
		return value.length() <= maxLen ? value : value.substring(0, maxLen);
	}

	private static String requireText(String value, String field) {
		Objects.requireNonNull(value, field + " não pode ser nulo");
		if (value.isBlank()) {
			throw new IllegalArgumentException(field + " não pode ser vazio");
		}
		return value;
	}
}
