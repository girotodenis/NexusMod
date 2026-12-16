package com.dsg.nexusmod.security;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Redige segredos em textos, mapas de argumentos e mensagens de erro. Combina
 * valores registrados explicitamente com padrões usuais de chaves/tokens.
 */
public final class SecretRedactor {

	public static final String MASK = "***";

	private static final Pattern JSON_ASSIGNMENT = Pattern.compile(
			"(?i)(\"?(?:api[_-]?key|access[_-]?token|refresh[_-]?token|token|secret|password|authorization|credential)\"?"
					+ "\\s*[:=]\\s*\")([^\"]*)(\")");
	private static final Pattern QUERY_ASSIGNMENT = Pattern.compile(
			"(?i)((?:api[_-]?key|access[_-]?token|token|secret|password)=)([^&\\s;]+)");
	private static final Pattern BEARER = Pattern.compile("(?i)(Bearer\\s+)([A-Za-z0-9._~+/=-]+)");
	private static final Pattern API_KEY_PREFIX = Pattern.compile("\\bsk-[A-Za-z0-9._-]{6,}\\b");
	private static final Set<String> SENSITIVE_KEYS = Set.of(
			"apikey", "api_key", "api-key", "secret", "password", "passwd",
			"token", "accesstoken", "access_token", "refreshtoken", "refresh_token",
			"authorization", "credential", "credentials", "privatekey", "private_key");

	private final Set<String> secrets = ConcurrentHashMap.newKeySet();
	private volatile List<String> orderedSecrets = List.of();

	public SecretRedactor() {
	}

	public SecretRedactor(Collection<String> initialSecrets) {
		if (initialSecrets != null) {
			for (String secret : initialSecrets) {
				registerSecret(secret);
			}
		}
	}

	/**
	 * Registra um valor para ser mascarado sempre que aparecer. Valores muito
	 * curtos são ignorados para evitar mascarar texto comum.
	 */
	public void registerSecret(String secret) {
		if (secret == null || secret.isBlank() || secret.length() < 4) {
			return;
		}
		if (secrets.add(secret)) {
			List<String> sorted = new ArrayList<>(secrets);
			sorted.sort(Comparator.comparingInt(String::length).reversed());
			orderedSecrets = List.copyOf(sorted);
		}
	}

	public String redact(String text) {
		if (text == null || text.isEmpty()) {
			return text == null ? "" : text;
		}
		String result = text;
		for (String secret : orderedSecrets) {
			if (result.contains(secret)) {
				result = result.replace(secret, MASK);
			}
		}
		result = JSON_ASSIGNMENT.matcher(result).replaceAll("$1" + MASK + "$3");
		result = QUERY_ASSIGNMENT.matcher(result).replaceAll("$1" + MASK);
		result = BEARER.matcher(result).replaceAll("$1" + MASK);
		result = API_KEY_PREFIX.matcher(result).replaceAll(MASK);
		return result;
	}

	public Map<String, Object> redactArguments(Map<String, Object> arguments) {
		Map<String, Object> result = new LinkedHashMap<>();
		if (arguments == null) {
			return result;
		}
		for (Map.Entry<String, Object> entry : arguments.entrySet()) {
			String key = entry.getKey() == null ? "" : entry.getKey();
			if (isSensitiveKey(key)) {
				result.put(key, MASK);
			} else {
				result.put(key, redactValue(entry.getValue(), 0));
			}
		}
		return result;
	}

	private Object redactValue(Object value, int depth) {
		if (value == null || depth > 8) {
			return value;
		}
		if (value instanceof String string) {
			return redact(string);
		}
		if (value instanceof Map<?, ?> map) {
			Map<String, Object> redacted = new LinkedHashMap<>();
			for (Map.Entry<?, ?> entry : map.entrySet()) {
				String key = entry.getKey() == null ? "" : String.valueOf(entry.getKey());
				if (isSensitiveKey(key)) {
					redacted.put(key, MASK);
				} else {
					redacted.put(key, redactValue(entry.getValue(), depth + 1));
				}
			}
			return redacted;
		}
		if (value instanceof Collection<?> collection) {
			List<Object> redacted = new ArrayList<>(collection.size());
			for (Object item : collection) {
				redacted.add(redactValue(item, depth + 1));
			}
			return redacted;
		}
		return value;
	}

	private static boolean isSensitiveKey(String key) {
		String normalized = key.toLowerCase(Locale.ROOT).replace(" ", "");
		return SENSITIVE_KEYS.contains(normalized)
				|| normalized.contains("apikey") || normalized.contains("secret")
				|| normalized.contains("password") || normalized.contains("token");
	}
}
