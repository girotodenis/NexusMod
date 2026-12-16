package com.dsg.ui.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.chat.ChatCancellation;
import com.dsg.nexusmod.chat.ChatError;
import com.dsg.nexusmod.chat.ChatErrorCode;
import com.dsg.nexusmod.chat.ChatHistory;
import com.dsg.nexusmod.chat.ChatMessage;
import com.dsg.nexusmod.chat.ChatProvider;
import com.dsg.nexusmod.chat.ChatProviderException;
import com.dsg.nexusmod.chat.ChatRequest;
import com.dsg.nexusmod.chat.ChatResponse;
import com.dsg.nexusmod.chat.ChatRole;
import com.dsg.nexusmod.chat.ChatStreamEvent;
import com.dsg.nexusmod.chat.ChatTool;
import com.dsg.nexusmod.chat.ChatToolRegistry;
import com.dsg.nexusmod.chat.ChatToolSpec;
import com.dsg.nexusmod.chat.ToolApprovalDecision;
import com.dsg.nexusmod.chat.ToolApprovalHandler;
import com.dsg.nexusmod.chat.ToolCall;
import com.dsg.nexusmod.chat.ToolErrorCode;
import com.dsg.nexusmod.chat.ToolExecutionContext;
import com.dsg.nexusmod.chat.ToolResult;
import com.dsg.nexusmod.chat.ToolResultStatus;

/**
 * Controlador do painel de chat, sem dependência de componentes Swing. O
 * trabalho do provider e das ferramentas roda fora da EDT; todas as mutações
 * de estado são publicadas como snapshots imutáveis no dispatcher de UI
 * (por padrão {@link SwingUtilities#invokeLater(Runnable)}).
 */
