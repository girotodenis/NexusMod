package com.dsg.ui.componente;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.swing.JButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;

/**
 * Testes de unidade do componente {@link CustomSideMenu}.
 * <p>
 * Valida o comportamento do menu lateral: cálculo automático da largura com base
 * nos itens cadastrados, respeito à largura fixa configurada e alternância do
 * estado expandido/recolhido por meio do botão de toggle. Como o componente
 * manipula componentes Swing, cada teste executa as operações na EDT
 * ({@link SwingUtilities#invokeAndWait(Runnable)}).
 */
class CustomSideMenuTest {


	/**
	 * Verifica que a largura automática acompanha o conteúdo do menu.
	 * <p>
	 * Cenário: o menu é criado no modo de largura automática e recebe primeiro um
	 * item com texto curto e depois um item com texto longo. Ação: consulta
	 * {@code getExpandedWidth()} após cada adição. Resultado esperado: com o item
	 * curto a largura fica no valor mínimo
	 * ({@link CustomSideMenu#MIN_EXPANDED_WIDTH}); com o item longo a largura
	 * aumenta, mas permanece dentro do limite máximo
	 * ({@link CustomSideMenu#MAX_EXPANDED_WIDTH}).
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void larguraAutomaticaAcompanhaConteudoDoMenu() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			CustomSideMenu menu = new CustomSideMenu();
			menu.setWidthMode(true, CustomSideMenu.DEFAULT_EXPANDED_WIDTH);
			menu.addMenuItem(new ItemMenu("Item", AppIcons.get(AppIcon.FILE, 20), item -> {
			}, null));
			int curto = menu.getExpandedWidth();

			menu.addMenuItem(new ItemMenu("Item com um texto bem comprido para forcar o ajuste automatico",
					AppIcons.get(AppIcon.FILE, 20), item -> {
					}, null));
			int longo = menu.getExpandedWidth();

			assertEquals(CustomSideMenu.MIN_EXPANDED_WIDTH, curto);
			assertTrue(longo > curto);
			assertTrue(longo <= CustomSideMenu.MAX_EXPANDED_WIDTH);
		});
	}

	/**
	 * Verifica que o modo de largura fixa é respeitado e limitado ao máximo.
	 * <p>
	 * Cenário: o menu é configurado com largura fixa de 320 pixels e recebe um
	 * item. Ação: consulta o modo, a largura expandida e o tamanho preferido e,
	 * em seguida, configura uma largura acima do máximo. Resultado esperado: o
	 * modo automático permanece desligado, a largura usada é 320 (também refletida
	 * no tamanho preferido) e valores acima do limite são ajustados para
	 * {@link CustomSideMenu#MAX_EXPANDED_WIDTH}.
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void larguraFixaEhRespeitada() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			CustomSideMenu menu = new CustomSideMenu();
			menu.setWidthMode(false, 320);
			menu.addMenuItem(new ItemMenu("Item", AppIcons.get(AppIcon.FILE, 20), item -> {
			}, null));

			assertFalse(menu.isAutoWidth());
			assertEquals(320, menu.getExpandedWidth());
			assertEquals(320, menu.getPreferredSize().width);

			menu.setWidthMode(false, 9999);
			assertEquals(CustomSideMenu.MAX_EXPANDED_WIDTH, menu.getConfiguredExpandedWidth());
		});
	}

	/**
	 * Verifica que o botão de toggle alterna o estado do menu.
	 * <p>
	 * Cenário: menu recém-criado, que inicia expandido. Ação: localiza o botão de
	 * toggle e simula dois cliques consecutivos. Resultado esperado: após o
	 * primeiro clique o menu fica recolhido ({@code isExpanded() == false}) e após
	 * o segundo volta a ficar expandido ({@code isExpanded() == true}).
	 * @throws Exception se a execução na EDT for interrompida
	 */
	@Test
	void botaoAlternaEstadoDoMenu() throws Exception {
		SwingUtilities.invokeAndWait(() -> {
			CustomSideMenu menu = new CustomSideMenu();
			JButton toggle = findToggleButton(menu);
			toggle.doClick();
			assertFalse(menu.isExpanded());
			toggle.doClick();
			assertTrue(menu.isExpanded());
		});
	}

	/**
	 * Localiza o botão de alternância (toggle) dentro da árvore de componentes do
	 * menu.
	 * <p>
	 * Percorre os painéis filhos diretos do menu e procura o primeiro
	 * {@link JButton} encontrado em seus componentes.
	 * @param menu menu cujo botão de toggle será procurado
	 * @return o botão de alternância encontrado
	 * @throws IllegalStateException se nenhum botão de toggle for encontrado
	 */
	private static JButton findToggleButton(CustomSideMenu menu) {
		for (java.awt.Component component : menu.getComponents()) {
			if (component instanceof javax.swing.JPanel panel) {
				for (java.awt.Component child : panel.getComponents()) {
					if (child instanceof JButton button) {
						return button;
					}
				}
			}
		}
		throw new IllegalStateException("Botão de alternar menu não encontrado");
	}
}
