package com.dsg.nexusmod.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.UiHost;

class UIExtensionContractsTest {

	@Test
	void sidePanelDefinitionDefaults() {
		SidePanelDefinition def = SidePanelDefinition.builder()
				.id("painel")
				.title("Painel")
				.factory(() -> new Object())
				.build();

		assertEquals("painel", def.id());
		assertEquals("Painel", def.title());
		assertNull(def.iconDescription());
		assertEquals(SidePanelMode.DOCKED, def.mode());
		assertEquals(380, def.preferredWidth());
		assertEquals(280, def.minWidth());
		assertEquals(0, def.maxWidth());
		assertTrue(def.collapsible());
		assertFalse(def.startCollapsed());
		assertEquals(100, def.order());
	}

	@Test
	void screenDefinitionCreatesAndDisposes() {
		AtomicBoolean disposed = new AtomicBoolean();
		ScreenDefinition def = ScreenDefinition.builder()
				.id("tela")
				.title("Tela")
				.factory(() -> "conteudo")
				.disposer(value -> disposed.set("conteudo".equals(value)))
				.build();

		Object screen = def.create();
		assertEquals("conteudo", screen);
		def.dispose(screen);
		assertTrue(disposed.get());
	}

	@Test
	void footerActionDefinitionDefaultsAndItems() {
		FooterActionDefinition action = FooterActionDefinition.builder()
				.id("acao")
				.tooltip("Ação")
				.iconDescription("FileChooser.homeFolderIcon")
				.build();

		assertEquals("acao", action.id());
		assertEquals("Ação", action.tooltip());
		assertEquals("FileChooser.homeFolderIcon", action.iconDescription());
		assertEquals(100, action.order());
		assertTrue(action.items().isEmpty());
		assertFalse(action.active());
		action.onAction(new UiHost() {
		});

		FooterActionDefinition.Item separator = FooterActionDefinition.Item.separator();
		assertTrue(separator.isSeparator());
		assertNull(separator.text());
	}

	@Test
	void settingsFieldNormalizesDefaults() {
		SettingsField bool = SettingsField.bool("flag", "Flag", true);
		assertEquals(SettingsField.Type.BOOLEAN, bool.type());
		assertEquals("true", bool.defaultValue());

		SettingsField text = new SettingsField("nome", "Nome", null, null);
		assertEquals(SettingsField.Type.TEXT, text.type());
		assertEquals("", text.defaultValue());
	}

	@Test
	void uiHostDefaultsAreNoOp() {
		UiHost host = new UiHost() {
		};
		host.refreshFooterActions();
		host.openSidePanel("painel");
		host.toggleSidePanel("painel");
		host.collapseSidePanel();
		host.expandSidePanel();
		host.closeSidePanel();
		assertFalse(host.isSidePanelOpen());
		assertFalse(host.isSidePanelCollapsed());
		host.showContent(new Object());
		host.addMenuItem(ScreenDefinition.of("id", "Titulo", Object::new));
	}
}
