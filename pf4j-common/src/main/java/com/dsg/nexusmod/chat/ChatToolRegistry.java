package com.dsg.nexusmod.chat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/**
 * Registro de ferramentas de chat por nome, com validação de argumentos,
 * aprovação opcional, timeout e conversão de falhas em {@link ToolResult}.
 */
public class ChatToolRegistry {

	public static final int DEFAULT_MAX_OUTPUT_CHARS = 16_000;
	public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);

	private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_.-]+");

	private final Map<String, ChatTool> tools = new LinkedHashMap<>();
	private final int maxOutputChars;
	private volatile ToolCallValidator callValidator;

	public ChatToolRegistry() {
		this(DEFAULT_MAX_OUTPUT_CHARS);
	}

	public ChatToolRegistry(int maxOutputChars) {
		if (maxOutputChars <= 0) {
			throw new IllegalArgumentException("maxOutputChars deve ser positivo");
		}
		this.maxOutputChars = maxOutputChars;
	}

	/**
	 * Define uma validação adicional executada antes da aprovação e da
	 * execução da ferramenta. {@code null} desativa a validação.
	 */
	public void setCallValidator(ToolCallValidator validator) {
		this.callValidator = validator;
	}

	public ToolCallValidator callValidator() {
		return callValidator;
	}

	/**
	 * Registra uma ferramenta pelo nome; nomes inválidos ou duplicados são
	 * rejeitados com {@link IllegalArgumentException}.
	 */
	public synchronized void register(ChatTool tool) {
		Objects.requireNonNull(tool, "tool");
		String name = tool.name();
		if (name == null || name.isBlank() || !VALID_NAME.matcher(name).matches()) {
			throw new IllegalArgumentException("Nome de ferramenta inválido: " + name);
		}
		if (tools.containsKey(name)) {
			throw new IllegalArgumentException("Ferramenta já registrada: " + name);
		}
		tools.put(name, tool);
	}

	public synchronized boolean unregister(String name) {
		if (name == null) {
			return false;
		}
		return tools.remove(name) != null;
	}

	public synchronized Optional<ChatTool> find(String name) {
		if (name == null) {
			return Optional.empty();
		}
		return Optional.ofNullable(tools.get(name));
	}

	public synchronized List<ChatTool> tools() {
		return List.copyOf(tools.values());
	}

	public synchronized List<ChatToolSpec> specs() {
		List<ChatToolSpec> specs = new ArrayList<>(tools.size());
		for (ChatTool tool : tools.values()) {
			specs.add(tool.spec());
		}
		return List.copyOf(specs);
	}

	public synchronized int size() {
		return tools.size();
	}

	public synchronized void clear() {
		tools.clear();
	}

	public ToolResult execute(ToolCall call, ToolExecutionContext context) {
		return execute(call, context, null, null);
	}

	public ToolResult execute(ToolCall call, ToolExecutionContext context, ToolApprovalHandler approvalHandler) {
		return execute(call, context, approvalHandler, null);
	}

	/**
	 * Despacha a chamada para a ferramenta registrada pelo nome, executando fora
	 * da thread chamadora com timeout e cancelamento cooperativo.
	 */
	public ToolResult execute(ToolCall call, ToolExecutionContext context, ToolApprovalHandler approvalHandler,
			Duration timeoutOverride) {
		Objects.requireNonNull(call, "call");
		ToolExecutionContext effectiveContext = context == null ? new ToolExecutionContext("") : context;
		ChatCancellation cancellation = effectiveContext.cancellation();

		if (cancellation.isCancelled()) {
			return ToolResult.cancelled(call);
		}

		ChatTool tool = find(call.toolName()).orElse(null);
		if (tool == null) {
			return ToolResult.error(call, ToolErrorCode.TOOL_NOT_FOUND,
					"Ferramenta não registrada: " + call.toolName());
		}

		List<String> issues = tool.schema().validate(call.arguments());
		if (!issues.isEmpty()) {
			return ToolResult.error(call, ToolErrorCode.INVALID_ARGUMENTS,
					String.join("; ", issues));
		}

		ToolCallValidator validator = callValidator;
		if (validator != null) {
			List<String> permissionIssues;
			try {
				permissionIssues = validator.validate(call);
			} catch (RuntimeException e) {
				return ToolResult.error(call, ToolErrorCode.INVALID_ARGUMENTS,
						"Falha ao validar permissões: " + describe(e));
			}
			if (permissionIssues != null && !permissionIssues.isEmpty()) {
				return ToolResult.error(call, ToolErrorCode.INVALID_ARGUMENTS,
						String.join("; ", permissionIssues));
			}
		}

		if (tool.requiresApproval()) {
			ToolResult approvalResult = resolveApproval(call, tool, effectiveContext, approvalHandler);
			if (approvalResult != null) {
				return approvalResult;
			}
		}

		if (cancellation.isCancelled()) {
			return ToolResult.cancelled(call);
		}

		Duration timeout = timeoutOverride != null ? timeoutOverride : tool.timeout();
		if (timeout == null || timeout.isZero() || timeout.isNegative()) {
			timeout = DEFAULT_TIMEOUT;
		}

		ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
			Thread thread = new Thread(runnable, "chat-tool-" + tool.name());
			thread.setDaemon(true);
			return thread;
		});
		long startNanos = System.nanoTime();
		Future<ToolResult> future = executor.submit(() -> tool.execute(effectiveContext, call));
		try {
			long deadlineNanos = startNanos + timeout.toNanos();
			ToolResult result;
			while (true) {
				if (cancellation.isCancelled()) {
					future.cancel(true);
					return ToolResult.cancelled(call).withDuration(elapsedMillis(startNanos));
				}
				long remainingNanos = deadlineNanos - System.nanoTime();
				if (remainingNanos <= 0L) {
					future.cancel(true);
					return ToolResult.timeout(call).withDuration(elapsedMillis(startNanos));
				}
				long waitNanos = Math.min(remainingNanos, TimeUnit.MILLISECONDS.toNanos(20));
				try {
					result = future.get(waitNanos, TimeUnit.NANOSECONDS);
					break;
				} catch (TimeoutException e) {
					// reavalia cancelamento e prazo
				}
			}
			return normalizeResult(call, result, elapsedMillis(startNanos));
		} catch (CancellationException e) {
			return ToolResult.cancelled(call).withDuration(elapsedMillis(startNanos));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			future.cancel(true);
			return ToolResult.cancelled(call).withDuration(elapsedMillis(startNanos));
		} catch (ExecutionException e) {
			Throwable cause = e.getCause() == null ? e : e.getCause();
			return ToolResult.error(call, ToolErrorCode.TOOL_EXCEPTION,
					"Falha na ferramenta '" + tool.name() + "': " + describe(cause))
					.withDuration(elapsedMillis(startNanos));
		} finally {
			executor.shutdownNow();
		}
	}

	private ToolResult resolveApproval(ToolCall call, ChatTool tool, ToolExecutionContext context,
			ToolApprovalHandler approvalHandler) {
		if (approvalHandler == null) {
			return ToolResult.rejected(call, "Aprovação obrigatória não configurada");
		}
		ToolApprovalDecision decision;
		try {
			decision = approvalHandler.requestApproval(
					ToolApprovalRequest.of(context.conversationId(), tool, call));
		} catch (RuntimeException e) {
			return ToolResult.rejected(call, "Falha ao solicitar aprovação: " + describe(e));
		}
		if (decision == null) {
			return ToolResult.rejected(call, "Decisão de aprovação ausente");
		}
		return switch (decision.action()) {
			case ALLOW -> null;
			case DENY -> ToolResult.rejected(call, decision.reason());
			case CANCEL -> ToolResult.approvalCancelled(call, decision.reason());
		};
	}

	private ToolResult normalizeResult(ToolCall call, ToolResult result, long durationMs) {
		if (result == null) {
			return ToolResult.error(call, ToolErrorCode.INVALID_RESULT,
					"Ferramenta retornou resultado nulo").withDuration(durationMs);
		}
		String toolCallId = result.toolCallId().isBlank() ? call.id() : result.toolCallId();
		String toolName = result.toolName().isBlank() ? call.toolName() : result.toolName();
		String output = result.output();
		boolean truncated = result.truncated();
		if (output.length() > maxOutputChars) {
			output = output.substring(0, maxOutputChars);
			truncated = true;
		}
		return new ToolResult(toolCallId, toolName, result.status(), output, result.errorCode(),
				result.errorMessage(), truncated, durationMs);
	}

	private static long elapsedMillis(long startNanos) {
		return TimeUnit.NANOSECONDS.toMillis(Math.max(0L, System.nanoTime() - startNanos));
	}

	private static String describe(Throwable error) {
		String message = error.getMessage();
		return message == null || message.isBlank()
				? error.getClass().getSimpleName()
				: error.getClass().getSimpleName() + ": " + message;
	}
}
