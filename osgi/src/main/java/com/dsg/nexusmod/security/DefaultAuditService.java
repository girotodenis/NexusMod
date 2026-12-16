package com.dsg.nexusmod.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Auditoria estruturada em arquivo JSONL redigido, com retenção por número de
 * eventos e limite de tamanho por registro. Erros de I/O são tolerados e nunca
 * derrubam a aplicação.
 */
public final class DefaultAuditService implements AuditService {

	private static final Logger log = LoggerFactory.getLogger(DefaultAuditService.class);

	private final Path file;
	private final SecurityLimits limits;
	private final SecretRedactor redactor;
	private final Deque<AuditEvent> events = new ArrayDeque<>();
	private final Deque<String> lines = new ArrayDeque<>();

	public DefaultAuditService(Path file, SecurityLimits limits, SecretRedactor redactor) {
		this.file = file == null ? null : file.toAbsolutePath().normalize();
		this.limits = limits == null ? SecurityLimits.defaults() : limits;
		this.redactor = redactor == null ? new SecretRedactor() : redactor;
		loadExisting();
	}

	public static DefaultAuditService forAppHome(Path appHome, SecurityLimits limits, SecretRedactor redactor) {
		Path dir = appHome.toAbsolutePath().normalize().resolve("audit");
		return new DefaultAuditService(dir.resolve("ai-audit.jsonl"), limits, redactor);
	}

	private void loadExisting() {
		if (file == null || !Files.isRegularFile(file)) {
			return;
		}
		try {
			List<String> all = Files.readAllLines(file, StandardCharsets.UTF_8);
			int from = Math.max(0, all.size() - limits.maxAuditEntries());
			for (int i = from; i < all.size(); i++) {
				String line = all.get(i);
				if (line.isBlank()) {
					continue;
				}
				try {
					AuditEvent event = fromMap(SimpleJson.parse(line));
					events.addLast(event);
					lines.addLast(line);
				} catch (RuntimeException ex) {
					log.warn("Linha de auditoria ignorada por formato inválido");
				}
			}
		} catch (IOException | RuntimeException ex) {
			log.warn("Não foi possível carregar a auditoria existente: {}", ex.getClass().getSimpleName());
		}
	}

	@Override
	public synchronized void record(AuditEvent event) {
		if (event == null) {
			return;
		}
		try {
			AuditEvent clean = sanitize(event);
			Fitted fitted = fitLine(clean);
			String line = fitted.line();
			events.addLast(fitted.event());
			lines.addLast(line);
			boolean compact = false;
			while (events.size() > limits.maxAuditEntries()) {
				events.removeFirst();
				lines.removeFirst();
				compact = true;
			}
			persist(line, compact);
		} catch (RuntimeException ex) {
			log.warn("Evento de auditoria descartado por erro inesperado: {}", ex.getClass().getSimpleName());
		}
	}

