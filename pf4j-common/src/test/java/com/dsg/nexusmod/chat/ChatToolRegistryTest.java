package com.dsg.nexusmod.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class ChatToolRegistryTest {

	private static final ToolSchema ECHO_SCHEMA = ToolSchema.of(
			new ToolSchema.ToolParameter("texto", "string", "Texto a ecoar", true));

	@FunctionalInterface
	private interface ToolBody {
		ToolResult run(ToolExecutionContext context, ToolCall call);
	}

	private static final class FakeTool implements ChatTool {

		private final String name;
		private final ToolSchema schema;
		private final ToolBody body;
		private final Duration timeout;
		private final boolean requiresApproval;

		FakeTool(String name, ToolSchema schema, ToolBody body) {
			this(name, schema, body, Duration.ofSeconds(5), false);
		}

		FakeTool(String name, ToolSchema schema, ToolBody body, Duration timeout, boolean requiresApproval) {
			this.name = name;
			this.schema = schema;
			this.body = body;
			this.timeout = timeout;
			this.requiresApproval = requiresApproval;
		}

		@Override
		public String name() {
			return name;
		}

		@Override
		public String description() {
			return "Descrição de " + name;
		}

		@Override
		public ToolSchema schema() {
			return schema;
		}

		@Override
		public Duration timeout() {
			return timeout;
		}

		@Override
		public boolean requiresApproval() {
			return requiresApproval;
		}

		@Override
		public ToolResult execute(ToolExecutionContext context, ToolCall call) {
			return body.run(context, call);
		}
	}

	@Test
	void registraBuscaPorNomeERejeitaDuplicidade() {
		ChatToolRegistry registry = new ChatToolRegistry();
		ChatTool echo = new FakeTool("echo", ECHO_SCHEMA,
				(context, call) -> ToolResult.success(call, "ok"));

		registry.register(echo);

		assertEquals(1, registry.size());
		assertTrue(registry.find("echo").isPresent());
		assertFalse(registry.find("outro").isPresent());
		assertEquals("echo", registry.specs().get(0).name());
		assertEquals("Descrição de echo", registry.specs().get(0).description());
		assertEquals(1, registry.specs().get(0).schema().parameters().size());

		IllegalArgumentException duplicate = assertThrows(IllegalArgumentException.class,
				() -> registry.register(new FakeTool("echo", ToolSchema.empty(),
						(context, call) -> ToolResult.success(call, "outro"))));
		assertTrue(duplicate.getMessage().contains("echo"));
		assertEquals(1, registry.size());

		assertThrows(IllegalArgumentException.class,
				() -> registry.register(new FakeTool("nome inválido!", ToolSchema.empty(),
						(context, call) -> ToolResult.success(call, "x"))));
		assertFalse(registry.unregister("inexistente"));
		assertTrue(registry.unregister("echo"));
		assertTrue(registry.find("echo").isEmpty());
	}

	@Test
	void executaFerramentaForaDaThreadChamadoraComArgumentosEContexto() {
		ChatToolRegistry registry = new ChatToolRegistry();
		AtomicReference<String> threadName = new AtomicReference<>();
		AtomicReference<String> conversationId = new AtomicReference<>();
		AtomicReference<Object> receivedText = new AtomicReference<>();
		registry.register(new FakeTool("echo", ECHO_SCHEMA, (context, call) -> {
			threadName.set(Thread.currentThread().getName());
			conversationId.set(context.conversationId());
			receivedText.set(call.arguments().get("texto"));
			return ToolResult.success(call, "eco:" + call.arguments().get("texto"));
		}));

		ToolCall call = ToolCall.of("echo", Map.of("texto", "oi"));
		ToolResult result = registry.execute(call, ToolExecutionContext.of("conv-1"));

		assertTrue(result.isSuccess());
		assertEquals(ToolResultStatus.SUCCESS, result.status());
		assertEquals(call.id(), result.toolCallId());
		assertEquals("echo", result.toolName());
		assertEquals("eco:oi", result.output());
		assertEquals("", result.errorMessage());
		assertFalse(result.truncated());
		assertTrue(result.durationMs() >= 0);
		assertNotNull(threadName.get());
		assertNotEquals(Thread.currentThread().getName(), threadName.get());
		assertEquals("conv-1", conversationId.get());
		assertEquals("oi", receivedText.get());
	}

	@Test
	void argumentoInvalidoRetornaErroEstruturadoSemExecutar() {
		ChatToolRegistry registry = new ChatToolRegistry();
		AtomicInteger executions = new AtomicInteger();
		registry.register(new FakeTool("echo", ECHO_SCHEMA, (context, call) -> {
			executions.incrementAndGet();
			return ToolResult.success(call, "ok");
		}));

		ToolResult missing = registry.execute(ToolCall.of("echo", Map.of()),
				ToolExecutionContext.of("c"));
		assertEquals(ToolResultStatus.ERROR, missing.status());
		assertEquals(ToolErrorCode.INVALID_ARGUMENTS, missing.errorCode());
		assertTrue(missing.errorMessage().contains("texto"));

		ToolResult wrongType = registry.execute(ToolCall.of("echo", Map.of("texto", 42)),
				ToolExecutionContext.of("c"));
		assertEquals(ToolErrorCode.INVALID_ARGUMENTS, wrongType.errorCode());
		assertEquals(0, executions.get());
	}

	@Test
	void ferramentaDesconhecidaRetornaToolNotFound() {
		ChatToolRegistry registry = new ChatToolRegistry();
		ToolResult result = registry.execute(ToolCall.of("nao-existe", Map.of()),
				ToolExecutionContext.of("c"));

		assertEquals(ToolResultStatus.ERROR, result.status());
		assertEquals(ToolErrorCode.TOOL_NOT_FOUND, result.errorCode());
		assertTrue(result.errorMessage().contains("nao-existe"));
	}

	@Test
	void excecaoDaFerramentaViraErroEstruturado() {
		ChatToolRegistry registry = new ChatToolRegistry();
		registry.register(new FakeTool("falha", ToolSchema.empty(), (context, call) -> {
			throw new IllegalStateException("boom");
		}));
		registry.register(new FakeTool("ok", ToolSchema.empty(),
				(context, call) -> ToolResult.success(call, "seguindo")));

		ToolResult result = registry.execute(ToolCall.of("falha", Map.of()),
				ToolExecutionContext.of("c"));

		assertEquals(ToolResultStatus.ERROR, result.status());
		assertEquals(ToolErrorCode.TOOL_EXCEPTION, result.errorCode());
		assertTrue(result.errorMessage().contains("boom"));

		ToolResult next = registry.execute(ToolCall.of("ok", Map.of()),
				ToolExecutionContext.of("c"));
		assertTrue(next.isSuccess());
	}

	@Test
	void timeoutDaFerramentaViraErroEstruturado() {
		ChatToolRegistry registry = new ChatToolRegistry();
		registry.register(new FakeTool("lenta", ToolSchema.empty(), (context, call) -> {
			try {
				Thread.sleep(2_000);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			return ToolResult.success(call, "tarde");
		}));

		ToolResult result = registry.execute(ToolCall.of("lenta", Map.of()),
				ToolExecutionContext.of("c"), null, Duration.ofMillis(50));

		assertEquals(ToolResultStatus.TIMEOUT, result.status());
		assertEquals(ToolErrorCode.TIMEOUT, result.errorCode());
		assertFalse(result.isSuccess());
	}

	@Test
	void saidaLongaEhTruncada() {
		ChatToolRegistry registry = new ChatToolRegistry(10);
		registry.register(new FakeTool("grande", ToolSchema.empty(),
				(context, call) -> ToolResult.success(call, "0123456789abcdefghij")));

		ToolResult result = registry.execute(ToolCall.of("grande", Map.of()),
				ToolExecutionContext.of("c"));

		assertTrue(result.isSuccess());
		assertTrue(result.truncated());
		assertEquals("0123456789", result.output());
	}

	@Test
	void cancelamentoAntesEDuranteExecucaoRetornaCancelado() throws Exception {
		ChatToolRegistry registry = new ChatToolRegistry();
		AtomicInteger executions = new AtomicInteger();
		registry.register(new FakeTool("cancela", ToolSchema.empty(), (context, call) -> {
			executions.incrementAndGet();
			try {
				Thread.sleep(2_000);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			return ToolResult.success(call, "tarde");
		}));

		ChatCancellation preCancelled = new ChatCancellation();
		preCancelled.cancel();
		ToolResult before = registry.execute(ToolCall.of("cancela", Map.of()),
				new ToolExecutionContext("c", preCancelled));
		assertEquals(ToolResultStatus.CANCELLED, before.status());
		assertEquals(ToolErrorCode.CANCELLED, before.errorCode());
		assertEquals(0, executions.get());

		ChatCancellation running = new ChatCancellation();
		Thread canceller = new Thread(() -> {
			try {
				Thread.sleep(40);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			running.cancel();
		});
		canceller.start();
		ToolResult during = registry.execute(ToolCall.of("cancela", Map.of()),
				new ToolExecutionContext("c", running));
		canceller.join();

		assertEquals(ToolResultStatus.CANCELLED, during.status());
		assertEquals(ToolErrorCode.CANCELLED, during.errorCode());
	}

	@Test
	void aprovacaoPermitidaExecutaFerramenta() {
		ChatToolRegistry registry = new ChatToolRegistry();
		AtomicInteger executions = new AtomicInteger();
		AtomicReference<ToolApprovalRequest> seenRequest = new AtomicReference<>();
		registry.register(new FakeTool("sensivel", ToolSchema.empty(), (context, call) -> {
			executions.incrementAndGet();
			return ToolResult.success(call, "executado");
		}, Duration.ofSeconds(5), true));

		ToolCall call = ToolCall.of("sensivel", Map.of("x", 1));
		ToolResult result = registry.execute(call, ToolExecutionContext.of("conv"),
				request -> {
					seenRequest.set(request);
					return ToolApprovalDecision.allow();
				});

		assertTrue(result.isSuccess());
		assertEquals("executado", result.output());
		assertEquals(1, executions.get());
		assertNotNull(seenRequest.get());
		assertEquals("conv", seenRequest.get().conversationId());
		assertEquals("sensivel", seenRequest.get().tool().name());
		assertEquals(call, seenRequest.get().call());
	}

	@Test
	void aprovacaoNegadaImpedeExecucao() {
		ChatToolRegistry registry = new ChatToolRegistry();
		AtomicInteger executions = new AtomicInteger();
		registry.register(new FakeTool("sensivel", ToolSchema.empty(), (context, call) -> {
			executions.incrementAndGet();
			return ToolResult.success(call, "executado");
		}, Duration.ofSeconds(5), true));

		ToolResult result = registry.execute(ToolCall.of("sensivel", Map.of()),
				ToolExecutionContext.of("conv"), request -> ToolApprovalDecision.deny("Não autorizado"));

		assertEquals(ToolResultStatus.REJECTED, result.status());
		assertEquals(ToolErrorCode.APPROVAL_DENIED, result.errorCode());
		assertEquals("Não autorizado", result.errorMessage());
		assertEquals(0, executions.get());
	}

	@Test
	void aprovacaoCanceladaImpedeExecucao() {
		ChatToolRegistry registry = new ChatToolRegistry();
		AtomicInteger executions = new AtomicInteger();
		registry.register(new FakeTool("sensivel", ToolSchema.empty(), (context, call) -> {
			executions.incrementAndGet();
			return ToolResult.success(call, "executado");
		}, Duration.ofSeconds(5), true));

		ToolResult result = registry.execute(ToolCall.of("sensivel", Map.of()),
				ToolExecutionContext.of("conv"), request -> ToolApprovalDecision.cancel("Usuário cancelou"));

		assertEquals(ToolResultStatus.CANCELLED, result.status());
		assertEquals(ToolErrorCode.APPROVAL_CANCELLED, result.errorCode());
		assertEquals("Usuário cancelou", result.errorMessage());
		assertEquals(0, executions.get());
	}

	@Test
	void aprovacaoAusenteNegaPorPadrao() {
		ChatToolRegistry registry = new ChatToolRegistry();
		AtomicInteger executions = new AtomicInteger();
		registry.register(new FakeTool("sensivel", ToolSchema.empty(), (context, call) -> {
			executions.incrementAndGet();
			return ToolResult.success(call, "executado");
		}, Duration.ofSeconds(5), true));

		ToolResult result = registry.execute(ToolCall.of("sensivel", Map.of()),
				ToolExecutionContext.of("conv"));

		assertEquals(ToolResultStatus.REJECTED, result.status());
		assertEquals(ToolErrorCode.APPROVAL_DENIED, result.errorCode());
		assertEquals(0, executions.get());
	}

	@Test
	void ferramentaSemAprovacaoNaoConsultaHandler() {
		ChatToolRegistry registry = new ChatToolRegistry();
		registry.register(new FakeTool("simples", ToolSchema.empty(),
				(context, call) -> ToolResult.success(call, "ok")));

		ToolResult result = registry.execute(ToolCall.of("simples", Map.of()),
				ToolExecutionContext.of("conv"), request -> {
					throw new AssertionError("Handler não deveria ser chamado");
				});

		assertTrue(result.isSuccess());
	}

	@Test
	void resultadoNuloViraErroEstruturado() {
		ChatToolRegistry registry = new ChatToolRegistry();
		registry.register(new FakeTool("nulo", ToolSchema.empty(), (context, call) -> null));

		ToolResult result = registry.execute(ToolCall.of("nulo", Map.of()),
				ToolExecutionContext.of("c"));

		assertEquals(ToolResultStatus.ERROR, result.status());
		assertEquals(ToolErrorCode.INVALID_RESULT, result.errorCode());
	}

	@Test
	void schemaRejeitaParametroDuplicadoETipoDesconhecido() {
		assertThrows(IllegalArgumentException.class, () -> ToolSchema.of(
				new ToolSchema.ToolParameter("a", "string"),
				new ToolSchema.ToolParameter("a", "integer")));
		assertThrows(IllegalArgumentException.class,
				() -> new ToolSchema.ToolParameter("a", "date"));
		assertTrue(ToolSchema.of(new ToolSchema.ToolParameter("a", "integer", "", true))
				.validate(Map.of("a", 1L)).isEmpty());
		assertFalse(ToolSchema.of(new ToolSchema.ToolParameter("a", "boolean", "", true))
				.validate(Map.of("a", "sim")).isEmpty());
	}

	@Test
	void validadorAdicionalRejeitaAntesDaAprovacaoEExecucao() {
		ChatToolRegistry registry = new ChatToolRegistry();
		AtomicInteger executions = new AtomicInteger();
		AtomicInteger approvals = new AtomicInteger();
		registry.register(new FakeTool("sensivel", ToolSchema.empty(), (context, call) -> {
			executions.incrementAndGet();
			return ToolResult.success(call, "ok");
		}, Duration.ofSeconds(5), true));
		registry.setCallValidator(call -> List.of("caminho negado pela política"));

		ToolResult result = registry.execute(ToolCall.of("sensivel", Map.of()),
				ToolExecutionContext.of("conv"), request -> {
					approvals.incrementAndGet();
					return ToolApprovalDecision.allow();
				});

		assertEquals(ToolResultStatus.ERROR, result.status());
		assertEquals(ToolErrorCode.INVALID_ARGUMENTS, result.errorCode());
		assertTrue(result.errorMessage().contains("política"));
		assertEquals(0, executions.get());
		assertEquals(0, approvals.get());

		registry.setCallValidator(call -> List.of());
		ToolResult allowed = registry.execute(ToolCall.of("sensivel", Map.of()),
				ToolExecutionContext.of("conv"), request -> {
					approvals.incrementAndGet();
					return ToolApprovalDecision.allow();
				});
		assertTrue(allowed.isSuccess());
		assertEquals(1, executions.get());
		assertEquals(1, approvals.get());
	}

}
