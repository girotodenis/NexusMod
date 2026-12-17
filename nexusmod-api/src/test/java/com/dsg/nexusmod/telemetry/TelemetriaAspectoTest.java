package com.dsg.nexusmod.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.json.JsonObject;

class TelemetriaAspectoTest {

	record Produto(Long id, String nome, BigDecimal preco) {
	}

	interface Catalogo {
		Produto salvar(Produto produto);

		void excluir(Long id);

		String falhar(String motivo);

		String semAnotacao(String texto);
	}

	static final class CatalogoImpl implements Catalogo {
		@Override
		@Telemetria(value = "produto", operacao = "salvar")
		@Auditoria(value = "salvarProduto", categoria = "CATALOGO")
		public Produto salvar(@AuditoriaInput("produto") Produto produto) {
			return new Produto(7L, produto.nome(), produto.preco());
		}

		@Override
		@Telemetria("produto")
		@Auditoria(value = "excluirProduto", alvoTipo = "produto")
		public void excluir(@AuditoriaInput("id") Long id) {
		}

		@Override
		@Telemetria("produto")
		@Auditoria("falharProduto")
		public String falhar(@AuditoriaInput("motivo") String motivo) {
			throw new IllegalStateException("falhou: " + motivo);
		}

		@Override
		public String semAnotacao(String texto) {
			return texto + "!";
		}
	}

	@Test
	void medeEAuditaSucessoUsandoEntradaEResultado() {
		FakePort port = new FakePort();
		Catalogo catalogo = TelemetriaAspecto.envolver(Catalogo.class, new CatalogoImpl(), port, "CATALOGO");

		Produto salvo = catalogo.salvar(new Produto(null, "Caneta", new BigDecimal("1.50")));
		assertEquals(7L, salvo.id());

		AuditRecord record = port.audits.get(0);
		assertEquals("CATALOGO", record.category());
		assertEquals("salvarProduto", record.action());
		assertEquals("produto", record.targetType());
		assertEquals("7", record.targetId());
		assertEquals(Outcome.SUCCESS, record.outcome());
		assertEquals(Severity.INFO, record.severity());

		JsonObject entrada = record.metadata().getObject("produto").orElseThrow();
		assertEquals("Caneta", entrada.getString("nome").orElseThrow());
		JsonObject resultado = record.metadata().getObject(TelemetriaAspecto.METADATA_RESULTADO).orElseThrow();
		assertEquals("7", resultado.getNumber("id").orElseThrow().toString());
		assertEquals("Caneta", resultado.getString("nome").orElseThrow());

		assertEquals(1, port.getCounter("produto.operacoes",
				Map.of("operation", "salvar", "result", "success")).value);
		assertEquals(0, port.getCounter("produto.operacoes",
				Map.of("operation", "salvar", "result", "failure")).value);
		assertEquals(1, port.getTimer("produto.operacao", Map.of("operation", "salvar")).count);
	}

	@Test
	void auditaFalhaEContaErroSemEngolirExcecao() {
		FakePort port = new FakePort();
		Catalogo catalogo = TelemetriaAspecto.envolver(Catalogo.class, new CatalogoImpl(), port, "CATALOGO");

		IllegalStateException erro = assertThrows(IllegalStateException.class, () -> catalogo.falhar("teste"));
		assertEquals("falhou: teste", erro.getMessage());

		AuditRecord record = port.audits.get(0);
		assertEquals("CATALOGO", record.category());
		assertEquals("falharProduto", record.action());
		assertEquals(Outcome.FAILURE, record.outcome());
		assertEquals(Severity.ERROR, record.severity());
		assertEquals("teste", record.metadata().getString("motivo").orElseThrow());
		assertEquals("IllegalStateException", record.metadata().getString("erroTipo").orElseThrow());
		assertEquals("falhou: teste", record.metadata().getString("erroMensagem").orElseThrow());
		assertEquals(1, port.getCounter("produto.operacoes",
				Map.of("operation", "falhar", "result", "failure")).value);
		assertEquals(1, port.getTimer("produto.operacao", Map.of("operation", "falhar")).count);
	}

	@Test
	void usaNomeDoMetodoComoOperacaoEIdDoInputEmMetodoVoid() {
		FakePort port = new FakePort();
		Catalogo catalogo = TelemetriaAspecto.envolver(Catalogo.class, new CatalogoImpl(), port, "CATALOGO");

		catalogo.excluir(42L);

		AuditRecord record = port.audits.get(0);
		assertEquals("excluirProduto", record.action());
		assertEquals("produto", record.targetType());
		assertEquals("42", record.targetId());
		assertEquals("42", record.metadata().getNumber("id").orElseThrow().toString());
		assertEquals(1, port.getTimer("produto.operacao", Map.of("operation", "excluir")).count);
	}

	@Test
	void delegaMetodosSemAnotacaoEMetodosDeObject() {
		FakePort port = new FakePort();
		Catalogo catalogo = TelemetriaAspecto.envolver(Catalogo.class, new CatalogoImpl(), port, "CATALOGO");

		assertEquals("abc!", catalogo.semAnotacao("abc"));
		assertTrue(port.audits.isEmpty());
		assertTrue(port.counters.isEmpty());
		assertTrue(catalogo.equals(catalogo));
		assertFalse(catalogo.equals(new Object()));
		assertNotNull(catalogo.hashCode());
		assertTrue(catalogo.toString().contains("TelemetriaProxy"));
	}

	@Test
	void validaContratoEAceitaPortaNoop() {
		FakePort port = new FakePort();
		assertThrows(IllegalArgumentException.class, () -> TelemetriaAspecto.envolver(String.class, "x", port));
		Catalogo comNoop = TelemetriaAspecto.envolver(Catalogo.class, new CatalogoImpl(), TelemetryPort.noop());
		Produto salvo = comNoop.salvar(new Produto(null, "Lápis", BigDecimal.ONE));
		assertEquals(7L, salvo.id());
		assertTrue(port.audits.isEmpty());
	}

	private static final class FakePort implements TelemetryPort {
		private final List<AuditRecord> audits = new ArrayList<>();
		private final Map<String, FakeCounter> counters = new LinkedHashMap<>();
		private final Map<String, FakeTimer> timers = new LinkedHashMap<>();

		@Override
		public void audit(AuditRecord record) {
			audits.add(record);
		}

		@Override
		public Counter counter(String name, Map<String, String> tags) {
			return counters.computeIfAbsent(key(name, tags), k -> new FakeCounter());
		}

		@Override
		public Gauge gauge(String name, Supplier<Number> supplier, Map<String, String> tags) {
			return Gauge.noop();
		}

		@Override
		public Timer timer(String name, Map<String, String> tags) {
			return timers.computeIfAbsent(key(name, tags), k -> new FakeTimer());
		}

		FakeCounter getCounter(String name, Map<String, String> tags) {
			return counters.getOrDefault(key(name, tags), new FakeCounter());
		}

		FakeTimer getTimer(String name, Map<String, String> tags) {
			return timers.getOrDefault(key(name, tags), new FakeTimer());
		}

		private static String key(String name, Map<String, String> tags) {
			return name + "|" + new TreeMap<>(tags == null ? Map.of() : tags);
		}
	}

	private static final class FakeCounter implements Counter {
		private double value;

		@Override
		public void increment() {
			value++;
		}

		@Override
		public void add(double delta) {
			if (Double.isFinite(delta) && delta >= 0) {
				value += delta;
			}
		}
	}

	private static final class FakeTimer implements Timer {
		private long count;

		@Override
		public void record(Duration duration) {
			if (duration != null && !duration.isNegative()) {
				count++;
			}
		}
	}
}
