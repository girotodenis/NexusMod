package com.dsg.nexusmod.chat;

import java.time.Duration;

import org.pf4j.ExtensionPoint;

/**
 * Extension point de ferramentas expostas ao chat. A execução é feita pelo
 * {@link ChatToolRegistry} fora da EDT, com validação de argumentos,
 * aprovação opcional e timeout.
 */
public interface ChatTool extends ExtensionPoint {

	/**
	 * Nome único da ferramenta no registro.
	 */
	String name();

	String description();

	ToolSchema schema();

	/**
	 * Indica se a execução exige aprovação via {@link ToolApprovalHandler}.
	 */
	default boolean requiresApproval() {
		return false;
	}

	/**
	 * Tempo limite padrão de execução usado pelo registro.
	 */
	default Duration timeout() {
		return Duration.ofSeconds(60);
	}

	/**
	 * Executa a ferramenta. Exceções lançadas são convertidas pelo registro em
	 * {@link ToolResult} estruturado.
	 */
	ToolResult execute(ToolExecutionContext context, ToolCall call);

	default ChatToolSpec spec() {
		return ChatToolSpec.of(this);
	}
}
