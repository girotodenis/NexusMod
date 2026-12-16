package com.dsg.nexusmod.chat;

import java.util.Objects;

/**
 * Descrição neutra de uma ferramenta exposta ao provedor de chat.
 */
public record ChatToolSpec(String name, String description, ToolSchema schema) {

	public ChatToolSpec {
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("Nome da ferramenta é obrigatório");
		}
		description = description == null ? "" : description;
		schema = schema == null ? ToolSchema.empty() : schema;
	}

	public static ChatToolSpec of(ChatTool tool) {
		Objects.requireNonNull(tool, "tool");
		return new ChatToolSpec(tool.name(), tool.description(), tool.schema());
	}
}
