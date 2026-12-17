package com.dsg.nexusmod.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.UiHost;

/**
 * Testes dos contratos de extensão de interface do usuário no pacote
 * {@code com.dsg.nexusmod.ui}.
 *
 * <p>Valida os valores padrão e comportamentos dos builders de
 * {@link SidePanelDefinition}, {@link ScreenDefinition},
 * {@link FooterActionDefinition} e {@link SettingsField}, além dos métodos padrão
 * (no-op) de {@link UiHost}.</p>
 */
class UIExtensionContractsTest {

	/**
	 * Verifica os valores padrão de {@link SidePanelDefinition} após a construção.
	 *
	 * <p>Cenário: constrói uma definição com id, título e factory informados. Resultado
	 * esperado: id e título preservados; {@code iconDescription} nulo; modo
	 * {@link SidePanelMode#DOCKED}; largura preferida {@code 380}; largura mínima
	 * {@code 280}; largura máxima {@code 0}; {@code collapsible} verdadeiro;
	 * {@code startCollapsed} falso; ordem {@code 100}.</p>
	 */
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

	/**
	 * Verifica que {@link ScreenDefinition} cria o conteúdo pela factory e o descarta
	 * pelo disposer configurado.
	 *
	 * <p>Cenário: constrói uma definição cuja factory retorna {@code "conteudo"} e cujo
	 * disposer sinaliza uma flag quando recebe esse mesmo valor. Resultado esperado:
	 * {@code create()} retorna {@code "conteudo"} e {@code dispose(screen)} aciona o
	 * disposer.</p>
	 */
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

	/**
	 * Verifica os valores padrão de {@link FooterActionDefinition}, o registro de ação
	 * via {@code onAction} e a criação de itens separadores.
	 *
	 * <p>Cenário: constrói uma ação com id, tooltip e ícone; registra um {@link UiHost}
	 * anônimo em {@code onAction}; cria um separador com
	 * {@link FooterActionDefinition.Item#separator()}. Resultado esperado: campos
	 * preservados, ordem padrão {@code 100}, lista de itens vazia e ação inativa; o
	 * separador é marcado como separador e não possui texto.</p>
	 */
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

	/**
	 * Verifica a normalização de tipos e valores padrão em {@link SettingsField}.
	 *
	 * <p>Cenário: cria um campo booleano com {@code SettingsField.bool(...)} e um campo
	 * de texto com valor padrão nulo. Resultado esperado: o campo booleano assume tipo
	 * {@link SettingsField.Type#BOOLEAN} com padrão textual {@code "true"}; o campo de
	 * texto assume {@link SettingsField.Type#TEXT} com valor padrão vazio
	 * {@code ""}.</p>
	 */
	@Test
	void settingsFieldNormalizesDefaults() {
		SettingsField bool = SettingsField.bool("flag", "Flag", true);
		assertEquals(SettingsField.Type.BOOLEAN, bool.type());
		assertEquals("true", bool.defaultValue());

		SettingsField text = new SettingsField("nome", "Nome", null, null);
		assertEquals(SettingsField.Type.TEXT, text.type());
		assertEquals("", text.defaultValue());
	}

	/**
	 * Verifica os valores padrão de {@link HeaderContributionDefinition}, a
	 * obrigatoriedade do id e a preservação de fábrica e disposer.
	 *
	 * <p>Cenário: constrói uma definição apenas com id e outra com todos os campos.
	 * Resultado esperado: ordem padrão {@code 0}, título e disposer nulos na
	 * primeira; campos preservados na segunda; ausência de id lança exceção.</p>
	 */
	@Test
	void headerContributionDefinitionDefaults() {
		Supplier<Object> factory = () -> "contribuicao";
		HeaderContributionDefinition minimal = HeaderContributionDefinition.builder()
				.id("oauth")
				.build();
		assertEquals("oauth", minimal.id());
		assertNull(minimal.title());
		assertEquals(0, minimal.order());
		assertNull(minimal.disposer());
		assertNull(minimal.factory().get());

		java.util.function.Consumer<Object> disposer = value -> {
		};
		HeaderContributionDefinition full = HeaderContributionDefinition.builder()
				.id("oauth")
				.title("OAuth")
				.order(15)
				.factory(factory)
				.disposer(disposer)
				.build();
		assertEquals("OAuth", full.title());
		assertEquals(15, full.order());
		assertSame(factory, full.factory());
		assertSame(disposer, full.disposer());
		assertEquals("contribuicao", full.factory().get());

		assertThrows(NullPointerException.class, () -> HeaderContributionDefinition.builder().build());
	}

	/**
	 * Verifica que os métodos padrão de {@link UiHost} são no-op e retornam valores
	 * neutros quando não sobrescritos.
	 *
	 * <p>Cenário: instancia um {@link UiHost} anônimo vazio e invoca as operações de
	 * painel lateral, conteúdo e menu. Resultado esperado: nenhuma exceção é lançada e
	 * {@code isSidePanelOpen()} e {@code isSidePanelCollapsed()} retornam falso.</p>
	 */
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