public class ChatController implements AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(ChatController.class);
	public static final int DEFAULT_MAX_TOOL_ROUNDS = 4;

	private final ChatProvider provider;
	private final ChatToolRegistry toolRegistry;
	private final ToolApprovalHandler approvalHandler;
	private final Consumer<Runnable> uiDispatcher;
	private final ExecutorService executor;
	private final int maxToolRounds;
	private final String conversationId;
	private final Object lock = new Object();
	private final ChatHistory history = new ChatHistory();
	private final List<ChatEntry> entries = new ArrayList<>();
	private final List<ChatViewListener> listeners = new CopyOnWriteArrayList<>();

	private long nextEntryId = 1;
	private Run activeRun;
	private volatile boolean closed;

	public ChatController(ChatProvider provider, ChatToolRegistry toolRegistry, ToolApprovalHandler approvalHandler) {
		this(provider, toolRegistry, approvalHandler, SwingUtilities::invokeLater, newDaemonExecutor());
	}

	public ChatController(ChatProvider provider, ChatToolRegistry toolRegistry, ToolApprovalHandler approvalHandler,
			Consumer<Runnable> uiDispatcher, ExecutorService executor) {
		this(provider, toolRegistry, approvalHandler, uiDispatcher, executor, DEFAULT_MAX_TOOL_ROUNDS);
	}

	public ChatController(ChatProvider provider, ChatToolRegistry toolRegistry, ToolApprovalHandler approvalHandler,
			Consumer<Runnable> uiDispatcher, ExecutorService executor, int maxToolRounds) {
		this.provider = Objects.requireNonNull(provider, "provider");
		this.toolRegistry = toolRegistry;
		this.approvalHandler = approvalHandler;
		this.uiDispatcher = Objects.requireNonNull(uiDispatcher, "uiDispatcher");
		this.executor = Objects.requireNonNull(executor, "executor");
		if (maxToolRounds < 0) {
			throw new IllegalArgumentException("maxToolRounds não pode ser negativo");
		}
		this.maxToolRounds = maxToolRounds;
		this.conversationId = "chat-" + UUID.randomUUID();
	}

	private static ExecutorService newDaemonExecutor() {
		return Executors.newSingleThreadExecutor(runnable -> {
			Thread thread = new Thread(runnable, "chat-ui-worker");
			thread.setDaemon(true);
			return thread;
		});
	}

	public String conversationId() {
		return conversationId;
	}

	public boolean isClosed() {
		return closed;
	}

	public boolean isBusy() {
		synchronized (lock) {
			return activeRun != null;
		}
	}

	public int listenerCount() {
		return listeners.size();
	}

	public List<ChatMessage> history() {
		return history.messages();
	}

	public ChatViewState state() {
		synchronized (lock) {
			return snapshotLocked();
		}
	}

	public void addListener(ChatViewListener listener) {
		if (listener == null) {
			return;
		}
		synchronized (lock) {
			if (!closed) {
				listeners.add(listener);
			}
		}
	}

	public void removeListener(ChatViewListener listener) {
		if (listener != null) {
			listeners.remove(listener);
		}
	}

	/**
	 * Envia uma mensagem do usuário. Retorna {@code false} quando o texto é
	 * vazio, já existe uma geração em andamento ou o controlador foi fechado.
	 */
	public boolean send(String text) {
		if (text == null) {
			return false;
		}
		String content = text.strip();
		if (content.isEmpty()) {
			return false;
		}
		Run run;
		ChatViewState snapshot;
		synchronized (lock) {
			if (closed || activeRun != null) {
				return false;
			}
			history.add(ChatMessage.user(content));
			entries.add(new ChatEntry.Message(nextIdLocked(), ChatRole.USER, content, null, false));
			run = new Run();
			activeRun = run;
			snapshot = snapshotLocked();
		}
		dispatch(snapshot);
		try {
			Future<?> future = executor.submit(() -> runLoop(run));
			synchronized (lock) {
				if (activeRun == run && !run.finished) {
					run.future = future;
				} else {
					future.cancel(true);
				}
			}
		} catch (RejectedExecutionException e) {
			ChatViewState snapshotError = null;
			synchronized (lock) {
				if (activeRun == run && !closed) {
					entries.add(new ChatEntry.Error(nextIdLocked(), ChatErrorCode.PROVIDER_UNAVAILABLE,
							"Executor do chat indisponível"));
					run.finished = true;
					activeRun = null;
					snapshotError = snapshotLocked();
				}
			}
			if (snapshotError != null) {
				dispatch(snapshotError);
			}
		}
		return true;
	}

	/**
	 * Cancela a geração atual, liberando a entrada e mantendo o texto parcial já
	 * recebido. Retorna {@code false} se não havia geração ativa.
	 */
	public boolean cancel() {
		Run run;
		ChatViewState snapshot;
		synchronized (lock) {
			if (closed || activeRun == null) {
				return false;
			}
			run = activeRun;
			run.cancellation.cancel();
			commitAssistantLocked(run);
			failPendingCardsLocked("Cancelado");
			run.finished = true;
			activeRun = null;
			snapshot = snapshotLocked();
		}
		if (run.future != null) {
			run.future.cancel(true);
		}
		dispatch(snapshot);
		return true;
	}

	/**
	 * Encerra o controlador: cancela trabalho em andamento, remove listeners e
	 * desliga o executor. Idempotente.
	 */
	@Override
	public void close() {
		Run run;
		synchronized (lock) {
			if (closed) {
				return;
			}
			closed = true;
			run = activeRun;
			if (run != null) {
				run.cancellation.cancel();
				run.finished = true;
				activeRun = null;
			}
			listeners.clear();
		}
		if (run != null && run.future != null) {
			run.future.cancel(true);
		}
		executor.shutdownNow();
	}

	private void runLoop(Run run) {
		Thread.interrupted();
		try {
			int round = 0;
			while (true) {
				ChatRequest request;
				synchronized (lock) {
					if (!isActiveLocked(run)) {
						return;
					}
					beginRoundLocked(run);
					request = new ChatRequest(history.messages(), toolSpecs());
				}
				ChatResponse response = provider.complete(request, event -> handleProviderEvent(run, event),
						run.cancellation);
				if (isRunCancelledOrInactive(run)) {
					return;
				}
				ChatError pendingError;
				synchronized (lock) {
					if (!isActiveLocked(run)) {
						return;
					}
					pendingError = run.pendingError;
				}
				if (pendingError != null) {
					reportError(run, pendingError);
					return;
				}
				ChatResponse safeResponse = response == null ? ChatResponse.of("") : response;
				applyResponse(run, safeResponse);
				List<ToolCall> calls = safeResponse.toolCalls();
				if (calls.isEmpty()) {
					return;
				}
				executeTools(run, calls);
				if (isRunCancelledOrInactive(run)) {
					return;
				}
				if (round >= maxToolRounds) {
					return;
				}
				round++;
			}
		} catch (ChatProviderException e) {
			handleProviderException(run, e);
		} catch (RuntimeException e) {
			reportError(run, new ChatError(ChatErrorCode.UNKNOWN,
					"Falha inesperada no chat: " + describe(e), e));
		} finally {
			finishRun(run);
		}
	}

	private void beginRoundLocked(Run run) {
		run.assistantEntryId = null;
		run.assistantCommitted = false;
		run.assistantToolCalls = List.of();
		run.pendingError = null;
	}

	private void handleProviderEvent(Run run, ChatStreamEvent event) {
		if (event == null) {
			return;
		}
		if (event instanceof ChatStreamEvent.TextDelta delta) {
			appendDelta(run, delta.delta());
		} else if (event instanceof ChatStreamEvent.ToolCallEvent toolCallEvent) {
			ensureToolCard(run, toolCallEvent.toolCall(), initialToolStatus(toolCallEvent.toolCall()));
		} else if (event instanceof ChatStreamEvent.Failed failed) {
			synchronized (lock) {
				if (isActiveLocked(run)) {
					run.pendingError = failed.error();
				}
			}
		}
	}

	private void appendDelta(Run run, String delta) {
		if (delta == null || delta.isEmpty()) {
			return;
		}
		ChatViewState snapshot;
		synchronized (lock) {
			if (!isActiveLocked(run)) {
				return;
			}
			ChatEntry.Message current = ensureAssistantEntryLocked(run);
			ChatEntry.Message updated = current.withContent(current.content() + delta, true);
			replaceEntryLocked(current.id(), updated);
			snapshot = snapshotLocked();
		}
		dispatch(snapshot);
	}

	private ChatEntry.Message ensureAssistantEntryLocked(Run run) {
		ChatEntry.Message existing = assistantEntryLocked(run);
		if (existing != null) {
			return existing;
		}
		String id = nextIdLocked();
		ChatEntry.Message created = new ChatEntry.Message(id, ChatRole.ASSISTANT, "", null, true);
		entries.add(created);
		run.assistantEntryId = id;
		return created;
	}

	private ChatEntry.Message assistantEntryLocked(Run run) {
		if (run.assistantEntryId == null) {
			return null;
		}
		for (ChatEntry entry : entries) {
			if (entry.id().equals(run.assistantEntryId) && entry instanceof ChatEntry.Message message) {
				return message;
			}
		}
		return null;
	}

	private void applyResponse(Run run, ChatResponse response) {
		ChatViewState snapshot;
		synchronized (lock) {
			if (!isActiveLocked(run)) {
				return;
			}
			List<ToolCall> toolCalls = response.toolCalls();
			ChatEntry.Message assistant = assistantEntryLocked(run);
			if (!response.content().isBlank()) {
				if (assistant == null) {
					entries.add(new ChatEntry.Message(nextIdLocked(), ChatRole.ASSISTANT,
							response.content(), null, false));
					history.add(ChatMessage.assistant(response.content(), toolCalls));
					run.assistantCommitted = true;
					run.assistantEntryId = null;
				} else if (assistant.content().isBlank()) {
					replaceEntryLocked(assistant.id(), assistant.withContent(response.content(), false));
					history.add(ChatMessage.assistant(response.content(), toolCalls));
					run.assistantCommitted = true;
				} else {
					if (!toolCalls.isEmpty()) {
						run.assistantToolCalls = toolCalls;
					}
					commitAssistantLocked(run);
				}
			} else if (!toolCalls.isEmpty() && !run.assistantCommitted) {
				if (assistant != null && !assistant.content().isBlank()) {
					run.assistantToolCalls = toolCalls;
					commitAssistantLocked(run);
				} else {
					history.add(ChatMessage.assistant("", toolCalls));
					run.assistantCommitted = true;
					run.assistantEntryId = null;
				}
			} else {
				commitAssistantLocked(run);
			}
			for (ToolCall call : toolCalls) {
				if (findToolCardLocked(call.id()) == null) {
					entries.add(new ChatEntry.ToolCard(nextIdLocked(), call, initialToolStatus(call), "", 0L));
				}
			}
			snapshot = snapshotLocked();
		}
		dispatch(snapshot);
	}

	private void commitAssistantLocked(Run run) {
		if (run == null || run.assistantCommitted) {
			return;
		}
		run.assistantCommitted = true;
		ChatEntry.Message assistant = assistantEntryLocked(run);
		run.assistantEntryId = null;
		if (assistant == null) {
			return;
		}
		String content = assistant.content();
		if (content.isBlank()) {
			removeEntryLocked(assistant.id());
			return;
		}
		List<ToolCall> toolCalls = run.assistantToolCalls;
		run.assistantToolCalls = List.of();
		history.add(ChatMessage.assistant(content, toolCalls));
		replaceEntryLocked(assistant.id(), assistant.withContent(content, false));
	}

	private void executeTools(Run run, List<ToolCall> calls) {
		for (ToolCall call : calls) {
			if (isRunCancelledOrInactive(run)) {
				return;
			}
			setToolCardState(run, call, initialToolStatus(call), "", 0L);
			if (toolRegistry == null) {
				applyToolResult(run, call, ToolResult.error(call, ToolErrorCode.TOOL_NOT_FOUND,
						"Registro de ferramentas não configurado"));
				continue;
			}
			ToolApprovalHandler handler = createApprovalWrapper(run, call);
			ToolExecutionContext context = new ToolExecutionContext(conversationId, run.cancellation);
			ToolResult result;
			try {
				result = toolRegistry.execute(call, context, handler);
			} catch (RuntimeException e) {
				result = ToolResult.error(call, ToolErrorCode.TOOL_EXCEPTION,
						"Falha ao executar ferramenta: " + describe(e));
			}
			if (result == null) {
				result = ToolResult.error(call, ToolErrorCode.INVALID_RESULT,
						"Ferramenta retornou resultado nulo");
			}
			applyToolResult(run, call, result);
		}
	}

	private ToolApprovalHandler createApprovalWrapper(Run run, ToolCall call) {
		if (approvalHandler == null) {
			return null;
		}
		return request -> {
			if (run.cancellation.isCancelled() || !isActive(run)) {
				return ToolApprovalDecision.cancel("Execução cancelada");
			}
			setToolCardState(run, call, ToolCardStatus.WAITING_APPROVAL, "Aguardando aprovação...", 0L);
			ToolApprovalDecision decision;
			try {
				decision = approvalHandler.requestApproval(request);
			} catch (RuntimeException e) {
				decision = ToolApprovalDecision.deny("Falha ao solicitar aprovação: " + describe(e));
			}
			if (decision == null) {
				decision = ToolApprovalDecision.deny("Decisão de aprovação ausente");
			}
			if (decision.isAllowed()) {
				setToolCardState(run, call, ToolCardStatus.RUNNING, "Executando...", 0L);
			} else if (decision.action() == ToolApprovalDecision.Action.DENY) {
				String reason = decision.reason().isBlank() ? "Aprovação negada" : decision.reason();
				setToolCardState(run, call, ToolCardStatus.FAILURE, reason, 0L);
			}
			return decision;
		};
	}

	private void applyToolResult(Run run, ToolCall call, ToolResult result) {
		ToolCardStatus status = result.status() == ToolResultStatus.SUCCESS
				? ToolCardStatus.SUCCESS
				: ToolCardStatus.FAILURE;
		String detail = formatResult(result);
		ChatViewState snapshot;
		synchronized (lock) {
			if (!isActiveLocked(run)) {
				return;
			}
			ChatEntry.ToolCard card = findToolCardLocked(call.id());
			if (card == null) {
				entries.add(new ChatEntry.ToolCard(nextIdLocked(), call, status, detail, result.durationMs()));
			} else {
				replaceEntryLocked(card.id(), card.withState(status, detail, result.durationMs()));
			}
			history.add(ChatMessage.tool(call.id(), detail));
			snapshot = snapshotLocked();
		}
		dispatch(snapshot);
	}

	private void ensureToolCard(Run run, ToolCall call, ToolCardStatus status) {
		ChatViewState snapshot = null;
		synchronized (lock) {
			if (!isActiveLocked(run)) {
				return;
			}
			if (findToolCardLocked(call.id()) == null) {
				entries.add(new ChatEntry.ToolCard(nextIdLocked(), call, status, "", 0L));
				snapshot = snapshotLocked();
			}
		}
		if (snapshot != null) {
			dispatch(snapshot);
		}
	}

	private void setToolCardState(Run run, ToolCall call, ToolCardStatus status, String detail, long durationMs) {
		ChatViewState snapshot = null;
		synchronized (lock) {
			if (!isActiveLocked(run)) {
				return;
			}
			ChatEntry.ToolCard card = findToolCardLocked(call.id());
			if (card == null) {
				entries.add(new ChatEntry.ToolCard(nextIdLocked(), call, status, detail, durationMs));
				snapshot = snapshotLocked();
			} else if (card.status() != status || !card.detail().equals(detail)
					|| card.durationMs() != durationMs) {
				replaceEntryLocked(card.id(), card.withState(status, detail, durationMs));
				snapshot = snapshotLocked();
			}
		}
		if (snapshot != null) {
			dispatch(snapshot);
		}
	}

	private ToolCardStatus initialToolStatus(ToolCall call) {
		boolean requiresApproval = toolRegistry != null
				&& toolRegistry.find(call.toolName()).map(ChatTool::requiresApproval).orElse(false);
		return requiresApproval ? ToolCardStatus.WAITING_APPROVAL : ToolCardStatus.RUNNING;
	}

	private ChatEntry.ToolCard findToolCardLocked(String toolCallId) {
		for (ChatEntry entry : entries) {
			if (entry instanceof ChatEntry.ToolCard card && card.call().id().equals(toolCallId)) {
				return card;
			}
		}
		return null;
	}

	private void replaceEntryLocked(String id, ChatEntry replacement) {
		for (int i = 0; i < entries.size(); i++) {
			if (entries.get(i).id().equals(id)) {
				entries.set(i, replacement);
				return;
			}
		}
	}

	private void removeEntryLocked(String id) {
		entries.removeIf(entry -> entry.id().equals(id));
	}

	private void failPendingCardsLocked(String detail) {
		for (int i = 0; i < entries.size(); i++) {
			if (entries.get(i) instanceof ChatEntry.ToolCard card
					&& (card.status() == ToolCardStatus.WAITING_APPROVAL
							|| card.status() == ToolCardStatus.RUNNING)) {
				entries.set(i, card.withState(ToolCardStatus.FAILURE, detail, card.durationMs()));
			}
		}
	}

	private void handleProviderException(Run run, ChatProviderException exception) {
		ChatError error = exception.error() == null
				? new ChatError(ChatErrorCode.UNKNOWN, exception.getMessage())
				: exception.error();
		if (run.cancellation.isCancelled()) {
			return;
		}
		reportError(run, error);
	}

	private void reportError(Run run, ChatError error) {
		ChatError safeError = error == null ? new ChatError(ChatErrorCode.UNKNOWN, "Erro desconhecido") : error;
		ChatViewState snapshot = null;
		synchronized (lock) {
			if (!isActiveLocked(run)) {
				return;
			}
			commitAssistantLocked(run);
			if (!safeError.isCancelled() && !run.cancellation.isCancelled()) {
				entries.add(new ChatEntry.Error(nextIdLocked(), safeError.code(), safeError.message()));
				snapshot = snapshotLocked();
			}
		}
		if (snapshot != null) {
			dispatch(snapshot);
		}
	}

	private void finishRun(Run run) {
		ChatViewState snapshot = null;
		synchronized (lock) {
			if (run.finished) {
				return;
			}
			commitAssistantLocked(run);
			if (run.cancellation.isCancelled()) {
				failPendingCardsLocked("Cancelado");
			} else {
				failPendingCardsLocked("Interrompido");
			}
			run.finished = true;
			if (activeRun == run) {
				activeRun = null;
			}
			if (!closed) {
				snapshot = snapshotLocked();
			}
		}
		if (snapshot != null) {
			dispatch(snapshot);
		}
	}

	private List<ChatToolSpec> toolSpecs() {
		return toolRegistry == null ? List.of() : toolRegistry.specs();
	}

	private boolean isActiveLocked(Run run) {
		return !closed && activeRun == run && !run.finished;
	}

	private boolean isActive(Run run) {
		synchronized (lock) {
			return isActiveLocked(run);
		}
	}

	private boolean isRunCancelledOrInactive(Run run) {
		synchronized (lock) {
			return run.cancellation.isCancelled() || !isActiveLocked(run);
		}
	}

	private ChatViewState snapshotLocked() {
		return new ChatViewState(entries, activeRun != null, closed);
	}

	private String nextIdLocked() {
		return String.valueOf(nextEntryId++);
	}

	private void dispatch(ChatViewState snapshot) {
		if (snapshot == null || closed || listeners.isEmpty()) {
			return;
		}
		uiDispatcher.accept(() -> {
			if (closed) {
				return;
			}
			for (ChatViewListener listener : listeners) {
				try {
					listener.onStateChanged(snapshot);
				} catch (RuntimeException e) {
					log.warn("Erro ao atualizar listener do painel de chat", e);
				}
			}
		});
	}

	private static String formatResult(ToolResult result) {
		if (result.isSuccess()) {
			String output = result.output().isBlank() ? "(sem saída)" : result.output();
			return result.truncated() ? output + "\n[saída truncada]" : output;
		}
		String message = result.errorMessage().isBlank() ? result.status().name() : result.errorMessage();
		if (result.errorCode() != null) {
			return result.errorCode() + ": " + message;
		}
		return message;
	}

	private static String describe(Throwable error) {
		if (error == null) {
			return "erro desconhecido";
		}
		String message = error.getMessage();
		return message == null || message.isBlank() ? error.getClass().getSimpleName()
				: error.getClass().getSimpleName() + ": " + message;
	}

	private static final class Run {
		final ChatCancellation cancellation = new ChatCancellation();
		Future<?> future;
		boolean finished;
		String assistantEntryId;
		boolean assistantCommitted;
		List<ToolCall> assistantToolCalls = List.of();
		ChatError pendingError;
	}
}
