package com.dsg.nexusmod.chat;

import java.util.List;

/**
 * Validação adicional de argumentos executada pelo {@link ChatToolRegistry}
 * antes da aprovação e da execução da ferramenta (ex.: política de caminhos).
 */
@FunctionalInterface
public interface ToolCallValidator {

	/**
	 * Retorna a lista de problemas encontrados; lista vazia indica chamada
	 * permitida.
	 */
	List<String> validate(ToolCall call);
}
