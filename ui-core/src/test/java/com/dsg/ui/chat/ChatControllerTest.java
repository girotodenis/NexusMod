package com.dsg.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.chat.ChatError;
import com.dsg.nexusmod.chat.ChatErrorCode;
import com.dsg.nexusmod.chat.ChatMessage;
import com.dsg.nexusmod.chat.ChatProvider;
import com.dsg.nexusmod.chat.ChatProviderException;
import com.dsg.nexusmod.chat.ChatResponse;
import com.dsg.nexusmod.chat.ChatRole;
import com.dsg.nexusmod.chat.ChatStreamEvent;
import com.dsg.nexusmod.chat.ChatTool;
import com.dsg.nexusmod.chat.ChatToolRegistry;
import com.dsg.nexusmod.chat.ToolApprovalDecision;
import com.dsg.nexusmod.chat.ToolApprovalHandler;
import com.dsg.nexusmod.chat.ToolCall;
import com.dsg.nexusmod.chat.ToolExecutionContext;
import com.dsg.nexusmod.chat.ToolResult;
import com.dsg.nexusmod.chat.ToolSchema;

class ChatControllerTest {

	private static void waitFor(BooleanSupplier condition, long timeoutMillis) throws Exception {
		long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
		while (System.nanoTime() < deadline) {
			SwingUtilities.invokeAndWait(() -> {
			});
			if (condition.getAsBoolean()) {
				return;
			}
			Thread.sleep(10L);
		}
		if (!condition.getAsBoolean()) {
			fail("Condição não atingida em " + timeoutMillis + " ms");
		}
	}

	private static ExecutorService singleExecutor() {
		return Executors.newSingleThreadExecutor(runnable -> {
			Thread thread = new Thread(runnable, "chat-test-worker");
			thread.setDaemon(true);
			return thread;
		});
	}

	private static ChatEntry.Message assistantMessage(ChatViewState state) {
		return state.entriesOf(ChatEntry.Message.class).stream()
				.filter(message -> message.role() == ChatRole.ASSISTANT)
				.findFirst()
				.orElse(null);
	}

