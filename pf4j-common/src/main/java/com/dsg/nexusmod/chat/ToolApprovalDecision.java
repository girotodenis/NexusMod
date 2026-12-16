package com.dsg.nexusmod.chat;

import java.util.Objects;

/**
 * Decisão do fluxo de aprovação de uma ferramenta sensível.
 */
public record ToolApprovalDecision(Action action, String reason) {

	public enum Action {
		ALLOW,
		DENY,
		CANCEL
	}

	public ToolApprovalDecision {
		Objects.requireNonNull(action, "action");
		reason = reason == null ? "" : reason;
	}

	public static ToolApprovalDecision allow() {
		return new ToolApprovalDecision(Action.ALLOW, "");
	}

	public static ToolApprovalDecision deny(String reason) {
		return new ToolApprovalDecision(Action.DENY, reason);
	}

	public static ToolApprovalDecision cancel(String reason) {
		return new ToolApprovalDecision(Action.CANCEL, reason);
	}

	public boolean isAllowed() {
		return action == Action.ALLOW;
	}
}
