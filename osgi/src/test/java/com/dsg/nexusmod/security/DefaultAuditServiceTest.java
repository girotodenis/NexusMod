package com.dsg.nexusmod.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DefaultAuditServiceTest {

	private static final String SECRET = "sk-auditoria-secreta-999";

	@Test
	void gravaRedigidoPersisteEConsulta(@TempDir Path tempDir) throws Exception {
		Path file = tempDir.resolve("audit").resolve("ai-audit.jsonl");
		SecretRedactor redactor = new SecretRedactor();
		DefaultAuditService service = new DefaultAuditService(file, SecurityLimits.defaults(), redactor);
		service.registerSecret(SECRET);

		service.record(AuditEvent.builder(Instant.parse("2026-12-16T01:00:00Z"), "build_plugin")
				.outcome(AuditEvent.SUCCESS)
				.success(true)
				.tool("build_plugin")
				.conversationId("conv-1")
				.pluginId("plugin-a")
				.version("1.0.0")
				.promptSummary("crie com " + SECRET)
				.arguments(Map.of("pluginId", "plugin-a", "apiKey", SECRET, "content", "usa " + SECRET))
				.result("saida com " + SECRET)
				.durationMs(42)
				.build());

		List<AuditEvent> events = service.recent(10);
		assertEquals(1, events.size());
		AuditEvent event = events.get(0);
		assertEquals("build_plugin", event.operation());
		assertTrue(event.success());
		assertEquals("plugin-a", event.pluginId());
		assertEquals("1.0.0", event.version());
		assertEquals(42, event.durationMs());
		assertFalse(String.valueOf(event).contains(SECRET));
		assertEquals("***", event.arguments().get("apiKey"));
		String raw = Files.readString(file);
		assertFalse(raw.contains(SECRET));
		assertTrue(raw.contains("build_plugin"));

		DefaultAuditService reloaded = new DefaultAuditService(file, SecurityLimits.defaults(), redactor);
		assertEquals(1, reloaded.recent(10).size());
		assertEquals("plugin-a", reloaded.recent(10).get(0).pluginId());
	}

	@Test
	void aplicaRetencaoELimiteDeTamanho(@TempDir Path tempDir) throws Exception {
		SecurityLimits limits = SecurityLimits.defaults().toBuilder()
				.maxAuditEntries(3)
				.maxAuditEntryChars(220)
				.maxAuditResultChars(10_000)
				.maxAuditArgumentChars(10_000)
				.build();
		Path file = tempDir.resolve("ai-audit.jsonl");
		DefaultAuditService service = new DefaultAuditService(file, limits, new SecretRedactor());
		for (int i = 0; i < 5; i++) {
			service.record(AuditEvent.builder("op-" + i)
					.outcome(AuditEvent.SUCCESS)
					.success(true)
					.result("resultado muito longo ".repeat(50))
					.arguments(Map.of("content", "argumento gigante ".repeat(50)))
					.build());
		}

		List<AuditEvent> events = service.recent(10);
		assertEquals(3, events.size());
		assertEquals("op-2", events.get(0).operation());
		assertEquals("op-4", events.get(2).operation());
		List<String> lines = Files.readAllLines(file);
		assertEquals(3, lines.size());
		for (String line : lines) {
			assertTrue(line.length() <= 220, "Linha excedeu limite: " + line.length());
		}
	}

	@Test
	void consultaLimitaResultadosEOrdenaCronologicamente(@TempDir Path tempDir) {
		DefaultAuditService service = new DefaultAuditService(tempDir.resolve("ai-audit.jsonl"),
				SecurityLimits.defaults(), new SecretRedactor());
		for (int i = 0; i < 4; i++) {
			service.record(AuditEvent.builder("op-" + i).outcome(AuditEvent.SUCCESS).success(true).build());
		}
		List<AuditEvent> lastTwo = service.recent(2);
		assertEquals(2, lastTwo.size());
		assertEquals("op-2", lastTwo.get(0).operation());
		assertEquals("op-3", lastTwo.get(1).operation());
		assertTrue(service.recent(0).isEmpty());
	}

	@Test
	void falhaDeEscritaNaoDerrubaEConsultaSegueEmMemoria(@TempDir Path tempDir) {
		DefaultAuditService service = new DefaultAuditService(tempDir, SecurityLimits.defaults(),
				new SecretRedactor());
		service.record(AuditEvent.builder("install_plugin")
				.outcome(AuditEvent.FAILURE)
				.success(false)
				.pluginId("plugin-x")
				.version("2.0.0")
				.result("START_FAILED rollbackAttempted=true rollbackSucceeded=true")
				.build());

		List<AuditEvent> events = service.recent(10);
		assertEquals(1, events.size());
		assertFalse(events.get(0).success());
		assertTrue(events.get(0).result().contains("rollbackAttempted=true"));
		assertTrue(events.get(0).result().contains("rollbackSucceeded=true"));
	}
}
