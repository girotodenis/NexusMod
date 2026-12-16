package com.dsg.nexusmod.osgi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.chat.ChatProvider;
import com.dsg.nexusmod.chat.ChatToolRegistry;
import com.dsg.nexusmod.chat.ToolApprovalDecision;
import com.dsg.nexusmod.chat.ToolApprovalHandler;

class CoreResoursesChatTest {

	@Test
	void construtoresExistentesPreservamGettersOpcionaisNulos() {
		CoreResourses resources = new CoreResourses(null, null, null);

		assertNull(resources.getSession());
		assertNull(resources.getOsgiService());
		assertNull(resources.getPlugin());
		assertNull(resources.getSettingsService());
		assertNull(resources.getPluginInstallService());
		assertNull(resources.getHostEnvironment());
		assertNull(resources.getPluginWorkspaceService());
		assertNull(resources.getChatToolRegistry());
		assertNull(resources.getChatProvider());
		assertNull(resources.getToolApprovalHandler());
	}

	@Test
	void construtorAditivoExpoeContratosDeChat() {
		ChatToolRegistry registry = new ChatToolRegistry();
		ChatProvider provider = new ChatProvider() {
			@Override
			public com.dsg.nexusmod.chat.ChatResponse complete(
					com.dsg.nexusmod.chat.ChatRequest request,
					com.dsg.nexusmod.chat.ChatStreamListener listener,
					com.dsg.nexusmod.chat.ChatCancellation cancellation) {
				return com.dsg.nexusmod.chat.ChatResponse.of("ok");
			}
		};
		ToolApprovalHandler approvalHandler = request -> ToolApprovalDecision.allow();

		CoreResourses resources = new CoreResourses(null, null, null, null, null, null, null,
				registry, provider, approvalHandler);

		assertSame(registry, resources.getChatToolRegistry());
		assertSame(provider, resources.getChatProvider());
		assertSame(approvalHandler, resources.getToolApprovalHandler());

		CoreResourses withRegistry = new CoreResourses(null, null, null, null, null, null, null, registry);
		assertSame(registry, withRegistry.getChatToolRegistry());
		assertNull(withRegistry.getChatProvider());
		assertNull(withRegistry.getToolApprovalHandler());
		assertEquals(0, registry.size());
	}
}
