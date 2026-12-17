package com.dsg.nexusmod.demo.telemetria;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.dsg.nexusmod.telemetry.AuditRecord;
import com.dsg.nexusmod.telemetry.MetricsSnapshot;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.telemetry.TelemetryExporter;
import com.dsg.nexusmod.telemetry.TelemetryKind;
import com.dsg.nexusmod.telemetry.TelemetrySubscription;

final class ColetorTelemetria implements TelemetryExporter {

	private final DemoTelemetriaAmbiente ambiente;
	private final Path arquivo;
	private final Object lock = new Object();

	ColetorTelemetria(DemoTelemetriaAmbiente ambiente) {
		this.ambiente = ambiente;
		this.arquivo = ambiente.arquivoExportacao();
	}

	@Override
	public TelemetrySubscription subscription() {
		return new TelemetrySubscription(Set.of(TelemetryKind.METRICS, TelemetryKind.AUDIT), Set.of(), null,
				Severity.INFO, 50, 500);
	}

	@Override
	public void onAudit(List<AuditRecord> batch) {
		if (batch == null || batch.isEmpty()) {
			return;
		}
		try {
			ambiente.registrarLoteAuditoria(batch);
			StringBuilder texto = new StringBuilder();
			for (AuditRecord record : batch) {
				texto.append("AUDIT ").append(Instant.ofEpochMilli(record.timestampEpochMs()))
						.append(" ator=").append(record.actorType()).append(':').append(record.actorId())
						.append(" categoria=").append(record.category())
						.append(" acao=").append(record.action())
						.append(" desfecho=").append(record.outcome())
						.append(" severidade=").append(record.severity())
						.append(" correlacao=").append(record.correlationId())
						.append(" mensagem=").append(record.message())
						.append(" metadados=").append(record.metadata().toJavaObject())
						.append('\n');
			}
			anexar(texto.toString());
		} catch (Throwable t) {
			ambiente.registrarFalhaExportacao();
		}
	}

	@Override
	public void onMetrics(MetricsSnapshot snapshot) {
		if (snapshot == null) {
			return;
		}
		try {
			ambiente.registrarSnapshot(snapshot);
			String texto = "SNAPSHOT seq=" + snapshot.sequence()
					+ " ts=" + Instant.ofEpochMilli(snapshot.timestampEpochMs())
					+ " heapUsedMB=" + mb(snapshot.jvm().heapUsedBytes())
					+ " heapMaxMB=" + mb(snapshot.jvm().heapMaxBytes())
					+ " threads=" + snapshot.jvm().threadsActive()
					+ " cpu=" + String.format(java.util.Locale.ROOT, "%.3f", snapshot.process().processCpuLoad())
					+ " plugins=" + snapshot.plugins().size()
					+ " counters=" + snapshot.counters().size()
					+ " timers=" + snapshot.timers().size()
					+ " gauges=" + snapshot.gauges().size()
					+ " pluginsNomes=" + pluginIds(snapshot) + '\n';
			anexar(texto);
		} catch (Throwable t) {
			ambiente.registrarFalhaExportacao();
		}
	}

	@Override
	public void flush() {
		// Cada lote é gravado imediatamente; não há buffer pendente.
	}

	@Override
	public void close() {
		try {
			anexar("EXPORTADOR encerrado em " + Instant.now() + '\n');
		} catch (Throwable t) {
			ambiente.registrarFalhaExportacao();
		}
	}

	private void anexar(String texto) {
		synchronized (lock) {
			try {
				Files.createDirectories(arquivo.getParent());
				Files.writeString(arquivo, texto, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
						StandardOpenOption.APPEND);
			} catch (IOException e) {
				ambiente.registrarFalhaExportacao();
			}
		}
	}

	private static String pluginIds(MetricsSnapshot snapshot) {
		Optional<String> ids = snapshot.plugins().stream().map(p -> p.pluginId()).reduce((a, b) -> a + "," + b);
		return ids.orElse("");
	}

	private static String mb(long bytes) {
		return formatted(bytes / (1024.0 * 1024.0));
	}

	private static String formatted(double value) {
		return String.format(java.util.Locale.ROOT, "%.1f", value);
	}
}
