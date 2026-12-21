package com.dsg.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.events.OpenObservabilityRequested;
import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.formdev.flatlaf.FlatDarculaLaf;

/**
 * Testes de interface das ações de rodapé do {@link JPanelApp}.
 * <p>
 * Valida a exibição de ícones de ações de plugins no rodapé, a ordenação das
 * ações, o clique em ações diretas e em ações com menu popup (incluindo
 * separadores e itens desabilitados), o realce de ações ativas, a remoção de
 * ações por plugin e a substituição de ações com o mesmo id. Todos os cenários
 * são executados na EDT.
 */
class FooterActionsTest {


	/**
	 * Verifica que os ícones de plugins e os ícones fixos aparecem no rodapé.
	 * <p>
	 * Cenário: aplicativo recém-criado recebe uma ação de rodapé de plugin. Ação:
	 * procura-se por tooltips no rodapé. Resultado esperado: existem labels com os
	 * tooltips {@code "Plugin"}, {@code "Logs"} e {@code "Configurações globais"}.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void iconesDePluginsAparecemNoRodape() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.addFooterAction(action("plugin", 10, "Plugin"), "p1");
			assertNotNull(findLabelByTooltip(app, "Plugin"));
			assertNotNull(findLabelByTooltip(app, "Logs"));
			assertNotNull(findLabelByTooltip(app, "Configurações globais"));
			assertNotNull(findLabelByTooltip(app, "Observabilidade"));
		});
	}

	/**
	 * Verifica que clicar no ícone de observabilidade publica o evento no
	 * barramento atual do aplicativo.
	 * <p>
	 * Cenário: aplicativo com barramento compartilhado conectado ao
	 * {@link AppController}. Ação: simula clique no ícone de observabilidade do
	 * rodapé. Resultado esperado: o listener inscrito em
	 * {@link OpenObservabilityRequested} recebe o evento uma vez.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void iconeDeObservabilidadePublicaEventoNoBarramentoAtual() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			HostEventBus bus = new HostEventBus();
			AtomicInteger received = new AtomicInteger();
			bus.subscribe(OpenObservabilityRequested.class, event -> received.incrementAndGet());
			new AppController(app, null, bus);
			click(findLabelByTooltip(app, "Observabilidade"));
			assertEquals(1, received.get());
		});
	}

	/**
	 * Verifica a ordenação das ações de rodapé pelo campo {@code order}.
	 * <p>
	 * Cenário: são adicionadas ações com ordens 30, 10, 20 e 20 (as de ordem 20
	 * devem manter a ordem de inserção). Ação: consulta-se a lista de tooltips do
	 * container de ações. Resultado esperado: ordem {@code "Primeiro"},
	 * {@code "Segundo"}, {@code "Quarto"}, {@code "Terceiro"}.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void iconesSeguemOrdenacao() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.setControllerRoot(root());
			app.addFooterAction(action("p3", 30, "Terceiro"), "p");
			app.addFooterAction(action("p1", 10, "Primeiro"), "p");
			app.addFooterAction(action("p2", 20, "Segundo"), "p");
			app.addFooterAction(action("p4", 20, "Quarto"), "p");
			assertEquals(List.of("Primeiro", "Segundo", "Quarto", "Terceiro"), footerTooltips(app));
		});
	}

	/**
	 * Verifica que clicar em uma ação sem itens executa o callback diretamente.
	 * <p>
	 * Cenário: ação de rodapé sem menu, cujo {@code onAction} captura o host
	 * recebido. Ação: simula clique no label da ação. Resultado esperado: o
	 * callback é chamado com o mesmo host configurado no controller root.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void cliqueSemMenuExecutaAcaoDiretaComHost() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			UiHost host = root();
			app.setControllerRoot(host);
			AtomicReference<UiHost> received = new AtomicReference<>();
			FooterActionDefinition action = FooterActionDefinition.builder()
					.id("direta").tooltip("Direta").iconDescription("FileChooser.detailsViewIcon")
					.onAction(received::set).build();
			app.addFooterAction(action, "plugin");
			click(findLabelByTooltip(app, "Direta"));
			assertSame(host, received.get());
		});
	}

	/**
	 * Verifica a abertura e o comportamento do popup de uma ação com menu.
	 * <p>
	 * Cenário: ação com três itens (habilitado, separador e desabilitado). Ação:
	 * clica-se no label, inspeciona-se o {@link JPopupMenu} aberto e clicam-se os
	 * itens habilitado e desabilitado. Resultado esperado: o popup tem três
	 * componentes ({@link JMenuItem}, {@link JSeparator}, {@link JMenuItem}), o
	 * item habilitado executa uma vez recebendo o host, e o desabilitado não
	 * executa.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void cliqueComMenuAbrePopupComSeparadorEDesabilitado() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			UiHost host = root();
			app.setControllerRoot(host);
			AtomicInteger habilitado = new AtomicInteger();
			AtomicInteger desabilitado = new AtomicInteger();
			AtomicReference<UiHost> menuRoot = new AtomicReference<>();
			AtomicReference<List<FooterActionDefinition.Item>> itens = new AtomicReference<>(List.of());
			FooterActionDefinition action = FooterActionDefinition.builder()
					.id("menu").tooltip("Menu").iconDescription("FileChooser.listViewIcon")
					.items(() -> itens.get()).build();
			app.addFooterAction(action, "plugin");
			itens.set(List.of(
					new FooterActionDefinition.Item("Habilitado", hostValue -> {
						menuRoot.set(hostValue);
						habilitado.incrementAndGet();
					}),
					FooterActionDefinition.Item.separator(),
					new FooterActionDefinition.Item("Desabilitado", null, false, hostValue -> desabilitado.incrementAndGet())));

			click(findLabelByTooltip(app, "Menu"));
			JPopupMenu popup = app.getOpenFooterPopup();
			assertNotNull(popup);
			assertEquals(3, popup.getComponentCount());
			assertTrue(popup.getComponent(0) instanceof JMenuItem);
			assertTrue(popup.getComponent(1) instanceof JSeparator);
			assertTrue(popup.getComponent(2) instanceof JMenuItem);
			((JMenuItem) popup.getComponent(0)).doClick();
			((JMenuItem) popup.getComponent(2)).doClick();
			assertEquals(1, habilitado.get());
			assertEquals(0, desabilitado.get());
			assertSame(host, menuRoot.get());
		});
	}

	/**
	 * Verifica que o refresh atualiza o realce visual de ações ativas.
	 * <p>
	 * Cenário: ação cujo estado {@code active} é controlado por uma flag. Ação:
	 * verifica-se a opacidade do label, ativa a flag e chama
	 * {@code refreshFooterActions()}. Resultado esperado: o label não é opaco
	 * quando inativo e passa a ser opaco quando ativo.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void refreshAtualizaRealceDoIcone() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			AtomicBoolean active = new AtomicBoolean();
			FooterActionDefinition action = FooterActionDefinition.builder()
					.id("ativa").tooltip("Ativa").iconDescription("FileChooser.detailsViewIcon")
					.active(active::get).build();
			app.addFooterAction(action, "plugin");
			assertFalse(findLabelByTooltip(app, "Ativa").isOpaque());
			active.set(true);
			app.refreshFooterActions();
			assertTrue(findLabelByTooltip(app, "Ativa").isOpaque());
		});
	}

	/**
	 * Verifica a remoção de ações por plugin e o fechamento do popup.
	 * <p>
	 * Cenário: duas ações, uma com menu vinculada ao plugin {@code "plugin-a"} e
	 * outra vinculada a {@code "plugin-b"}; o popup da primeira é aberto. Ação:
	 * remove-se {@code "plugin-a"} e depois a ação restante pelo id. Resultado
	 * esperado: resta apenas a ação {@code "Outro"}, o popup aberto é fechado e,
	 * após remover a última ação, o rodapé fica vazio.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void removerPorPluginRemoveIconesEFechaPopup() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.setControllerRoot(root());
			FooterActionDefinition menuAction = FooterActionDefinition.builder()
					.id("menu").tooltip("Menu").iconDescription("FileChooser.listViewIcon")
					.items(() -> List.of(new FooterActionDefinition.Item("Item", host -> {
					}))).build();
			app.addFooterAction(menuAction, "plugin-a");
			app.addFooterAction(action("outro", 20, "Outro"), "plugin-b");
			click(findLabelByTooltip(app, "Menu"));
			assertNotNull(app.getOpenFooterPopup());
			app.removeFooterActionsByPlugin("plugin-a");
			assertEquals(List.of("Outro"), footerTooltips(app));
			assertNull(app.getOpenFooterPopup());
			app.removeFooterAction("outro");
			assertTrue(footerTooltips(app).isEmpty());
		});
	}

	/**
	 * Verifica que adicionar uma ação com o mesmo id substitui a anterior.
	 * <p>
	 * Cenário: duas ações com id {@code "same"}, tooltips {@code "Antigo"} e
	 * {@code "Novo"}. Ação: adiciona-se a segunda. Resultado esperado: o rodapé
	 * contém apenas {@code "Novo"}, sem duplicar a ação.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void atualizarMesmoIdSubstituiSemDuplicar() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.addFooterAction(action("same", 10, "Antigo"), "plugin");
			app.addFooterAction(action("same", 10, "Novo"), "plugin");
			assertEquals(List.of("Novo"), footerTooltips(app));
		});
	}

	/**
	 * Executa um trecho de código na EDT e propaga falhas ocorridas lá.
	 * @param runnable trecho de código a executar na EDT
	 * @throws Exception se a chamada à EDT for interrompida
	 */
	private static void onEdt(ThrowingRunnable runnable) throws Exception {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			try {
				runnable.run();
			} catch (Throwable t) {
				failure.set(t);
			}
		});
		if (failure.get() != null) {
			if (failure.get() instanceof AssertionError error) {
				throw error;
			}
			throw new AssertionError(failure.get());
		}
	}

	/**
	 * Abstração funcional para trechos de código que podem lançar exceções
	 * verificadas, usada por {@link #onEdt(ThrowingRunnable)}.
	 */
	private interface ThrowingRunnable {
		/**
		 * Executa o trecho de código.
		 * @throws Exception se ocorrer erro durante a execução
		 */
		void run() throws Exception;
	}

	/**
	 * Cria um proxy dummy de {@link UiHost} para usar como controller root nos
	 * testes, retornando {@code null} em qualquer chamada de método.
	 * @return implementação dinâmica de {@link UiHost}
	 */
	private static UiHost root() {
		return (UiHost) Proxy.newProxyInstance(FooterActionsTest.class.getClassLoader(),
				new Class<?>[] { UiHost.class }, (proxy, method, args) -> null);
	}

	/**
	 * Cria uma ação de rodapé simples com id, ordem e tooltip informados.
	 * @param id identificador da ação
	 * @param order ordem de exibição no rodapé
	 * @param tooltip texto de tooltip (também usado para localizar o label)
	 * @return definição de ação pronta para registro
	 */
	private static FooterActionDefinition action(String id, int order, String tooltip) {
		return FooterActionDefinition.builder()
				.id(id).tooltip(tooltip).order(order)
				.iconDescription("FileChooser.detailsViewIcon")
				.build();
	}

	/**
	 * Simula um clique com o botão esquerdo em um label.
	 * @param label label que receberá o evento de clique
	 */
	private static void click(JLabel label) {
		assertNotNull(label);
		label.dispatchEvent(new MouseEvent(label, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 4, 4, 1,
				false, MouseEvent.BUTTON1));
	}

	/**
	 * Coleta os labels existentes no container de ações de plugins do rodapé.
	 * @param app aplicativo de onde os labels serão extraídos
	 * @return lista de labels na ordem em que aparecem no container
	 */
	private static List<JLabel> footerLabels(JPanelApp app) {
		Container container = footerContainer(app);
		List<JLabel> result = new ArrayList<>();
		for (Component component : container.getComponents()) {
			if (component instanceof JLabel label) {
				result.add(label);
			}
		}
		return result;
	}

	/**
	 * Extrai os tooltips dos labels do rodapé, representando os ícones exibidos.
	 * @param app aplicativo de onde os tooltips serão extraídos
	 * @return lista de tooltips na ordem de exibição
	 */
	private static List<String> footerTooltips(JPanelApp app) {
		return footerLabels(app).stream().map(JLabel::getToolTipText).toList();
	}

	/**
	 * Localiza o container onde as ações de plugins são adicionadas no rodapé.
	 * <p>
	 * Usa o label com tooltip {@code "Logs"} como referência, obtém o layout em
	 * grade do pai e procura o componente posicionado na coluna 3 com layout
	 * {@link java.awt.FlowLayout}.
	 * @param app aplicativo cujo container será localizado
	 * @return container das ações de rodapé
	 * @throws AssertionError se o label {@code "Logs"} ou o container não forem
	 *         encontrados
	 */
	private static Container footerContainer(JPanelApp app) {
		JLabel logLabel = findLabelByTooltip(app, "Logs");
		assertNotNull(logLabel);
		java.awt.GridBagLayout layout = (java.awt.GridBagLayout) logLabel.getParent().getLayout();
		for (Component component : logLabel.getParent().getComponents()) {
			java.awt.GridBagConstraints constraints = layout.getConstraints(component);
			if (constraints.gridx == 3 && component instanceof Container container
					&& container.getLayout() instanceof java.awt.FlowLayout) {
				return container;
			}
		}
		throw new AssertionError("Container de ações de plugins não encontrado");
	}

	/**
	 * Procura um label com o tooltip especificado dentro da árvore de componentes.
	 * @param root componente raiz da busca
	 * @param tooltip texto do tooltip procurado
	 * @return o primeiro label encontrado, ou {@code null} se não houver
	 */
	private static JLabel findLabelByTooltip(Container root, String tooltip) {
		for (JLabel label : findAll(root, JLabel.class)) {
			if (tooltip.equals(label.getToolTipText())) {
				return label;
			}
		}
		return null;
	}

	/**
	 * Busca recursivamente todos os componentes de um determinado tipo.
	 * @param <T> tipo dos componentes procurados
	 * @param root componente raiz da busca
	 * @param type classe do tipo procurado
	 * @return lista com todos os componentes encontrados
	 */
	private static <T extends Component> List<T> findAll(Container root, Class<T> type) {
		List<T> found = new ArrayList<>();
		for (Component component : root.getComponents()) {
			if (type.isInstance(component)) {
				found.add(type.cast(component));
			}
			if (component instanceof Container container) {
				found.addAll(findAll(container, type));
			}
		}
		return found;
	}

	/**
	 * Verifica que ações de rodapé contribuídas por plugins sobrevivem à
	 * reconstrução da casca (troca de tema/Look &amp; Feel).
	 *
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void acoesDeRodapeSobrevivemAoRebuildDaCasca() throws Exception {
		onEdt(() -> {
			JPanelApp app = new JPanelApp(FlatDarculaLaf.class);
			app.addFooterAction(action("mermar.rodape.informacoes", 10, "Informações da partida"), "mermar");
			assertNotNull(findLabelByTooltip(app, "Informações da partida"));

			app.updateAll(FlatDarculaLaf.class);

			assertNotNull(findLabelByTooltip(app, "Informações da partida"),
					"ação de rodapé do plugin deve continuar visível após reconstruir a casca");
			app.removeFooterActionsByPlugin("mermar");
			app.updateAll(FlatDarculaLaf.class);
			assertNull(findLabelByTooltip(app, "Informações da partida"));
		});
	}
}
