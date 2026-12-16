package com.dsg.nexusmod.chat;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Chamada tipada a uma ferramenta pelo nome.
 */
public record ToolCall(String id, String toolName, Map<String, Object> arguments) {

	public ToolCall {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("Id da chamada é obrigatório");
		}
		if (toolName == null || toolName.isBlank()) {
			throw new IllegalArgumentException("Nome da ferramenta é obrigatório");
		}
		arguments = arguments == null
				? Map.of()
				: Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
	}

	public ToolCall(String toolName, Map<String, Object> arguments) {
		this("call-" + UUID.randomUUID(), toolName, arguments);
	}

	public static ToolCall of(String toolName, Map<String, Object> arguments) {
		return new ToolCall(toolName, arguments);
	}
}
