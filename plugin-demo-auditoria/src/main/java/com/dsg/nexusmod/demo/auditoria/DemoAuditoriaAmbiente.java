package com.dsg.nexusmod.demo.auditoria;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import com.dsg.nexusmod.json.JsonObject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginSession;
import com.dsg.nexusmod.telemetry.AuditRecord;
import com.dsg.nexusmod.telemetry.Outcome;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.telemetry.TelemetryPort;

final class DemoAuditoriaAmbiente {

	static final String PLUGIN_ID = "demo-auditoria";
	static final String CATEGORIA_AUDITORIA = "DEMO_AUDITORIA";
	private static final String CHAVE_SESSAO = "demo-auditoria.ambiente";
	private static final int MAX_REGISTROS_MEMORIA = 200;

	private final TelemetryPort telemetry;
	private final Path arquivoAuditoria;
	private final List<AuditRecord> registros = new CopyOnWriteArrayList<>();
	private final AtomicLong registrosRecebidos = new AtomicLong();
	private final AtomicLong lotesRecebidos = new AtomicLong();
	private final AtomicLong falhasGravacao = new AtomicLong();
	private final Object lock = new Object();

	private DemoAuditoriaAmbiente(PluginServices services) {
		this.telemetry = services.telemetry();
		this.arquivoAuditoria = services.environment().getAppHome().resolve("logs")
				.resolve("demo-auditoria.jsonl");
	}

	static DemoAuditoriaAmbiente obter(PluginServices services) {
		PluginSession session = services.scope().session();
		synchronized (session) {
			return session.get(CHAVE_SESSAO, DemoAuditoriaAmbiente.class).orElseGet(() -> {
				DemoAuditoriaAmbiente ambiente = new DemoAuditoriaAmbiente(services);
				session.put(CHAVE_SESSAO, ambiente);
				return ambiente;
			});
		}
	}

	void registrarLote(List<AuditRecord> lote) {
		synchronized (lock) {
			lotesRecebidos.incrementAndGet();
			StringBuilder linhas = new StringBuilder();
			for (AuditRecord record : lote) {
				registrosRecebidos.incrementAndGet();
				registros.add(record);
				linhas.append(jsonLine(record)).append('\n');
			}
			while (registros.size() > MAX_REGISTROS_MEMORIA) {
				registros.remove(0);
			}
			try {
				Files.createDirectories(arquivoAuditoria.getParent());
				Files.writeString(arquivoAuditoria, linhas.toString(), StandardCharsets.UTF_8,
						StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			} catch (IOException e) {
				falhasGravacao.incrementAndGet();
			}
		}
	}

	void registrarFalhaGravacao() {
		falhasGravacao.incrementAndGet();
	}

	void emitirAuditoria(String acao, Outcome outcome, Severity severity, String mensagem, boolean comMetadados) {
		JsonObject.Builder metadata = JsonObject.builder().put("origem", "tela-demo");
		if (comMetadados) {
			metadata.put("usuario", "demo")
					.put("password", "segredo123")
					.put("destino", "https://usuario:senha@exemplo.com/api?token=abc");
		}
		telemetry.audit(new AuditRecord(System.currentTimeMillis(), "", "plugin", PLUGIN_ID, CATEGORIA_AUDITORIA,
				acao, "", "", outcome, severity, "", "", mensagem, metadata.build(),
				AuditRecord.CURRENT_SCHEMA_VERSION));
	}

	Path arquivoAuditoria() {
		return arquivoAuditoria;
	}

	List<AuditRecord> registros() {
		return List.copyOf(registros);
	}

	long registrosRecebidos() {
		return registrosRecebidos.get();
	}

	long lotesRecebidos() {
		return lotesRecebidos.get();
	}

	long falhasGravacao() {
		return falhasGravacao.get();
	}

	private static String jsonLine(AuditRecord record) {
		return "{\"timestamp\":" + record.timestampEpochMs()
				+ ",\"timestampIso\":" + quote(Instant.ofEpochMilli(record.timestampEpochMs()).toString())
				+ ",\"sessionId\":" + quote(record.sessionId())
				+ ",\"actorType\":" + quote(record.actorType())
				+ ",\"actorId\":" + quote(record.actorId())
				+ ",\"category\":" + quote(record.category())
				+ ",\"action\":" + quote(record.action())
				+ ",\"targetType\":" + quote(record.targetType())
				+ ",\"targetId\":" + quote(record.targetId())
				+ ",\"outcome\":" + quote(record.outcome().name())
				+ ",\"severity\":" + quote(record.severity().name())
				+ ",\"correlationId\":" + quote(record.correlationId())
				+ ",\"appVersion\":" + quote(record.appVersion())
				+ ",\"message\":" + quote(record.message())
				+ ",\"metadata\":" + json(record.metadata().toJavaObject()) + '}';
	}

	private static String json(Object value) {
		if (value == null) {
			return "null";
		}
		if (value instanceof String text) {
			return quote(text);
		}
		if (value instanceof Number || value instanceof Boolean) {
			return value.toString();
		}
		if (value instanceof Map<?, ?> map) {
			StringBuilder sb = new StringBuilder("{");
			boolean first = true;
			for (Map.Entry<?, ?> entry : map.entrySet()) {
				if (!first) {
					sb.append(',');
				}
				first = false;
				sb.append(quote(String.valueOf(entry.getKey()))).append(':').append(json(entry.getValue()));
			}
			return sb.append('}').toString();
		}
		if (value instanceof Iterable<?> iterable) {
			StringBuilder sb = new StringBuilder("[");
			boolean first = true;
			for (Object item : iterable) {
				if (!first) {
					sb.append(',');
				}
				first = false;
				sb.append(json(item));
			}
			return sb.append(']').toString();
		}
		return quote(String.valueOf(value));
	}

	private static String quote(String value) {
		if (value == null) {
			return "null";
		}
		StringBuilder sb = new StringBuilder(value.length() + 2).append('"');
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			switch (c) {
			case '"' -> sb.append("\\\"");
			case '\\' -> sb.append("\\\\");
			case '\n' -> sb.append("\\n");
			case '\r' -> sb.append("\\r");
			case '\t' -> sb.append("\\t");
			default -> {
				if (c < 0x20) {
					sb.append(String.format("\\u%04x", (int) c));
				} else {
					sb.append(c);
				}
			}
			}
		}
		return sb.append('"').toString();
	}
}