	@Test
	void streamingExibeRespostaNaEdtELiberaEntradaAoFinal() throws Exception {
		CountDownLatch firstDeltaSent = new CountDownLatch(1);
		CountDownLatch continueAfterFirst = new CountDownLatch(1);
		AtomicBoolean providerOnEdt = new AtomicBoolean(true);
		ChatProvider provider = (request, listener, cancellation) -> {
			providerOnEdt.set(SwingUtilities.isEventDispatchThread());
			listener.onEvent(new ChatStreamEvent.TextDelta("Olá"));
			firstDeltaSent.countDown();
			try {
				continueAfterFirst.await(5, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new ChatProviderException(ChatError.cancelled());
			}
			listener.onEvent(new ChatStreamEvent.TextDelta(" mundo"));
			return ChatResponse.of("Olá mundo");
		};
		ExecutorService executor = singleExecutor();
		ChatController controller = new ChatController(provider, null, null, SwingUtilities::invokeLater, executor);
		List<Boolean> callbacksOnEdt = new CopyOnWriteArrayList<>();
		List<ChatViewState> states = new CopyOnWriteArrayList<>();
		controller.addListener(state -> {
			callbacksOnEdt.add(SwingUtilities.isEventDispatchThread());
			states.add(state);
		});

		assertTrue(controller.send("  oi  "));
		assertTrue(firstDeltaSent.await(5, TimeUnit.SECONDS));
		waitFor(() -> states.stream().anyMatch(state -> state.busy()
				&& assistantMessage(state) != null
				&& assistantMessage(state).streaming()
				&& assistantMessage(state).content().equals("Olá")), 5000);
		assertFalse(providerOnEdt.get());
		assertFalse(controller.send("outra mensagem"));

		continueAfterFirst.countDown();
		waitFor(() -> !controller.isBusy(), 5000);

		ChatViewState finalState = controller.state();
		assertTrue(finalState.canSend());
		assertTrue(finalState.canCancel() == false);
		ChatEntry.Message assistant = assistantMessage(finalState);
		assertNotNull(assistant);
		assertEquals("Olá mundo", assistant.content());
		assertFalse(assistant.streaming());
		assertEquals(List.of(ChatMessage.user("oi"), ChatMessage.assistant("Olá mundo")),
				controller.history());
		assertFalse(callbacksOnEdt.isEmpty());
		assertTrue(callbacksOnEdt.stream().allMatch(Boolean::booleanValue));

		controller.close();
		assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
	}

	@Test
	void cancelarInterrompeGeracaoEMantemHistoricoConsistente() throws Exception {
		CountDownLatch partialSent = new CountDownLatch(1);
		AtomicBoolean providerInterrupted = new AtomicBoolean(false);
		ChatProvider provider = (request, listener, cancellation) -> {
			listener.onEvent(new ChatStreamEvent.TextDelta("parcial"));
			partialSent.countDown();
			try {
				while (!cancellation.isCancelled()) {
					Thread.sleep(10L);
				}
			} catch (InterruptedException e) {
				providerInterrupted.set(true);
				Thread.currentThread().interrupt();
			}
			throw new ChatProviderException(ChatError.cancelled());
		};
		ExecutorService executor = singleExecutor();
		ChatController controller = new ChatController(provider, null, null, SwingUtilities::invokeLater, executor);
		List<ChatViewState> states = new CopyOnWriteArrayList<>();
		controller.addListener(states::add);

		assertTrue(controller.send("faça algo"));
		assertTrue(partialSent.await(5, TimeUnit.SECONDS));
		waitFor(() -> states.stream().anyMatch(state -> assistantMessage(state) != null
				&& assistantMessage(state).streaming()
				&& assistantMessage(state).content().equals("parcial")), 5000);

		assertTrue(controller.cancel());
		assertFalse(controller.cancel());
		waitFor(() -> !controller.isBusy(), 5000);
		waitFor(providerInterrupted::get, 5000);

		ChatViewState state = controller.state();
		assertTrue(state.canSend());
		assertFalse(state.busy());
		ChatEntry.Message assistant = assistantMessage(state);
		assertNotNull(assistant);
		assertEquals("parcial", assistant.content());
		assertFalse(assistant.streaming());
		assertTrue(state.entriesOf(ChatEntry.Error.class).isEmpty());
		assertEquals(List.of(ChatMessage.user("faça algo"), ChatMessage.assistant("parcial")),
				controller.history());

		controller.close();
		assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
	}

	@Test
	void erroDoProviderExibeErroELiberaEntrada() throws Exception {
		ChatProvider provider = (request, listener, cancellation) -> {
			throw new ChatProviderException(ChatErrorCode.PROVIDER_UNAVAILABLE, "Servidor fora do ar");
		};
		ExecutorService executor = singleExecutor();
		ChatController controller = new ChatController(provider, null, null, SwingUtilities::invokeLater, executor);
		List<Boolean> callbacksOnEdt = new CopyOnWriteArrayList<>();
		controller.addListener(state -> callbacksOnEdt.add(SwingUtilities.isEventDispatchThread()));

		assertTrue(controller.send("oi"));
		waitFor(() -> !controller.isBusy(), 5000);

		ChatViewState state = controller.state();
		assertTrue(state.canSend());
		List<ChatEntry.Error> errors = state.entriesOf(ChatEntry.Error.class);
		assertEquals(1, errors.size());
		assertEquals(ChatErrorCode.PROVIDER_UNAVAILABLE, errors.get(0).code());
		assertEquals("Servidor fora do ar", errors.get(0).message());
		assertEquals(List.of(ChatMessage.user("oi")), controller.history());
		assertFalse(callbacksOnEdt.isEmpty());
		assertTrue(callbacksOnEdt.stream().allMatch(Boolean::booleanValue));

		controller.close();
		assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
	}

	@Test
	void eventoFailedDoProviderEhTratadoComoErro() throws Exception {
		ChatProvider provider = (request, listener, cancellation) -> {
			listener.onEvent(new ChatStreamEvent.Failed(
					new ChatError(ChatErrorCode.RATE_LIMITED, "Limite de requisições")));
			return ChatResponse.of("");
		};
		ExecutorService executor = singleExecutor();
		ChatController controller = new ChatController(provider, null, null, SwingUtilities::invokeLater, executor);

		assertTrue(controller.send("oi"));
		waitFor(() -> !controller.isBusy(), 5000);

		ChatEntry.Error error = controller.state().entriesOf(ChatEntry.Error.class).get(0);
		assertEquals(ChatErrorCode.RATE_LIMITED, error.code());
		assertEquals("Limite de requisições", error.message());
		assertTrue(controller.state().canSend());

		controller.close();
		assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
	}

	@Test
	void aprovacaoNegadaImpedeExecucaoEMostraCartaoNoHistorico() throws Exception {
		AtomicInteger executions = new AtomicInteger();
		ChatToolRegistry registry = new ChatToolRegistry();
		registry.register(new ChatTool() {
			@Override
			public String name() {
				return "apagar";
			}

			@Override
			public String description() {
				return "Apaga um arquivo";
			}

			@Override
			public ToolSchema schema() {
				return ToolSchema.empty();
			}

			@Override
			public boolean requiresApproval() {
				return true;
			}

			@Override
			public ToolResult execute(ToolExecutionContext context, ToolCall call) {
				executions.incrementAndGet();
				return ToolResult.success(call, "apagado");
			}
		});
		ToolCall call = new ToolCall("call-apagar", "apagar", Map.of());
		AtomicInteger providerCalls = new AtomicInteger();
		ChatProvider provider = (request, listener, cancellation) -> {
			if (providerCalls.incrementAndGet() == 1) {
				return ChatResponse.of("", List.of(call));
			}
			return ChatResponse.of("Ação não autorizada");
		};
		AtomicBoolean approvalOnEdt = new AtomicBoolean(true);
		ToolApprovalHandler approval = request -> {
			approvalOnEdt.set(SwingUtilities.isEventDispatchThread());
			return ToolApprovalDecision.deny("Usuário negou");
		};
		ExecutorService executor = singleExecutor();
		ChatController controller = new ChatController(provider, registry, approval,
				SwingUtilities::invokeLater, executor);

		assertTrue(controller.send("apague o arquivo"));
		waitFor(() -> !controller.isBusy(), 5000);

		assertEquals(0, executions.get());
		assertFalse(approvalOnEdt.get());
		ChatViewState state = controller.state();
		List<ChatEntry.ToolCard> cards = state.entriesOf(ChatEntry.ToolCard.class);
		assertEquals(1, cards.size());
		assertEquals(ToolCardStatus.FAILURE, cards.get(0).status());
		assertTrue(cards.get(0).detail().contains("APPROVAL_DENIED"));
		assertTrue(cards.get(0).detail().contains("Usuário negou"));
		List<ChatMessage> history = controller.history();
		assertTrue(history.stream().anyMatch(message -> message.role() == ChatRole.TOOL
				&& "call-apagar".equals(message.toolCallId())
				&& message.content().contains("Usuário negou")));
		assertEquals(ChatRole.ASSISTANT, history.get(history.size() - 1).role());
		assertEquals("Ação não autorizada", history.get(history.size() - 1).content());
		assertEquals(2, providerCalls.get());

		controller.close();
		assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
	}

	@Test
	void ferramentaPermitidaExecutaEMostraCartaoDeSucesso() throws Exception {
		AtomicInteger executions = new AtomicInteger();
		ChatToolRegistry registry = new ChatToolRegistry();
		registry.register(new ChatTool() {
			@Override
			public String name() {
				return "eco";
			}

			@Override
			public String description() {
				return "Ecoa texto";
			}

			@Override
			public ToolSchema schema() {
				return ToolSchema.empty();
			}

			@Override
			public ToolResult execute(ToolExecutionContext context, ToolCall call) {
				executions.incrementAndGet();
				return ToolResult.success(call, "resultado-ok");
			}
		});
		ToolCall call = new ToolCall("call-eco", "eco", Map.of());
		AtomicInteger providerCalls = new AtomicInteger();
		ChatProvider provider = (request, listener, cancellation) -> {
			if (providerCalls.incrementAndGet() == 1) {
				return ChatResponse.of("", List.of(call));
			}
			return ChatResponse.of("Pronto");
		};
		ExecutorService executor = singleExecutor();
		ChatController controller = new ChatController(provider, registry, ToolApprovalHandler.allowAll(),
				SwingUtilities::invokeLater, executor);

		assertTrue(controller.send("execute o eco"));
		waitFor(() -> !controller.isBusy(), 5000);

		assertEquals(1, executions.get());
		ChatEntry.ToolCard card = controller.state().entriesOf(ChatEntry.ToolCard.class).get(0);
		assertEquals(ToolCardStatus.SUCCESS, card.status());
		assertEquals("resultado-ok", card.detail());
		List<ChatMessage> history = controller.history();
		int assistantWithTools = -1;
		int toolMessage = -1;
		for (int i = 0; i < history.size(); i++) {
			ChatMessage message = history.get(i);
			if (message.role() == ChatRole.ASSISTANT && message.toolCalls().size() == 1
					&& "call-eco".equals(message.toolCalls().get(0).id())) {
				assistantWithTools = i;
			}
			if (message.role() == ChatRole.TOOL && "call-eco".equals(message.toolCallId())) {
				toolMessage = i;
			}
		}
		assertTrue(assistantWithTools >= 0, () -> "Histórico: " + history);
		assertTrue(toolMessage > assistantWithTools, () -> "Histórico: " + history);
		assertTrue(history.stream().anyMatch(message -> message.role() == ChatRole.TOOL
				&& "call-eco".equals(message.toolCallId())
				&& message.content().equals("resultado-ok")));

		controller.close();
		assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
	}

	@Test
	void closeCancelaTrabalhoRemoveListenersEEncerraExecutor() throws Exception {
		CountDownLatch started = new CountDownLatch(1);
		ChatProvider provider = (request, listener, cancellation) -> {
			listener.onEvent(new ChatStreamEvent.TextDelta("x"));
			started.countDown();
			try {
				while (!cancellation.isCancelled()) {
					Thread.sleep(10L);
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			return ChatResponse.of("x");
		};
		ExecutorService executor = singleExecutor();
		ChatController controller = new ChatController(provider, null, null, SwingUtilities::invokeLater, executor);
		AtomicInteger callbacks = new AtomicInteger();
		controller.addListener(state -> callbacks.incrementAndGet());

		assertTrue(controller.send("oi"));
		assertTrue(started.await(5, TimeUnit.SECONDS));
		SwingUtilities.invokeAndWait(() -> {
		});
		int callbacksBeforeClose = callbacks.get();

		controller.close();
		assertTrue(controller.isClosed());
		assertEquals(0, controller.listenerCount());
		assertTrue(executor.isShutdown());
		assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
		assertFalse(controller.state().canSend());
		assertFalse(controller.state().canCancel());
		assertFalse(controller.send("depois"));
		assertFalse(controller.cancel());
		SwingUtilities.invokeAndWait(() -> {
		});
		assertEquals(callbacksBeforeClose, callbacks.get());
		controller.close();
	}

	@Test
	void executorPadraoSemThreadsVazandoAposFechar() throws Exception {
		ChatProvider provider = (request, listener, cancellation) -> ChatResponse.of("ok");
		ChatController controller = new ChatController(provider, null, null);
		AtomicBoolean callbackOnEdt = new AtomicBoolean(false);
		controller.addListener(state -> callbackOnEdt.set(SwingUtilities.isEventDispatchThread()));

		assertTrue(controller.send("oi"));
		waitFor(() -> !controller.isBusy(), 5000);
		assertTrue(callbackOnEdt.get());
		controller.close();
		waitFor(() -> Thread.getAllStackTraces().keySet().stream()
				.noneMatch(thread -> thread.isAlive() && "chat-ui-worker".equals(thread.getName())), 5000);
	}

	@Test
	void construtorRejeitaProviderNulo() {
		try {
			new ChatController(null, null, null);
			fail("Esperava NullPointerException");
		} catch (NullPointerException expected) {
			assertNotNull(expected.getMessage());
		}
	}

}
