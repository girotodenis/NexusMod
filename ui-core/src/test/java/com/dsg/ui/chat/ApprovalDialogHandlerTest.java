package com.dsg.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.GraphicsEnvironment;
import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.chat.ChatToolSpec;
import com.dsg.nexusmod.chat.ToolApprovalDecision;
import com.dsg.nexusmod.chat.ToolApprovalRequest;
import com.dsg.nexusmod.chat.ToolCall;
import com.dsg.nexusmod.chat.ToolSchema;
import com.dsg.nexusmod.security.SecretRedactor;

class ApprovalDialogHandlerTest {

	private static final String SECRET = "sk-dialogo-secreta-123";

	private static ToolApprovalRequest request() {
		ChatToolSpec spec = new ChatToolSpec("workspace_write_file", "Grava arquivo",
				ToolSchema.empty());
		ToolCall call = ToolCall.of("workspace_write_file",
				Map.of("pluginId", "demo", "apiKey", SECRET, "content", "usa " + SECRET));
		return new ToolApprovalRequest("conv", spec, call);
	}

	@Test
	void detalhesMostramOperacaoTempoLimiteENegadoPorPadraoSemExporSegredo() {
		SecretRedactor redactor = new SecretRedactor();
		redactor.registerSecret(SECRET);
		String details = ApprovalDialogHandler.formatDetails(request(), Duration.ofSeconds(30), redactor);

		assertTrue(details.contains("workspace_write_file"));
		assertTrue(details.contains("30 s"));
		assertTrue(details.contains("Negado por padrão"));
		assertFalse(details.contains(SECRET));
		assertTrue(details.contains("***"));
	}

	@Test
	void semDecisaoOuSemInterfaceGraficaNegaPorPadrao() {
		if (GraphicsEnvironment.isHeadless()) {
			ToolApprovalDecision decision = new ApprovalDialogHandler(null, Duration.ofSeconds(5),
					new SecretRedactor()).requestApproval(request());
			assertEquals(ToolApprovalDecision.Action.DENY, decision.action());
			assertFalse(decision.reason().contains(SECRET));
		}
		ToolApprovalDecision nullRequest = new ApprovalDialogHandler().requestApproval(null);
		assertEquals(ToolApprovalDecision.Action.DENY, nullRequest.action());
	}
}