	private void persist(String line, boolean compact) {
		if (file == null) {
			return;
		}
		try {
			Path parent = file.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			if (compact) {
				rewrite();
			} else {
				Files.writeString(file, line + "\n", StandardCharsets.UTF_8,
						StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			}
		} catch (IOException | RuntimeException ex) {
			log.warn("Falha ao gravar auditoria em {}: {}", file, ex.getClass().getSimpleName());
		}
	}

	private void rewrite() throws IOException {
		StringBuilder builder = new StringBuilder();
		int count = 0;
		int max = limits.maxAuditEntries();
		int skip = Math.max(0, lines.size() - max);
		for (String line : lines) {
			if (count++ < skip) {
				continue;
			}
			builder.append(line).append('\n');
		}
		Path temp = Files.createTempFile(file.getParent(), ".audit-", ".tmp");
		try {
			Files.writeString(temp, builder.toString(), StandardCharsets.UTF_8,
					StandardOpenOption.TRUNCATE_EXISTING);
			try {
				Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException ex) {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	@Override
	public synchronized List<AuditEvent> recent(int limit) {
		if (limit <= 0) {
			return List.of();
		}
		List<AuditEvent> snapshot = new ArrayList<>(events);
		int from = Math.max(0, snapshot.size() - limit);
		return List.copyOf(snapshot.subList(from, snapshot.size()));
	}

	@Override
	public void registerSecret(String secret) {
		redactor.registerSecret(secret);
	}

	public Path file() {
		return file;
	}

	public SecretRedactor redactor() {
		return redactor;
	}

	private AuditEvent sanitize(AuditEvent event) {
		Map<String, Object> arguments = redactor.redactArguments(event.arguments());
		Map<String, Object> limitedArguments = new LinkedHashMap<>();
		int maxArg = limits.maxAuditArgumentChars();
		for (Map.Entry<String, Object> entry : arguments.entrySet()) {
			limitedArguments.put(entry.getKey(), truncateValue(entry.getValue(), maxArg));
		}
		return new AuditEvent(
				event.timestamp(),
				truncate(redactor.redact(event.operation()), 200),
				truncate(redactor.redact(event.outcome()), 64),
				event.success(),
				truncate(redactor.redact(event.tool()), 120),
				truncate(redactor.redact(event.conversationId()), 120),
				truncate(redactor.redact(event.pluginId()), 120),
				truncate(redactor.redact(event.version()), 64),
				truncate(redactor.redact(event.promptSummary()), limits.maxAuditPromptChars()),
				limitedArguments,
				truncate(redactor.redact(event.result()), limits.maxAuditResultChars()),
				truncate(redactor.redact(event.error()), limits.maxAuditResultChars()),
				event.durationMs());
	}

	private Fitted fitLine(AuditEvent event) {
		int max = limits.maxAuditEntryChars();
		AuditEvent current = event;
		String line = SimpleJson.stringify(toMap(current));
		int guard = 0;
		while (line.length() > max && guard++ < 40) {
			int excess = line.length() - max;
			if (!current.result().isEmpty()) {
				int newLength = Math.max(0, current.result().length() - excess - 32);
				current = withResult(current, truncate(current.result(), newLength), current.error());
			} else if (!current.error().isEmpty()) {
				int newLength = Math.max(0, current.error().length() - excess - 32);
				current = withResult(current, current.result(), truncate(current.error(), newLength));
			} else if (!current.promptSummary().isEmpty()) {
				int newLength = Math.max(0, current.promptSummary().length() - excess - 32);
				current = new AuditEvent(current.timestamp(), current.operation(), current.outcome(),
						current.success(), current.tool(), current.conversationId(), current.pluginId(),
						current.version(), truncate(current.promptSummary(), newLength), current.arguments(),
						current.result(), current.error(), current.durationMs());
			} else if (!current.arguments().isEmpty()) {
				current = new AuditEvent(current.timestamp(), current.operation(), current.outcome(),
						current.success(), current.tool(), current.conversationId(), current.pluginId(),
						current.version(), current.promptSummary(), Map.of(), current.result(),
						current.error(), current.durationMs());
			} else {
				current = new AuditEvent(current.timestamp(), truncate(current.operation(), 32),
						truncate(current.outcome(), 16), current.success(), truncate(current.tool(), 32),
						truncate(current.conversationId(), 16), truncate(current.pluginId(), 16),
						truncate(current.version(), 16), "", Map.of(), truncate(current.result(), 32),
						truncate(current.error(), 32), current.durationMs());
				String minimal = SimpleJson.stringify(toMap(current));
				if (minimal.length() <= max) {
					return new Fitted(minimal, current);
				}
				return new Fitted(minimal.substring(0, Math.max(0, max)), current);
			}
			line = SimpleJson.stringify(toMap(current));
		}
		return new Fitted(line, current);
	}

	private record Fitted(String line, AuditEvent event) {
	}

	private static AuditEvent withResult(AuditEvent event, String result, String error) {
		return new AuditEvent(event.timestamp(), event.operation(), event.outcome(), event.success(),
				event.tool(), event.conversationId(), event.pluginId(), event.version(), event.promptSummary(),
				event.arguments(), result, error, event.durationMs());
	}

	private static Object truncateValue(Object value, int max) {
		if (value == null) {
			return null;
		}
		if (value instanceof String string) {
			return truncate(string, max);
		}
		if (value instanceof Map<?, ?> map) {
			Map<String, Object> result = new LinkedHashMap<>();
			for (Map.Entry<?, ?> entry : map.entrySet()) {
				result.put(String.valueOf(entry.getKey()), truncateValue(entry.getValue(), max));
			}
			return result;
		}
		if (value instanceof List<?> list) {
			List<Object> result = new ArrayList<>();
			for (Object item : list) {
				result.add(truncateValue(item, max));
			}
			return result;
		}
		return value;
	}

	private static String truncate(String text, int max) {
		if (text == null) {
			return "";
		}
		if (max <= 0) {
			return "";
		}
		return text.length() <= max ? text : text.substring(0, max);
	}

	private static Map<String, Object> toMap(AuditEvent event) {
		Map<String, Object> map = new LinkedHashMap<>();
		map.put("timestamp", event.timestamp().toString());
		map.put("operation", event.operation());
		map.put("outcome", event.outcome());
		map.put("success", event.success());
		map.put("tool", event.tool());
		map.put("conversationId", event.conversationId());
		map.put("pluginId", event.pluginId());
		map.put("version", event.version());
		map.put("promptSummary", event.promptSummary());
		map.put("arguments", event.arguments());
		map.put("result", event.result());
		map.put("error", event.error());
		map.put("durationMs", event.durationMs());
		return map;
	}

	private static AuditEvent fromMap(Object parsed) {
		if (!(parsed instanceof Map<?, ?> map)) {
			throw new IllegalArgumentException("Evento inválido");
		}
		Map<String, Object> arguments = new LinkedHashMap<>();
		if (map.get("arguments") instanceof Map<?, ?> args) {
			for (Map.Entry<?, ?> entry : args.entrySet()) {
				arguments.put(String.valueOf(entry.getKey()), entry.getValue());
			}
		}
		Instant timestamp;
		try {
			timestamp = Instant.parse(stringValue(map.get("timestamp")));
		} catch (RuntimeException ex) {
			timestamp = Instant.EPOCH;
		}
		return new AuditEvent(
				timestamp,
				stringValue(map.get("operation")),
				stringValue(map.get("outcome")),
				Boolean.TRUE.equals(map.get("success")),
				stringValue(map.get("tool")),
				stringValue(map.get("conversationId")),
				stringValue(map.get("pluginId")),
				stringValue(map.get("version")),
				stringValue(map.get("promptSummary")),
				arguments,
				stringValue(map.get("result")),
				stringValue(map.get("error")),
				map.get("durationMs") instanceof Number number ? number.longValue() : 0L);
	}

	private static String stringValue(Object value) {
		return value == null ? "" : String.valueOf(value);
	}
}
