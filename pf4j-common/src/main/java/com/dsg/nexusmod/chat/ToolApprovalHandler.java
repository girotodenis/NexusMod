package com.dsg.nexusmod.chat;

/**
 * Contrato de aprovação para ferramentas sensíveis. Implementações de UI devem
 * solicitar a decisão na EDT; a execução da ferramenta ocorre fora dela.
 */
@FunctionalInterface
public interface ToolApprovalHandler {

	ToolApprovalDecision requestApproval(ToolApprovalRequest request);

	static ToolApprovalHandler allowAll() {
		return request -> ToolApprovalDecision.allow();
	}

	static ToolApprovalHandler denyAll() {
		return request -> ToolApprovalDecision.deny("Aprovação negada por padrão");
	}
}
