package com.dsg.nexusmod.security;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Evento estruturado de auditoria do fluxo de IA. Argumentos sensíveis devem
 * ser redigidos antes da persistência/consulta.
 */
public record AuditEvent(
		Instant timestamp,
		String operation,
		String outcome,
		boolean success,
		String tool,
		String conversationId,
		String pluginId,
		String version,
		String promptSummary,
		Map<String, Object> arguments,
		String result,
		String error,
		long durationMs) {

	public static final String SUCCESS = "SUCCESS";
	public static final String FAILURE = "FAILURE";
	public static final String ALLOWED = "ALLOWED";
	public static final String DENIED = "DENIED";
	public static final String EXPIRED = "EXPIRED";
	public static final String CANCELLED = "CANCELLED";

	public AuditEvent {
		timestamp = timestamp == null ? Instant.now() : timestamp;
		operation = operation == null ? "" : operation;
		outcome = outcome == null ? "" : outcome;
		tool = tool == null ? "" : tool;
		conversationId = conversationId == null ? "" : conversationId;
		pluginId = pluginId == null ? "" : pluginId;
		version = version == null ? "" : version;
		promptSummary = promptSummary == null ? "" : promptSummary;
		arguments = arguments == null
				? Map.of()
				: Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
		result = result == null ? "" : result;
		error = error == null ? "" : error;
		durationMs = Math.max(0L, durationMs);
	}

	public static Builder builder(String operation) {
		return new Builder(operation);
	}

	public static Builder builder(Instant timestamp, String operation) {
		return new Builder(operation).timestamp(timestamp);
	}

	public static final class Builder {
		private Instant timestamp = Instant.now();
		private String operation;
		private String outcome = "";
		private boolean success;
		private String tool = "";
		private String conversationId = "";
		private String pluginId = "";
		private String version = "";
		private String promptSummary = "";
		private Map<String, Object> arguments = new LinkedHashMap<>();
		private String result = "";
		private String error = "";
		private long durationMs;

		private Builder(String operation) {
			this.operation = operation == null ? "" : operation;
		}

		public Builder timestamp(Instant value) {
			this.timestamp = value;
			return this;
		}

		public Builder outcome(String value) {
			this.outcome = value;
			return this;
		}

		public Builder success(boolean value) {
			this.success = value;
			return this;
		}

		public Builder tool(String value) {
			this.tool = value;
			return this;
		}

		public Builder conversationId(String value) {
			this.conversationId = value;
			return this;
		}

		public Builder pluginId(String value) {
			this.pluginId = value;
			return this;
		}

		public Builder version(String value) {
			this.version = value;
			return this;
		}

		public Builder promptSummary(String value) {
			this.promptSummary = value;
			return this;
		}

		public Builder arguments(Map<String, Object> value) {
			this.arguments = value == null ? new LinkedHashMap<>() : new LinkedHashMap<>(value);
			return this;
		}

		public Builder result(String value) {
			this.result = value;
			return this;
		}

		public Builder error(String value) {
			this.error = value;
			return this;
		}

		public Builder durationMs(long value) {
			this.durationMs = Math.max(0L, value);
			return this;
		}

		public AuditEvent build() {
			return new AuditEvent(timestamp, operation, outcome, success, tool, conversationId, pluginId, version,
					promptSummary, arguments, result, error, durationMs);
		}
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) {
			return true;
		}
		if (!(obj instanceof AuditEvent other)) {
			return false;
		}
		return success == other.success
				&& durationMs == other.durationMs
				&& Objects.equals(timestamp, other.timestamp)
				&& Objects.equals(operation, other.operation)
				&& Objects.equals(outcome, other.outcome)
				&& Objects.equals(tool, other.tool)
				&& Objects.equals(conversationId, other.conversationId)
				&& Objects.equals(pluginId, other.pluginId)
				&& Objects.equals(version, other.version)
				&& Objects.equals(promptSummary, other.promptSummary)
				&& Objects.equals(arguments, other.arguments)
				&& Objects.equals(result, other.result)
				&& Objects.equals(error, other.error);
	}

	@Override
	public int hashCode() {
		return Objects.hash(timestamp, operation, outcome, success, tool, conversationId, pluginId, version,
				promptSummary, arguments, result, error, durationMs);
	}
}
