package com.dsg.nexusmod.telemetry;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.dsg.nexusmod.json.JsonArray;
import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.json.JsonString;
import com.dsg.nexusmod.json.JsonValue;

/**
 * Redação e limitação de metadados de auditoria.
 *
 * <p>Chaves sensíveis ({@code token}, {@code password}, {@code secret},
 * {@code authorization}, {@code cookie}, {@code apikey}, {@code credential})
 * têm o valor substituído por {@code "***"}. Strings que parecem URLs têm
 * userinfo e query string removidos. O resultado final é limitado ao número
 * máximo de bytes UTF-8; se exceder, é substituído por um objeto indicando o
 * truncamento.</p>
 */
public final class TelemetryRedactor {

	private static final String MASK = "***";
	private static final String[] SENSITIVE_KEY_PARTS = { "token", "password", "secret", "authorization", "cookie",
			"apikey", "api_key", "credential" };

	private TelemetryRedactor() {
	}

	/**
	 * Redige e limita um objeto JSON de metadados.
	 *
	 * @param metadata metadados originais; pode ser {@code null}
	 * @param maxBytes limite em bytes UTF-8
	 * @return metadados redigidos e limitados; nunca {@code null}
	 */
	public static JsonObject redact(JsonObject metadata, int maxBytes) {
		if (metadata == null || metadata.isEmpty()) {
			return JsonObject.empty();
		}
		JsonObject redacted = redactObject(metadata);
		int bytes = redacted.toString().getBytes(StandardCharsets.UTF_8).length;
		if (bytes <= maxBytes) {
			return redacted;
		}
		return JsonObject.builder()
				.put("truncated", true)
				.put("originalBytes", BigDecimal.valueOf(bytes))
				.build();
	}

	private static JsonObject redactObject(JsonObject source) {
		JsonObject.Builder builder = JsonObject.builder();
		for (String key : source.keys()) {
			JsonValue value = source.get(key);
			if (isSensitiveKey(key)) {
				builder.put(key, MASK);
			} else {
				builder.put(key, redactValue(value));
			}
		}
		return builder.build();
	}

	private static JsonValue redactValue(JsonValue value) {
		if (value instanceof JsonObject object) {
			return redactObject(object);
		}
		if (value instanceof JsonArray array) {
			List<JsonValue> items = new ArrayList<>(array.size());
			for (int i = 0; i < array.size(); i++) {
				items.add(redactValue(array.get(i)));
			}
			return JsonArray.of(items.toArray(JsonValue[]::new));
		}
		if (value instanceof JsonString string) {
			return new JsonString(stripUrlSecrets(string.value()));
		}
		return value;
	}

	/**
	 * Informa se a chave é sensível por conter um dos termos proibidos.
	 *
	 * @param key chave a verificar
	 * @return {@code true} se deve ser mascarada
	 */
	public static boolean isSensitiveKey(String key) {
		if (key == null) {
			return false;
		}
		String normalized = key.toLowerCase(Locale.ROOT);
		for (String part : SENSITIVE_KEY_PARTS) {
			if (normalized.contains(part)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Remove userinfo e query string de uma URL textual.
	 *
	 * @param text texto original
	 * @return texto sem segredos de URL
	 */
	public static String stripUrlSecrets(String text) {
		if (text == null) {
			return null;
		}
		String trimmed = text.trim();
		String lower = trimmed.toLowerCase(Locale.ROOT);
		if (!(lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("ftp://"))) {
			return text;
		}
		int schemeEnd = trimmed.indexOf("://") + 3;
		String rest = trimmed.substring(schemeEnd);
		int fragmentIndex = rest.indexOf('#');
		if (fragmentIndex >= 0) {
			rest = rest.substring(0, fragmentIndex);
		}
		int queryIndex = rest.indexOf('?');
		if (queryIndex >= 0) {
			rest = rest.substring(0, queryIndex);
		}
		int slashIndex = rest.indexOf('/');
		String authority = slashIndex >= 0 ? rest.substring(0, slashIndex) : rest;
		String path = slashIndex >= 0 ? rest.substring(slashIndex) : "";
		int atIndex = authority.lastIndexOf('@');
		if (atIndex >= 0) {
			authority = authority.substring(atIndex + 1);
		}
		return trimmed.substring(0, schemeEnd) + authority + path;
	}
}
