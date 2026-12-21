package com.dsg.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.font.TextAttribute;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.LookAndFeel;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.JSplitPane;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.MatteBorder;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Style;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyleContext;
import javax.swing.text.StyledDocument;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.dsg.nexusmod.ui.HeaderContributionDefinition;
import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.ui.contract.UiAdapters;
import com.dsg.ui.componente.CustomSideMenu;
import com.dsg.ui.componente.ItemMenu;
import com.dsg.ui.componente.SidePanelWorkspace;
import com.dsg.ui.componente.ContentHost;
import com.dsg.ui.componente.FooterBar;
import com.dsg.ui.componente.HeaderBar;
import com.dsg.ui.componente.SidePanelHost;
import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;
import com.dsg.ui.util.UIUtils;

/**
 * Painel raiz (shell) da interface Swing da aplicação: compõe o cabeçalho
 * ({@link HeaderBar}), o menu lateral ({@link CustomSideMenu}), o workspace de
 * conteúdo e painéis laterais ({@link SidePanelWorkspace}) e o rodapé
 * ({@link FooterBar}).
 *
 * <p><strong>Responsabilidades:</strong> montar e reconstruir a casca quando o
 * Look &amp; Feel muda ({@link #rebuildShell()}), gerenciar a lista
 * intermediária de itens de menu ({@code itens}) e carregá-la no menu,
 * acomodar os painéis laterais DOCKED/OVERLAY nas camadas do workspace
 * (renderização, largura, recolhimento e abas), delegar ações de rodapé ao
 * {@link FooterBar} e expor operações de progresso, conteúdo central e
 * cabeçalho customizado.</p>
 *
 * <p><strong>Threads:</strong> os métodos públicos despacham alterações de UI
 * para a EDT de forma síncrona com {@code runOnEdtSync} (ou assíncrona com
 * {@code runOnEdt}); a renderização dos painéis laterais e as notificações ao
 * {@link SidePanelListener} ocorrem na EDT.</p>
 *
 * <p><strong>Estado:</strong> mantém o modo/expansão do menu, os painéis
 * laterais registrados no {@link SidePanelHost} e os listeners
 * {@code sideMenuToggleListener} e {@code sidePanelListener}. A persistência
 * desses estados é responsabilidade do {@code AppController}.</p>
 *
 * @see AppController
 * @see SidePanelHost
 * @see SidePanelWorkspace
 * @see FooterBar
 */
public class JPanelApp extends JPanel {

	private static final long serialVersionUID = 8898685804729074138L;

	/**
	 * Texto padrão do cabeçalho reconstruído pelo shell.
	 */
	public static final String DEFAULT_HEADER_TEXT = "NexusMod";

	private static final Logger log = LoggerFactory.getLogger(JPanelApp.class);
	
	/** Barra superior que exibe o título e o conteúdo customizado do cabeçalho. */
	private HeaderBar headerPanel;
	/** Indica se o menu lateral está expandido. */
	private boolean sideMenuExpanded = true;
	/** Indica se a largura do menu lateral é calculada automaticamente. */
	private boolean sideMenuAutoWidth = true;
	/** Largura configurada para o menu lateral expandido. */
	private int sideMenuWidth = CustomSideMenu.DEFAULT_EXPANDED_WIDTH;
	/** Listener opcional notificado quando o menu lateral é expandido ou recolhido. */
	private Consumer<Boolean> sideMenuToggleListener;
	/** Contêiner que hospeda o componente de menu lateral. */
	private JPanel sideMenuPanel;
	/** Área central que hospeda o conteúdo (telas) atual. */
	private ContentHost contentPanel;
	/** Barra inferior com progresso e ações de rodapé. */
	private FooterBar footerBar;
	/** Ações de rodapé registradas por plugins, preservadas ao reconstruir a casca. */
	private final List<FooterActionRegistration> footerActionRegistrations = new ArrayList<>();

	/** Registro interno de ação de rodapé com o plugin de origem. */
	private record FooterActionRegistration(String id, String pluginId, FooterActionDefinition action) {
	}
	/** Host de UI exposto ao controller raiz para manipular a casca da aplicação. */
	private UiHost controllerRoot;
	/** Barramento de eventos compartilhado com controllers e plugins. */
	private EventBus eventBus = new HostEventBus();


	private static final int FOOTER_ICON_SIZE = 16;

	private static final int SIDE_PANEL_STRIP_WIDTH = 36;
	private static final int SIDE_PANEL_DIVIDER_SIZE = 5;
	private static final int SIDE_PANEL_FALLBACK_WINDOW_WIDTH = 1024;
	private static final int SIDE_PANEL_DEFAULT_WIDTH = 380;
	private static final int SIDE_PANEL_DEFAULT_MIN_WIDTH = 280;

	/** Área de trabalho dos painéis laterais (docked e overlay). */
	private SidePanelWorkspace workspace;
	/** Divisor que separa a área central do painel lateral acoplado. */
	private JSplitPane sidePanelSplit;
	/** Contêiner dos painéis laterais no modo acoplado (DOCKED). */
	private JPanel sidePanelDockContainer;
	/** Faixa que hospeda os botões de alternância dos painéis laterais. */
	private JPanel sidePanelStripContainer;
	/** Host que registra e gerencia os painéis laterais. */
	private final SidePanelHost sidePanelHost = new SidePanelHost();
	/** Listener notificado sobre mudanças de estado dos painéis laterais. */
	private SidePanelListener sidePanelListener;
	/** Evita reentrância ao ajustar programaticamente o divisor do painel lateral. */
	private boolean adjustingSidePanelDivider;

	/**
	 * Callback de notificação de mudanças de estado dos painéis laterais.
	 *
	 * <p>Implementado principalmente pelo {@code AppController}, que traduz essas
	 * notificações em chamadas de ciclo de vida dos controllers e em persistência
	 * das preferências. Todos os callbacks são disparados na EDT, durante a
	 * renderização provocada por operações de abertura, fechamento, recolhimento
	 * ou redimensionamento.</p>
	 */
	public interface SidePanelListener {
		/**
		 * Notifica que o painel lateral identificado por {@code id} tornou-se visível.
		 *
		 * @param id identificador do painel exibido
		 */
		default void onSidePanelShown(String id) {
		}

		/**
		 * Notifica que o painel lateral identificado por {@code id} deixou de estar
		 * visível (fechado, substituído por outro ou recolhido).
		 *
		 * @param id identificador do painel ocultado
		 */
		default void onSidePanelHidden(String id) {
		}

		/**
		 * Notifica que o painel lateral ativo mudou.
		 *
		 * @param activeId id do painel ativo, ou {@code null} se nenhum estiver aberto
		 */
		default void onSidePanelOpenChanged(String activeId) {
		}

		/**
		 * Notifica a mudança do estado recolhido do painel lateral ativo.
		 *
		 * @param collapsed {@code true} se o painel foi recolhido
		 */
		default void onSidePanelCollapsedChanged(boolean collapsed) {
		}

		/**
		 * Notifica que a largura do painel lateral foi alterada pelo usuário ou pelo
		 * host.
		 *
		 * @param id identificador do painel
		 * @param width nova largura em pixels
		 */
		default void onSidePanelWidthChanged(String id, int width) {
		}
	}

	/**
	 * Associação interna entre uma ação de rodapé e o plugin que a contribuiu.
	 */
	private record FooterActionEntry(String id, String pluginId, FooterActionDefinition action) {
	}

	/**
	 * Associação interna entre uma contribuição de cabeçalho adaptada, o plugin
	 * que a contribuiu e o objeto original criado pela fábrica (para descarte).
	 */
	private record HeaderContributionEntry(String id, String pluginId, Component component,
			int order, Object created, Consumer<Object> disposer) {
	}

	/** Contribuições de cabeçalho atualmente registradas, com seus disposers. */
	private final List<HeaderContributionEntry> headerContributions = new ArrayList<>();
	
	/** Componente do menu lateral de navegação. */
	CustomSideMenu sideMenu;
	/** Itens de menu atualmente carregados para o menu lateral. */
	List<ItemMenu> itens = new ArrayList<ItemMenu>();
	/** Último item de menu selecionado pelo usuário. */
	ItemMenu lastItemMenu;
	
	/**
	 * Cria o painel raiz aplicando o Look &amp; Feel pela classe informada e
	 * construindo a casca da aplicação.
	 *
	 * <p>Como {@link #updateAll(Class)} delega para {@link #updateAll(String)},
	 * exceções são capturadas e impressas para não impedir a inicialização da
	 * janela. Deve ser chamado na EDT.</p>
	 *
	 * @param classLook classe do Look &amp; Feel a aplicar (ex.: FlatLaf)
	 */
	public JPanelApp(Class<?> classLook) {
		try {
			log.trace("constructio JPanelApp");
			updateAll(classLook);
			
			
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
	
	/**
	 * Cria o painel raiz aplicando o Look &amp; Feel pelo nome de classe informado e
	 * construindo a casca da aplicação. Falhas são capturadas e impressas na saída
	 * de erro. Deve ser chamado na EDT.
	 *
	 * @param classLook nome completo da classe do Look &amp; Feel
	 */
	public JPanelApp(String classLook) {
		try {
			updateAll(classLook);
			
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
	
    /**
     * Define o texto exibido no cabeçalho padrão.
     *
     * @param text novo texto (nulo ou em branco restaura o padrão)
     */
    public void setHeaderText(String text) {
        if (headerPanel != null) {
            headerPanel.setText(text);
        }
    }

    /**
     * Retorna o texto atual do cabeçalho.
     *
     * @return o texto do cabeçalho ou {@link HeaderBar#DEFAULT_TEXT} se o cabeçalho
     *         ainda não foi construído
     */
    public String getHeaderText() {
        return headerPanel != null ? headerPanel.getText() : HeaderBar.DEFAULT_TEXT;
    }

    /**
     * Define se o menu lateral inicia/está expandido e repassa o estado ao
     * componente do menu, se já existir.
     *
     * @param expanded {@code true} para expandir o menu
     */
    public void setSideMenuExpanded(boolean expanded) {
        this.sideMenuExpanded = expanded;
        if (sideMenu != null) {
            sideMenu.setExpanded(expanded);
        }
    }

    /**
     * Informa se o menu lateral está expandido.
     *
     * @return {@code true} quando o menu está expandido
     */
    public boolean isSideMenuExpanded() {
        return sideMenuExpanded;
    }

    /**
     * Configura o modo de largura do menu lateral (automático pelo conteúdo ou
     * largura fixa) e o repassa ao componente do menu.
     *
     * @param autoWidth {@code true} para calcular a largura pelo conteúdo
     * @param width largura fixa em pixels usada quando {@code autoWidth} é
     *        {@code false}
     */
    public void configureSideMenuWidth(boolean autoWidth, int width) {
        this.sideMenuAutoWidth = autoWidth;
        this.sideMenuWidth = width;
        if (sideMenu != null) {
            sideMenu.setWidthMode(autoWidth, width);
        }
    }

    /**
     * Informa se o menu lateral está em modo de largura automática.
     *
     * @return {@code true} se a largura é calculada pelo conteúdo
     */
    public boolean isSideMenuAutoWidth() {
        return sideMenuAutoWidth;
    }

    /**
     * Retorna a largura configurada para o menu lateral.
     *
     * @return largura em pixels
     */
    public int getSideMenuWidth() {
        return sideMenuWidth;
    }

    /**
     * Registra um listener notificado sempre que o usuário expandir ou recolher o
     * menu lateral.
     *
     * @param listener consumidor que recebe o novo estado (pode ser {@code null})
     */
    public void setSideMenuToggleListener(Consumer<Boolean> listener) {
        this.sideMenuToggleListener = listener;
    }

    /**
     * Define o host raiz da aplicação, repassado ao {@link FooterBar} para que
     * ações de rodapé possam acessar os serviços do host.
     *
     * @param controllerRoot host raiz (normalmente o {@code AppController})
     */
    public void setControllerRoot(UiHost controllerRoot) {
        this.controllerRoot = controllerRoot;
    }

    /**
     * Define o barramento de eventos compartilhado com menus, rodapé e painéis.
     *
     * @param eventBus barramento de eventos (ignorado se {@code null})
     */
    public void setEventBus(EventBus eventBus) {
        if (eventBus != null) {
            this.eventBus = eventBus;
            if (sideMenu != null) {
                sideMenu.setEventBus(eventBus);
            }
            if (footerBar != null) {
                footerBar.setEventBus(eventBus);
            }
        }
    }

    /**
     * Adiciona uma ação ao rodapé sem associação a plugin.
     *
     * @param action definição da ação de rodapé
     */
    public void addFooterAction(FooterActionDefinition action) {
        addFooterAction(action, null);
    }

    /**
     * Adiciona uma ação ao rodapé delegando ao {@link FooterBar}.
     *
     * @param action definição da ação de rodapé
     * @param pluginId plugin de origem (pode ser {@code null})
     */
    public void addFooterAction(FooterActionDefinition action, String pluginId) {
        if (action == null) {
            return;
        }
        footerActionRegistrations.removeIf(entry -> Objects.equals(entry.id(), action.id()));
        footerActionRegistrations.add(new FooterActionRegistration(action.id(), pluginId, action));
        if (footerBar != null) {
            footerBar.addFooterAction(action, pluginId);
        }
    }

    /**
     * Remove uma ação do rodapé pelo identificador.
     *
     * @param id identificador da ação
     */
    public void removeFooterAction(String id) {
        footerActionRegistrations.removeIf(entry -> Objects.equals(entry.id(), id));
        if (footerBar != null) {
            footerBar.removeFooterAction(id);
        }
    }

    /**
     * Remove do rodapé as ações contribuídas por um plugin.
     *
     * @param pluginId identificador do plugin
     */
    public void removeFooterActionsByPlugin(String pluginId) {
        footerActionRegistrations.removeIf(entry -> Objects.equals(entry.pluginId(), pluginId));
        if (footerBar != null) {
            footerBar.removeFooterActionsByPlugin(pluginId);
        }
    }

    /**
     * Adiciona uma contribuição de plugin ao lado direito do cabeçalho.
     *
     * <p>O objeto devolvido pela fábrica da definição é adaptado para Swing:
     * {@link JPanel} é usado diretamente; outro {@link Component} é embrulhado em
     * um {@link JPanel} transparente; outros tipos (incluindo {@code null}) são
     * registrados em log como ignorados. O objeto original e o disposer opcional
     * são guardados para descarte ao remover a contribuição. Executado na EDT de
     * forma síncrona.</p>
     *
     * @param definition definição da contribuição (ignorada se {@code null})
     * @param pluginId plugin de origem (pode ser {@code null})
     */
    public void addHeaderContribution(HeaderContributionDefinition definition, String pluginId) {
        if (definition == null) {
            return;
        }
        runOnEdtSync(() -> {
            Object created;
            try {
                created = definition.factory().get();
            } catch (RuntimeException e) {
                log.error("Erro ao criar contribuição de cabeçalho '{}' do plugin '{}'", definition.id(),
                        pluginId, e);
                return;
            }
            Component adapted = adaptHeaderContribution(created, definition.id(), pluginId);
            if (adapted == null) {
                return;
            }
            HeaderContributionEntry previous = null;
            for (Iterator<HeaderContributionEntry> iterator = headerContributions.iterator(); iterator.hasNext();) {
                HeaderContributionEntry entry = iterator.next();
                if (definition.id().equals(entry.id())) {
                    previous = entry;
                    iterator.remove();
                }
            }
            if (previous != null) {
                disposeHeaderContribution(previous);
            }
            headerContributions.add(new HeaderContributionEntry(definition.id(), pluginId, adapted,
                    definition.order(), created, definition.disposer()));
            if (headerPanel != null) {
                headerPanel.addContribution(definition.id(), pluginId, adapted, definition.order());
            }
        });
    }

    /**
     * Remove do cabeçalho todas as contribuições de um plugin, invocando os
     * disposers correspondentes (com tratamento de exceções e log). Executado na
     * EDT de forma síncrona.
     *
     * @param pluginId identificador do plugin (ignorado se {@code null})
     */
    public void removeHeaderContributionsByPlugin(String pluginId) {
        if (pluginId == null) {
            return;
        }
        runOnEdtSync(() -> {
            List<HeaderContributionEntry> removed = new ArrayList<>();
            for (Iterator<HeaderContributionEntry> iterator = headerContributions.iterator(); iterator.hasNext();) {
                HeaderContributionEntry entry = iterator.next();
                if (pluginId.equals(entry.pluginId())) {
                    removed.add(entry);
                    iterator.remove();
                }
            }
            if (headerPanel != null) {
                headerPanel.removeContributionsByPlugin(pluginId);
            }
            for (HeaderContributionEntry entry : removed) {
                disposeHeaderContribution(entry);
            }
        });
    }

    /**
     * Adapta o objeto criado pela fábrica de uma contribuição de cabeçalho para
     * um componente Swing.
     *
     * @param created objeto devolvido pela fábrica
     * @param id identificador da contribuição (para log)
     * @param pluginId plugin de origem (para log)
     * @return componente adaptado ou {@code null} se o tipo não for suportado
     */
    private static Component adaptHeaderContribution(Object created, String id, String pluginId) {
        if (created instanceof JPanel panel) {
            return panel;
        }
        if (created instanceof Component component) {
            JPanel holder = new JPanel();
            holder.setOpaque(false);
            holder.add(component);
            return holder;
        }
        log.warn("Contribuição de cabeçalho '{}' do plugin '{}' ignorada: tipo não suportado ({})", id, pluginId,
                created == null ? "null" : created.getClass().getName());
        return null;
    }

    /**
     * Invoca o disposer de uma contribuição de cabeçalho, capturando exceções
     * para não interromper a remoção das demais.
     *
     * @param entry contribuição removida
     */
    private void disposeHeaderContribution(HeaderContributionEntry entry) {
        Consumer<Object> disposer = entry.disposer();
        if (disposer == null) {
            return;
        }
        try {
            disposer.accept(entry.created());
        } catch (RuntimeException e) {
            log.error("Erro ao descartar contribuição de cabeçalho '{}' do plugin '{}'", entry.id(),
                    entry.pluginId(), e);
        }
    }

    /**
     * Solicita ao rodapé que recalcule e repinte suas ações.
     */
    public void refreshFooterActions() {
        if (footerBar != null) {
            footerBar.refreshFooterActions();
        }
    }

    /**
     * Retorna o popup de ação de rodapé atualmente aberto, quando houver.
     *
     * @return o popup aberto ou {@code null}
     */
    JPopupMenu getOpenFooterPopup() {
        return footerBar == null ? null : footerBar.getOpenFooterPopup();
    }

    /**
     * Interpola linearmente duas cores, com saturação em 255.
     *
     * @param base cor de fundo
     * @param accent cor de destaque
     * @param ratio proporção do destaque (0.0 a 1.0)
     * @return nova cor resultante da mistura
     */
    private static Color blend(Color base, Color accent, float ratio) {
        float inverse = 1f - ratio;
        int red = Math.round(base.getRed() * inverse + accent.getRed() * ratio);
        int green = Math.round(base.getGreen() * inverse + accent.getGreen() * ratio);
        int blue = Math.round(base.getBlue() * inverse + accent.getBlue() * ratio);
        return new Color(Math.min(255, red), Math.min(255, green), Math.min(255, blue));
    }

    /**
     * Executa a tarefa na EDT: diretamente se já estiver nela, ou via
     * {@link SwingUtilities#invokeLater(Runnable)} caso contrário.
     *
     * @param task tarefa a executar
     */
    private static void runOnEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        } else {
            SwingUtilities.invokeLater(task);
        }
    }

    /**
     * Executa a tarefa na EDT de forma síncrona: diretamente se já estiver nela, ou
     * com {@link SwingUtilities#invokeAndWait(Runnable)} caso contrário. Exceções
     * runtime da tarefa são relançadas no thread chamador; a interrupção restaura o
     * flag de interrupção do thread.
     *
     * @param task tarefa a executar
     * @throws IllegalStateException se a tarefa lançar uma exceção verificada
     */
    private static void runOnEdtSync(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
            return;
        }
        try {
            SwingUtilities.invokeAndWait(task);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException(cause);
        }
    }

    /**
     * Define o listener que recebe notificações de mudanças dos painéis laterais.
     *
     * @param listener listener (pode ser {@code null})
     */
    public void setSidePanelListener(SidePanelListener listener) {
        this.sidePanelListener = listener;
    }

    /**
     * Registra um painel lateral e o renderiza.
     *
     * <p>Executado na EDT. Um painel com o mesmo id é previamente removido; o novo
     * {@link SidePanelHost.Entry} é adicionado ao {@link SidePanelHost}, a lista é
     * ordenada e a UI é reconstruída. Na primeira exibição o conteúdo do painel é
     * substituído por {@code panelContent}, se fornecido.</p>
     *
     * @param definition definição declarativa do painel (ignorada se nula ou sem id)
     * @param pluginId plugin de origem (pode ser {@code null})
     * @param panelContent painel de conteúdo inicial (pode ser {@code null})
     */
    public void addSidePanel(SidePanelDefinition definition, String pluginId, JPanel panelContent) {
        if (definition == null || definition.id() == null || definition.id().isBlank()) {
            return;
        }
        runOnEdtSync(() -> {
            removeSidePanelInternal(definition.id());
            sidePanelHost.add(new SidePanelHost.Entry(definition.id(), pluginId, definition,
                    panelContent != null ? panelContent : new JPanel(), SIDE_PANEL_DEFAULT_WIDTH));
            sortSidePanelEntries();
            renderSidePanel();
        });
    }

    /**
     * Define o painel de conteúdo exibido dentro de um painel lateral registrado e
     * re-renderiza. Executado na EDT.
     *
     * @param id identificador do painel lateral (ignorado se {@code null})
     * @param panelContent conteúdo a exibir (se {@code null}, usa um painel vazio)
     */
    public void setSidePanelContent(String id, JPanel panelContent) {
        if (id == null) {
            return;
        }
        runOnEdtSync(() -> {
            SidePanelHost.Entry entry = findSidePanel(id);
            if (entry == null) {
                return;
            }
            entry.contentPanel = panelContent != null ? panelContent : new JPanel();
            renderSidePanel();
        });
    }

    /**
     * Remove um painel lateral pelo id, re-renderizando e notificando o listener
     * quando necessário. Executado na EDT.
     *
     * @param id identificador do painel (ignorado se {@code null})
     */
    public void removeSidePanel(String id) {
        if (id == null) {
            return;
        }
        runOnEdtSync(() -> removeSidePanelInternal(id));
    }

    /**
     * Remove todos os painéis laterais associados ao plugin informado. Executado na
     * EDT.
     *
     * @param pluginId identificador do plugin (ignorado se {@code null})
     */
    public void removeSidePanelsByPlugin(String pluginId) {
        if (pluginId == null) {
            return;
        }
        runOnEdtSync(() -> {
            List<String> ids = new ArrayList<>();
            for (SidePanelHost.Entry entry : sidePanelHost.entries()) {
                if (pluginId.equals(entry.pluginId)) {
                    ids.add(entry.id);
                }
            }
            for (String id : ids) {
                removeSidePanelInternal(id);
            }
        });
    }

    /**
     * Informa se um painel lateral com o id está registrado.
     *
     * @param id identificador procurado
     * @return {@code true} se registrado
     */
    public boolean hasSidePanel(String id) {
        return findSidePanel(id) != null;
    }

    /**
     * Aplica estado persistido (largura e recolhimento) a um painel lateral e
     * re-renderiza. Executado na EDT.
     *
     * @param id identificador do painel
     * @param width largura salva em pixels, ou {@code null}/não positiva para manter
     *        a atual
     * @param collapsed estado recolhido desejado (só efetivo se o painel for
     *        recolhível)
     */
    public void applySidePanelState(String id, Integer width, boolean collapsed) {
        runOnEdtSync(() -> {
            SidePanelHost.Entry entry = findSidePanel(id);
            if (entry == null) {
                return;
            }
            if (width != null && width > 0) {
                entry.width = width;
            }
            entry.collapsed = collapsed && entry.definition.collapsible();
            renderSidePanel();
        });
    }

    /**
     * Define a largura do painel lateral, aplicando limites mínimos e máximos. Se o
     * painel for o ativo no modo DOCKED, ajusta a divisória sem re-renderizar; caso
     * contrário, re-renderiza. Notifica a mudança de largura quando o valor efetivo
     * mudou. Executado na EDT.
     *
     * @param id identificador do painel
     * @param width largura desejada em pixels
     */
    public void setSidePanelWidth(String id, int width) {
        runOnEdtSync(() -> {
            SidePanelHost.Entry entry = findSidePanel(id);
            if (entry == null) {
                return;
            }
            int clamped = clampSidePanelWidth(entry, width);
            boolean changed = clamped != entry.width;
            entry.width = clamped;
            if (id.equals(sidePanelHost.activeId())) {
                if (sidePanelSplit != null) {
                    applyDockedDividerPosition(entry, false);
                } else {
                    renderSidePanel();
                }
            }
            if (changed) {
                fireSidePanelWidthChanged(id, clamped);
            }
        });
    }

    /**
     * Retorna a largura efetiva (limitada) de um painel lateral.
     *
     * @param id identificador do painel
     * @return largura em pixels, ou 0 se o painel não existir
     */
    public int getSidePanelWidth(String id) {
        SidePanelHost.Entry entry = findSidePanel(id);
        return entry == null ? 0 : clampSidePanelWidth(entry, entry.width);
    }

    /**
     * Retorna a largura ocupada pelo painel lateral ativo, considerando que um
     * painel recolhido ocupa a largura da faixa lateral.
     *
     * @return largura em pixels, ou 0 se não houver painel ativo
     */
    public int getActiveSidePanelWidth() {
        SidePanelHost.Entry entry = activeSidePanelEntry();
        if (entry == null) {
            return 0;
        }
        return entry.collapsed ? SIDE_PANEL_STRIP_WIDTH : clampSidePanelWidth(entry, entry.width);
    }

    /**
     * Abre um painel lateral pelo id, expandindo-o caso já seja o ativo recolhido.
     * Executado na EDT.
     *
     * @param id identificador do painel (ignorado se {@code null})
     */
    public void openSidePanel(String id) {
        if (id == null) {
            return;
        }
        runOnEdtSync(() -> openSidePanelInternal(id));
    }

    /**
     * Fecha o painel lateral ativo, se houver. Executado na EDT.
     */
    public void closeSidePanel() {
        runOnEdtSync(() -> {
            if (sidePanelHost.activeId() != null) {
                changeSidePanelState(null, false);
            }
        });
    }

    /**
     * Alterna o painel lateral: fecha-o se já for o ativo ou abre-o caso contrário.
     * Executado na EDT.
     *
     * @param id identificador do painel (ignorado se {@code null})
     */
    public void toggleSidePanel(String id) {
        if (id == null) {
            return;
        }
        runOnEdtSync(() -> {
            if (id.equals(sidePanelHost.activeId())) {
                changeSidePanelState(null, false);
            } else {
                openSidePanelInternal(id);
            }
        });
    }

    /**
     * Recolhe o painel lateral ativo, quando recolhível. Executado na EDT.
     */
    public void collapseSidePanel() {
        runOnEdtSync(() -> {
            SidePanelHost.Entry entry = activeSidePanelEntry();
            if (entry == null || !entry.definition.collapsible() || entry.collapsed) {
                return;
            }
            changeSidePanelState(entry.id, true);
        });
    }

    /**
     * Expande o painel lateral ativo, quando recolhido. Executado na EDT.
     */
    public void expandSidePanel() {
        runOnEdtSync(() -> {
            SidePanelHost.Entry entry = activeSidePanelEntry();
            if (entry == null || !entry.collapsed) {
                return;
            }
            changeSidePanelState(entry.id, false);
        });
    }

    /**
     * Informa se existe um painel lateral ativo.
     *
     * @return {@code true} se houver painel ativo
     */
    public boolean isSidePanelOpen() {
        return activeSidePanelEntry() != null;
    }

    /**
     * Informa se o painel lateral ativo está recolhido.
     *
     * @return {@code true} se houver painel ativo recolhido
     */
    public boolean isSidePanelCollapsed() {
        SidePanelHost.Entry entry = activeSidePanelEntry();
        return entry != null && entry.collapsed;
    }

    /**
     * Informa se o painel lateral ativo pode ser recolhido.
     *
     * @return {@code true} se o painel ativo for recolhível
     */
    public boolean isSidePanelCollapsible() {
        SidePanelHost.Entry entry = activeSidePanelEntry();
        return entry != null && entry.definition.collapsible();
    }

    /**
     * Retorna o id do painel lateral ativo.
     *
     * @return o id ativo, ou {@code null}
     */
    public String getActiveSidePanelId() {
        return sidePanelHost.activeId();
    }

    /**
     * Retorna o modo (DOCKED/OVERLAY) do painel lateral ativo.
     *
     * @return o modo do painel ativo, ou {@code null} se nenhum estiver aberto
     */
    public SidePanelMode getActiveSidePanelMode() {
        SidePanelHost.Entry entry = activeSidePanelEntry();
        return entry == null ? null : entry.definition.mode();
    }

    /**
     * Expõe o {@code JSplitPane} do painel DOCKED ativo para uso em testes de
     * pacote.
     *
     * @return o divisor atual, ou {@code null}
     */
    JSplitPane getSidePanelSplitPane() {
        return sidePanelSplit;
    }

    /**
     * Expõe o workspace de camadas para uso em testes de pacote.
     *
     * @return o {@link SidePanelWorkspace}
     */
    SidePanelWorkspace getWorkspace() {
        return workspace;
    }

    /**
     * Expõe o host de conteúdo central para uso em testes de pacote.
     *
     * @return o {@link ContentHost}
     */
    JPanel getContentPanel() {
        return contentPanel;
    }

    /**
     * Abre um painel sem despachar para a EDT (uso interno, já na EDT). Se o painel
     * já estiver ativo e recolhido, o expande; caso contrário apenas o torna ativo.
     *
     * @param id identificador do painel
     */
    private void openSidePanelInternal(String id) {
        SidePanelHost.Entry entry = findSidePanel(id);
        if (entry == null) {
            return;
        }
        boolean collapsed = entry.collapsed;
        if (id.equals(sidePanelHost.activeId()) && entry.collapsed) {
            collapsed = false;
        }
        changeSidePanelState(id, collapsed);
    }

    /**
     * Núcleo da máquina de estados dos painéis laterais: aplica o novo painel ativo
     * e estado recolhido, re-renderiza e dispara os callbacks adequados
     * ({@code shown}, {@code hidden}, {@code openChanged},
     * {@code collapsedChanged}) comparando o estado anterior com o novo.
     *
     * @param newId id do painel a ativar, ou {@code null} para fechar o atual
     * @param newCollapsed estado recolhido desejado para o novo painel ativo
     */
    private void changeSidePanelState(String newId, boolean newCollapsed) {
        SidePanelHost.Entry oldEntry = activeSidePanelEntry();
        String oldId = sidePanelHost.activeId();
        boolean oldCollapsed = oldEntry != null && oldEntry.collapsed;
        boolean oldVisible = oldEntry != null && !oldCollapsed;
        SidePanelHost.Entry newEntry = newId == null ? null : findSidePanel(newId);
        if (newId != null && newEntry == null) {
            return;
        }
        boolean collapsed = newEntry != null && newCollapsed && newEntry.definition.collapsible();
        if (newEntry != null) {
            newEntry.collapsed = collapsed;
        }
        sidePanelHost.setActive(newEntry == null ? null : newEntry.id);
        boolean newVisible = newEntry != null && !collapsed;
        renderSidePanel();

        if (oldVisible && (newEntry == null || !Objects.equals(newEntry.id, oldId) || collapsed)) {
            fireSidePanelHidden(oldId);
        }
        if (newVisible && (!oldVisible || !Objects.equals(newEntry.id, oldId))) {
            fireSidePanelShown(newEntry.id);
        }
        if (!Objects.equals(oldId, sidePanelHost.activeId())) {
            fireSidePanelOpenChanged(sidePanelHost.activeId());
        }
        if (newEntry != null && Objects.equals(oldId, sidePanelHost.activeId()) && oldCollapsed != collapsed) {
            fireSidePanelCollapsedChanged(collapsed);
        }
    }

    /**
     * Remove um painel do estado e da UI (uso interno, já na EDT), disparando
     * {@code hidden} e {@code openChanged} quando aplicável.
     *
     * @param id identificador do painel
     * @return {@code true} se o painel existia e foi removido
     */
    private boolean removeSidePanelInternal(String id) {
        SidePanelHost.Entry entry = findSidePanel(id);
        if (entry == null) {
            return false;
        }
        boolean wasActive = entry.id.equals(sidePanelHost.activeId());
        boolean wasVisible = wasActive && !entry.collapsed;
        sidePanelHost.remove(entry.id);
        renderSidePanel();
        if (wasVisible) {
            fireSidePanelHidden(entry.id);
        }
        if (wasActive) {
            fireSidePanelOpenChanged(null);
        }
        return true;
    }

    /**
     * Procura um painel lateral registrado.
     *
     * @param id identificador procurado
     * @return o registro ou {@code null}
     */
    private SidePanelHost.Entry findSidePanel(String id) {
        return sidePanelHost.find(id);
    }

    /**
     * Retorna o registro do painel lateral ativo.
     *
     * @return o painel ativo ou {@code null}
     */
    private SidePanelHost.Entry activeSidePanelEntry() {
        return sidePanelHost.active();
    }

    /**
     * Ordena os painéis laterais pelo {@link SidePanelHost#sort()}.
     */
    private void sortSidePanelEntries() {
        sidePanelHost.sort();
    }

    /**
     * Retorna os painéis laterais no modo DOCKED, na ordem atual.
     *
     * @return lista de painéis ancorados
     */
    private List<SidePanelHost.Entry> dockedSidePanelEntries() {
        return sidePanelHost.docked();
    }

    /**
     * Limita a largura desejada aos valores mínimo e máximo permitidos pela
     * definição do painel. Quando a definição não informa limites, usa
     * {@code SIDE_PANEL_DEFAULT_MIN_WIDTH} como mínimo e metade da largura da janela
     * como máximo.
     *
     * @param entry registro do painel
     * @param desired largura desejada em pixels
     * @return largura efetiva dentro dos limites
     */
    private int clampSidePanelWidth(SidePanelHost.Entry entry, int desired) {
        int min = entry.definition.minWidth() > 0 ? entry.definition.minWidth() : SIDE_PANEL_DEFAULT_MIN_WIDTH;
        int windowWidth = availableWindowWidth();
        int rawMax = entry.definition.maxWidth() > 0 ? entry.definition.maxWidth() : windowWidth / 2;
        int max = Math.max(min, rawMax);
        return Math.max(min, Math.min(max, desired));
    }

    /**
     * Estima a largura disponível da janela para cálculo de larguras máximas.
     *
     * @return largura do painel, do workspace ou um valor de fallback (1024)
     */
    private int availableWindowWidth() {
        if (getWidth() > 0) {
            return getWidth();
        }
        if (workspace != null && workspace.getWidth() > 0) {
            return workspace.getWidth();
        }
        return SIDE_PANEL_FALLBACK_WINDOW_WIDTH;
    }

    /**
     * Reconstrói as camadas do {@link SidePanelWorkspace} conforme o painel lateral
     * ativo: sem painel apenas o conteúdo central; DOCKED recolhido usa conteúdo +
     * faixa lateral; DOCKED expandido usa {@code JSplitPane}; OVERLAY usa a camada
     * superior ancorada à direita. Executado na EDT.
     */
    private void renderSidePanel() {
        if (workspace == null) {
            return;
        }
        JPanel baseLayer = workspace.getBaseLayer();
        JPanel overlayLayer = workspace.getOverlayLayer();
        if (sidePanelSplit != null) {
            sidePanelSplit.removeAll();
            baseLayer.remove(sidePanelSplit);
            sidePanelSplit = null;
        }
        sidePanelDockContainer = null;
        sidePanelStripContainer = null;
        baseLayer.removeAll();
        overlayLayer.removeAll();
        overlayLayer.setVisible(false);

        SidePanelHost.Entry active = activeSidePanelEntry();
        if (active == null) {
            baseLayer.add(contentPanel, BorderLayout.CENTER);
        } else if (active.definition.mode() == SidePanelMode.DOCKED) {
            if (active.collapsed) {
                baseLayer.add(contentPanel, BorderLayout.CENTER);
                sidePanelStripContainer = createSidePanelStrip(active);
                baseLayer.add(sidePanelStripContainer, BorderLayout.EAST);
            } else {
                JPanel dock = createSidePanelDock(active);
                sidePanelDockContainer = dock;
                sidePanelSplit = createDockedSplit(active, dock);
                baseLayer.add(sidePanelSplit, BorderLayout.CENTER);
                applyDockedDividerPosition(active, true);
            }
        } else {
            baseLayer.add(contentPanel, BorderLayout.CENTER);
            JPanel overlay;
            if (active.collapsed) {
                overlay = createSidePanelStrip(active);
                sidePanelStripContainer = overlay;
            } else {
                JPanel dock = createSidePanelDock(active);
                sidePanelDockContainer = dock;
                overlay = createOverlayWithResizeHandle(active, dock);
            }
            overlayLayer.add(overlay, BorderLayout.CENTER);
            workspace.setOverlayWidth(active.collapsed ? SIDE_PANEL_STRIP_WIDTH
                    : clampSidePanelWidth(active, active.width));
            overlayLayer.setVisible(true);
        }
        baseLayer.revalidate();
        baseLayer.repaint();
        overlayLayer.revalidate();
        overlayLayer.repaint();
        workspace.revalidate();
        workspace.repaint();
    }

    /**
     * Envolve o painel OVERLAY com um puxador na borda esquerda que permite
     * redimensioná-lo arrastando com o mouse.
     *
     * @param entry registro do painel lateral ativo
     * @param dock painel visual já montado
     * @return contêiner do overlay com o puxador à esquerda
     */
    private JPanel createOverlayWithResizeHandle(SidePanelHost.Entry entry, JPanel dock) {
        JPanel overlay = new JPanel(new BorderLayout());
        overlay.setOpaque(false);

        JPanel handle = new JPanel();
        handle.setName("sidePanelResizeHandle");
        handle.setOpaque(true);
        handle.setBackground(sidePanelBorderColor());
        handle.setPreferredSize(new Dimension(SIDE_PANEL_DIVIDER_SIZE, 0));
        handle.setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
        handle.setToolTipText("Arraste para redimensionar o painel");

        MouseAdapter resizeHandler = new MouseAdapter() {
            private int startX;
            private int startWidth;
            private boolean dragging;

            /**
             * Inicia o redimensionamento ao pressionar o botão esquerdo no puxador.
             *
             * @param e evento de mouse
             */
            @Override
            public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                SidePanelHost.Entry active = activeSidePanelEntry();
                if (active == null || !entry.id.equals(active.id) || active.collapsed) {
                    return;
                }
                startX = e.getXOnScreen();
                startWidth = clampSidePanelWidth(active, active.width);
                dragging = true;
            }

            /**
             * Atualiza a largura do overlay durante o arraste.
             *
             * @param e evento de mouse
             */
            @Override
            public void mouseDragged(MouseEvent e) {
                if (!dragging) {
                    return;
                }
                SidePanelHost.Entry active = activeSidePanelEntry();
                if (active == null || !entry.id.equals(active.id) || active.collapsed) {
                    dragging = false;
                    return;
                }
                int delta = startX - e.getXOnScreen();
                int newWidth = clampSidePanelWidth(active, startWidth + delta);
                if (newWidth != active.width) {
                    active.width = newWidth;
                    if (sidePanelDockContainer != null) {
                        sidePanelDockContainer.setPreferredSize(new Dimension(newWidth, 0));
                    }
                    workspace.setOverlayWidth(newWidth);
                }
            }

            /**
             * Conclui o redimensionamento e notifica a nova largura para persistência.
             *
             * @param e evento de mouse
             */
            @Override
            public void mouseReleased(MouseEvent e) {
                if (!dragging) {
                    return;
                }
                dragging = false;
                SidePanelHost.Entry active = activeSidePanelEntry();
                if (active != null && entry.id.equals(active.id) && active.width != startWidth) {
                    fireSidePanelWidthChanged(active.id, active.width);
                }
            }
        };
        handle.addMouseListener(resizeHandler);
        handle.addMouseMotionListener(resizeHandler);

        overlay.add(handle, BorderLayout.WEST);
        overlay.add(dock, BorderLayout.CENTER);
        return overlay;
    }

    /**
     * Cria o {@code JSplitPane} que separa o conteúdo central do painel DOCKED,
     * registrando um listener para persistir a largura quando a divisória se move.
     *
     * @param entry registro do painel lateral
     * @param dock painel já montado com cabeçalho/abas/conteúdo
     * @return o divisor configurado
     */
    private JSplitPane createDockedSplit(SidePanelHost.Entry entry, JPanel dock) {
        int width = clampSidePanelWidth(entry, entry.width);
        dock.setPreferredSize(new Dimension(width, 0));
        dock.setMinimumSize(new Dimension(SIDE_PANEL_STRIP_WIDTH, 0));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, contentPanel, dock);
        split.setResizeWeight(1.0);
        split.setContinuousLayout(true);
        split.setBorder(null);
        split.setDividerSize(SIDE_PANEL_DIVIDER_SIZE);
        split.setOneTouchExpandable(false);
        split.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, evt -> onSidePanelDividerMoved());
        return split;
    }

    /**
     * Calcula e aplica a posição da divisória para que o painel DOCKED ocupe a
     * largura configurada. Se o workspace ainda não tiver largura, reagenda a
     * aplicação via {@link SwingUtilities#invokeLater(Runnable)}. Usa a flag
     * {@code adjustingSidePanelDivider} para evitar loops com o listener da
     * divisória.
     *
     * @param entry registro do painel (pode ser {@code null})
     * @param updateEntryWidth se {@code true}, atualiza a largura armazenada no
     *        registro
     */
    private void applyDockedDividerPosition(SidePanelHost.Entry entry, boolean updateEntryWidth) {
        if (sidePanelSplit == null || entry == null) {
            return;
        }
        int width = clampSidePanelWidth(entry, entry.width);
        int total = workspace != null ? workspace.getWidth() : 0;
        if (sidePanelDockContainer != null) {
            sidePanelDockContainer.setPreferredSize(new Dimension(width, 0));
        }
        if (total <= 0) {
            SwingUtilities.invokeLater(() -> {
                if (sidePanelSplit != null) {
                    applyDockedDividerPosition(entry, false);
                }
            });
            return;
        }
        int location = Math.max(0, total - width - sidePanelSplit.getDividerSize());
        boolean previous = adjustingSidePanelDivider;
        adjustingSidePanelDivider = true;
        try {
            sidePanelSplit.setDividerLocation(location);
        } finally {
            adjustingSidePanelDivider = previous;
        }
        if (updateEntryWidth) {
            entry.width = width;
        }
    }

    /**
     * Callback executado quando o usuário arrasta a divisória do painel DOCKED:
     * recalcula a largura, reaplica limites se necessário e notifica a mudança de
     * largura.
     */
    private void onSidePanelDividerMoved() {
        if (adjustingSidePanelDivider || sidePanelSplit == null) {
            return;
        }
        SidePanelHost.Entry active = activeSidePanelEntry();
        if (active == null || active.definition.mode() != SidePanelMode.DOCKED || active.collapsed) {
            return;
        }
        int total = workspace != null ? workspace.getWidth() : 0;
        if (total <= 0) {
            return;
        }
        int location = sidePanelSplit.getDividerLocation();
        int rawWidth = total - location - sidePanelSplit.getDividerSize();
        int clamped = clampSidePanelWidth(active, rawWidth);
        if (clamped != rawWidth) {
            boolean previous = adjustingSidePanelDivider;
            adjustingSidePanelDivider = true;
            try {
                sidePanelSplit.setDividerLocation(
                        Math.max(0, total - clamped - sidePanelSplit.getDividerSize()));
            } finally {
                adjustingSidePanelDivider = previous;
            }
        }
        if (clamped != active.width) {
            active.width = clamped;
            if (sidePanelDockContainer != null) {
                sidePanelDockContainer.setPreferredSize(new Dimension(clamped, 0));
            }
            fireSidePanelWidthChanged(active.id, clamped);
        }
    }

    /**
     * Monta o painel visual de um painel lateral expandido: cabeçalho com título e
     * botões de recolher/fechar, barra de abas (quando há mais de um DOCKED) e o
     * conteúdo do controller.
     *
     * @param active painel lateral ativo
     * @return o painel montado
     */
    private JPanel createSidePanelDock(SidePanelHost.Entry active) {
        JPanel dock = new JPanel(new BorderLayout());
        dock.setOpaque(true);
        dock.setBackground(sidePanelBackground());
        dock.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, sidePanelBorderColor()));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(createSidePanelHeader(active), BorderLayout.NORTH);
        List<SidePanelHost.Entry> docked = dockedSidePanelEntries();
        if (docked.size() > 1 && active.definition.mode() == SidePanelMode.DOCKED) {
            top.add(createSidePanelTabBar(active, docked), BorderLayout.SOUTH);
        }
        dock.add(top, BorderLayout.NORTH);

        JPanel contentHost = new JPanel(new BorderLayout());
        contentHost.setOpaque(false);
        if (active.contentPanel.getParent() != null) {
            active.contentPanel.getParent().remove(active.contentPanel);
        }
        contentHost.add(active.contentPanel, BorderLayout.CENTER);
        dock.add(contentHost, BorderLayout.CENTER);
        return dock;
    }

    /**
     * Cria o cabeçalho do painel lateral com ícone, título e os botões de recolher
     * (se recolhível) e fechar.
     *
     * @param active painel lateral ativo
     * @return o cabeçalho montado
     */
    private JPanel createSidePanelHeader(SidePanelHost.Entry active) {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 4));

        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        titlePanel.setOpaque(false);
        Icon icon = UiAdapters.icon(active.definition.iconDescription(), "FileView.fileIcon");
        if (icon != null) {
            titlePanel.add(new JLabel(icon));
        }
        JLabel titleLabel = new JLabel(sidePanelTitle(active));
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD));
        titlePanel.add(titleLabel);
        header.add(titlePanel, BorderLayout.WEST);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
        controls.setOpaque(false);
        if (active.definition.collapsible()) {
            JButton collapseButton = createSidePanelButton(
                    AppIcons.get(AppIcon.SIDEBAR_COLLAPSE, FOOTER_ICON_SIZE), "Recolher painel");
            collapseButton.addActionListener(e -> collapseSidePanel());
            controls.add(collapseButton);
        }
        JButton closeButton = createSidePanelButton(AppIcons.get(AppIcon.CLOSE, FOOTER_ICON_SIZE),
                "Fechar painel");
        closeButton.addActionListener(e -> closeSidePanel());
        controls.add(closeButton);
        header.add(controls, BorderLayout.EAST);
        return header;
    }

    /**
     * Cria a barra de abas com todos os painéis DOCKED, destacando o ativo; clicar
     * em uma aba abre o painel correspondente.
     *
     * @param active painel ativo
     * @param docked lista de painéis DOCKED
     * @return a barra de abas
     */
    private JPanel createSidePanelTabBar(SidePanelHost.Entry active, List<SidePanelHost.Entry> docked) {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 2));
        bar.setOpaque(false);
        for (SidePanelHost.Entry entry : docked) {
            JToggleButton tab = new JToggleButton(sidePanelTitle(entry));
            Icon icon = UiAdapters.icon(entry.definition.iconDescription(), "FileView.fileIcon");
            if (icon != null) {
                tab.setIcon(icon);
            }
            tab.setSelected(entry.id.equals(active.id));
            tab.setFocusable(false);
            tab.setToolTipText(sidePanelTitle(entry));
            tab.setName("sidePanelTab." + entry.id);
            tab.addActionListener(e -> openSidePanel(entry.id));
            bar.add(tab);
        }
        return bar;
    }

    /**
     * Cria a faixa lateral exibida quando o painel está recolhido; clicar no ícone
     * expande o painel.
     *
     * @param active painel lateral ativo
     * @return a faixa montada
     */
    private JPanel createSidePanelStrip(SidePanelHost.Entry active) {
        JPanel strip = new JPanel(new BorderLayout());
        strip.setOpaque(true);
        strip.setBackground(sidePanelBackground());
        strip.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, sidePanelBorderColor()));
        strip.setPreferredSize(new Dimension(SIDE_PANEL_STRIP_WIDTH, 0));
        strip.setMinimumSize(new Dimension(SIDE_PANEL_STRIP_WIDTH, 0));
        strip.setMaximumSize(new Dimension(SIDE_PANEL_STRIP_WIDTH, Integer.MAX_VALUE));

        Icon icon = UiAdapters.icon(active.definition.iconDescription(), "FileView.fileIcon");
        JLabel label = new JLabel(icon != null ? icon : AppIcons.get(AppIcon.PLUGINS, FOOTER_ICON_SIZE));
        label.setToolTipText(sidePanelTitle(active));
        label.setHorizontalAlignment(SwingConstants.CENTER);
        label.setCursor(new Cursor(Cursor.HAND_CURSOR));
        label.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        label.setName("sidePanelStrip");
        label.addMouseListener(new MouseAdapter() {
            /**
             * Expande o painel lateral ativo quando o usuário clica com o botão
             * esquerdo na faixa recolhida.
             *
             * @param e evento de mouse
             */
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    expandSidePanel();
                }
            }
        });
        strip.add(label, BorderLayout.NORTH);
        return strip;
    }

    /**
     * Cria um botão de ícone sem preenchimento para os controles do painel lateral.
     *
     * @param icon ícone do botão
     * @param tooltip dica de ferramenta
     * @return o botão configurado
     */
    private static JButton createSidePanelButton(Icon icon, String tooltip) {
        JButton button = new JButton(icon);
        button.setToolTipText(tooltip);
        button.setFocusable(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setOpaque(false);
        button.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return button;
    }

    /**
     * Retorna o título exibido para um painel lateral, usando o id como fallback
     * quando a definição não informa título.
     *
     * @param entry registro do painel
     * @return título não vazio
     */
    private static String sidePanelTitle(SidePanelHost.Entry entry) {
        String title = entry.definition.title();
        return title == null || title.isBlank() ? entry.id : title;
    }

    /**
     * Determina a cor de fundo do painel lateral a partir do Look &amp; Feel atual.
     *
     * @return cor de fundo (fallback {@link Color#LIGHT_GRAY})
     */
    private Color sidePanelBackground() {
        Color base = UIManager.getColor("Panel.background");
        if (base == null && contentPanel != null) {
            base = contentPanel.getBackground();
        }
        return base == null ? Color.LIGHT_GRAY : base;
    }

    /**
     * Calcula a cor da borda do painel lateral misturando o fundo com a cor de
     * texto do tema.
     *
     * @return cor da borda
     */
    private Color sidePanelBorderColor() {
        Color background = sidePanelBackground();
        Color foreground = UIManager.getColor("Label.foreground");
        if (foreground == null) {
            foreground = background.darker();
        }
        return blend(background, foreground, 0.18f);
    }

    /**
     * Notifica o listener registrado que um painel lateral foi exibido.
     *
     * @param id identificador do painel
     */
    private void fireSidePanelShown(String id) {
        if (sidePanelListener != null && id != null) {
            sidePanelListener.onSidePanelShown(id);
        }
    }

    /**
     * Notifica o listener registrado que um painel lateral foi ocultado.
     *
     * @param id identificador do painel
     */
    private void fireSidePanelHidden(String id) {
        if (sidePanelListener != null && id != null) {
            sidePanelListener.onSidePanelHidden(id);
        }
    }

    /**
     * Notifica o listener registrado que o painel ativo mudou.
     *
     * @param activeId id do painel ativo, ou {@code null}
     */
    private void fireSidePanelOpenChanged(String activeId) {
        if (sidePanelListener != null) {
            sidePanelListener.onSidePanelOpenChanged(activeId);
        }
    }

    /**
     * Notifica o listener registrado a mudança do estado recolhido.
     *
     * @param collapsed novo estado
     */
    private void fireSidePanelCollapsedChanged(boolean collapsed) {
        if (sidePanelListener != null) {
            sidePanelListener.onSidePanelCollapsedChanged(collapsed);
        }
    }

    /**
     * Notifica o listener registrado a mudança de largura de um painel.
     *
     * @param id identificador do painel
     * @param width nova largura em pixels
     */
    private void fireSidePanelWidthChanged(String id, int width) {
        if (sidePanelListener != null && id != null) {
            sidePanelListener.onSidePanelWidthChanged(id, width);
        }
    }
    
    /**
     * Registra um item de menu de primeiro nível com ordem padrão (0) e sem plugin.
     *
     * @param text texto do item
     * @param icon ícone do item
     * @param action ação executada no clique (recebe o {@code MenuItem} clicado)
     */
    public void addMenuItem(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action) {
    	addMenuItem(text, icon, action, 0, null);
    }
    
    /**
     * Registra um item de menu de primeiro nível na lista intermediária, com ordem
     * e plugin associado. Executado na EDT.
     *
     * @param text texto do item
     * @param icon ícone do item
     * @param action ação executada no clique
     * @param order chave de ordenação
     * @param pluginId plugin de origem (pode ser {@code null})
     */
    public void addMenuItem(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action, int order, String pluginId) {
    	runOnEdtSync(() -> {
    		ItemMenu item = new ItemMenu(text, icon, action, null);
    		item.setOrder(order);
    		item.setPluginId(pluginId);
    		itens.add(item);
    	});
    }
    
    /**
     * Registra um item de menu dentro de um grupo com ordem padrão (0) e sem
     * plugin.
     *
     * @param group texto do grupo (se {@code null}, cria item de primeiro nível)
     * @param text texto do sub-item
     * @param icon ícone do sub-item
     * @param action ação executada no clique
     */
    public void addMenuItem(String group, String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action) {
    	addMenuItem(group, text, icon, action, 0, null);
    }
    
    /**
     * Registra um sub-item dentro de um grupo (criando o grupo com ícone de pasta
     * se ainda não existir). Executado na EDT; aplica ordem e plugin ao sub-item.
     *
     * @param group texto do grupo (se {@code null}, delega ao item de primeiro
     *        nível)
     * @param text texto do sub-item
     * @param icon ícone do sub-item
     * @param action ação executada no clique
     * @param order chave de ordenação
     * @param pluginId plugin de origem (pode ser {@code null})
     */
    public void addMenuItem(String group, String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action, int order, String pluginId) {
    	runOnEdtSync(() -> {
    		if(group==null) {
    			addMenuItem(text, icon, action, order, pluginId);
    			return;
    		}
    		
    		ItemMenu item = null;
    		var op = itens.stream().filter(m->m.getText().equals(group)).findFirst();
    		if(op.isPresent()){
    			item = op.get();
    		}else {
    			item = new ItemMenu(group, AppIcons.get(AppIcon.FOLDER, 20), null, null);
    			item.setOrder(order);
    			item.setPluginId(pluginId);
    			itens.add(item);
    		}
    		ItemMenu sub = item.addSubItemsAndGet(text,icon,action);
    		sub.setOrder(order);
    		sub.setPluginId(pluginId);
    	});
    }
    

    // Método para criar o menu lateral
    /**
     * Recria o painel do menu lateral, descartando o componente anterior (removendo
     * assinaturas de eventos) quando existir.
     *
     * @return o novo painel de menu
     */
    private JPanel createSideMenuPanel() {
    	if(sideMenu!=null) {
    		sideMenu.dispose();
    		sideMenu.removeAll();
    	}
    	sideMenu = createSideMenu();
        return sideMenu;
    }

    /**
     * Instancia o {@link CustomSideMenu} com o barramento de eventos, modo de
     * largura e estado expandido atuais, e instala o listener de toggle que
     * atualiza o campo interno e notifica {@code sideMenuToggleListener}.
     *
     * @return o menu criado
     */
    private CustomSideMenu createSideMenu() {
        CustomSideMenu menu = new CustomSideMenu(eventBus);
        menu.setWidthMode(sideMenuAutoWidth, sideMenuWidth);
        menu.setExpanded(sideMenuExpanded);
        menu.setToggleListener(expanded -> {
            sideMenuExpanded = expanded;
            if (sideMenuToggleListener != null) {
                sideMenuToggleListener.accept(expanded);
            }
        });
        return menu;
    }

	/**
	 * Sincroniza a lista intermediária de {@link ItemMenu} com o componente
	 * {@link CustomSideMenu}: limpa o menu, ordena itens e sub-itens por
	 * {@link ItemMenu#getOrder()} e os adiciona na ordem. Executado na EDT.
	 */
	public void loadMenu() {
		runOnEdtSync(() -> {
			log.trace("loadMenu");
			if(sideMenu==null) {
				sideMenu = createSideMenu();
			} else {
				sideMenu.clearMenu();
			}
			List<ItemMenu> sorted = new ArrayList<>(itens);
			sorted.sort(Comparator.comparingInt(ItemMenu::getOrder));
			sorted.forEach(item->{
				if(item.getSubItems() != null) {
					item.getSubItems().sort(Comparator.comparingInt(ItemMenu::getOrder));
				}
				sideMenu.addMenuItem(item);
			});
		});
	}

	/**
	 * Remove do menu lateral e da lista intermediária os itens (e sub-itens)
	 * pertencentes ao plugin informado, removendo também grupos que ficarem vazios.
	 * Executado na EDT e finaliza com {@link #loadMenu()}.
	 *
	 * @param pluginId identificador do plugin (ignorado se {@code null})
	 */
	public void removeMenuByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		runOnEdtSync(() -> {
			log.trace("removeMenuByPlugin: {}", pluginId);
			var remove = new ArrayList<ItemMenu>();
			for (ItemMenu item : itens) {
				if (item.getSubItems() != null) {
					var removedSubs = new ArrayList<ItemMenu>();
					for (ItemMenu sub : item.getSubItems()) {
						if (pluginId.equals(sub.getPluginId())) {
							removedSubs.add(sub);
						}
					}
					removedSubs.forEach(sub -> {
						if (sideMenu != null) {
							sideMenu.removeMenu(sub);
						}
						item.getSubItems().remove(sub);
					});
					if (item.getAction() == null && item.getSubItems().isEmpty()) {
						remove.add(item);
					}
				} else if (pluginId.equals(item.getPluginId())) {
					remove.add(item);
				}
			}
			remove.forEach(item -> {
				if (sideMenu != null) {
					sideMenu.removeMenu(item);
				}
				itens.remove(item);
			});
			loadMenu();
		});
	}
    
    // Método para criar o conteúdo principal
    /**
     * Cria o host de conteúdo central.
     *
     * @return novo {@link ContentHost}
     */
    private ContentHost createContentPanel() {
        return new ContentHost();
    }

    /**
     * Atualiza a barra de progresso e a mensagem do rodapé, delegando ao
     * {@link FooterBar}.
     *
     * @param value percentual de progresso (0 oculta a barra no rodapé)
     * @param message mensagem exibida à esquerda
     */
    public void updateProgress(int value, String message) {
        if (footerBar != null) {
            footerBar.updateProgress(value, message);
        }
    }

    // Método para mostrar um JPanel como conteúdo do header
    /**
     * Exibe um painel customizado no cabeçalho, substituindo o título padrão.
     *
     * @param panel painel a exibir
     */
    public void showHeader(JPanel panel) {
        if (headerPanel != null) {
            headerPanel.showContent(panel);
        }
    }

    /**
     * Exibe um painel na área central de conteúdo.
     *
     * @param panel painel a exibir
     */
    public void showContent(JPanel panel) {
        if (contentPanel != null) {
            contentPanel.showContent(panel);
        }
    }

    /**
     * Esvazia a área central de conteúdo.
     */
    public void clearContent() {
        if (contentPanel != null) {
            contentPanel.clearContent();
        }
    }
    
    /**
     * Aplica um Look &amp; Feel a partir da classe informada, usando seu nome
     * completo.
     *
     * @param classLook classe do Look &amp; Feel
     */
    public void updateAll(Class<?> classLook) {
    	updateAll(classLook.getName());
    }
    
    /**
     * Define o Look &amp; Feel pelo nome da classe no {@link UIManager} e reconstrói
     * a casca da janela. Exceções são capturadas e impressas. Deve ser chamado na
     * EDT.
     *
     * @param classLook nome completo da classe do Look &amp; Feel
     */
    public void updateAll(String classLook) {
    	runOnEdtSync(() -> {
    		try {
    			log.trace("updateAll: "+classLook);
    			UIManager.setLookAndFeel(classLook);
    			rebuildShell();
    		} catch (Exception e) {
    			e.printStackTrace();
    		}
    	});
    }

    /**
     * Define o Look &amp; Feel pela instância informada no {@link UIManager} e
     * reconstrói a casca da janela. Exceções são capturadas e impressas. Deve ser
     * chamado na EDT.
     *
     * @param lookAndFeel instância do Look &amp; Feel
     */
    public void updateAll(LookAndFeel lookAndFeel) {
    	runOnEdtSync(() -> {
    		try {
    			log.trace("updateAll: {}", lookAndFeel.getName());
    			UIManager.setLookAndFeel(lookAndFeel);
    			rebuildShell();
    		} catch (Exception e) {
    			e.printStackTrace();
    		}
    	});
    }

    /**
     * Reconstrói toda a casca da aplicação após uma troca de Look &amp; Feel:
     * limpa o painel, recria cabeçalho, menu lateral, workspace (com conteúdo
     * central e listener de redimensionamento) e rodapé, recarrega o menu e
     * re-renderiza os painéis laterais. Executado na EDT.
     */
    private void rebuildShell() {
		this.removeAll();
		setLayout(new BorderLayout());
		
		headerPanel = new HeaderBar();
		headerPanel.setText(DEFAULT_HEADER_TEXT);
		add(headerPanel, BorderLayout.NORTH);
		for (HeaderContributionEntry entry : headerContributions) {
			headerPanel.addContribution(entry.id(), entry.pluginId(), entry.component(), entry.order());
		}
		
		// Menu lateral
		sideMenuPanel = createSideMenuPanel();
		add(sideMenuPanel, BorderLayout.WEST);

		// Conteúdo principal (com camada para painel lateral dock/overlay)
		workspace = new SidePanelWorkspace();
		workspace.addComponentListener(new ComponentAdapter() {
			/**
			 * Reaplica a posição da divisória do painel DOCKED ou a largura do overlay
			 * quando o workspace é redimensionado, mantendo o painel lateral com a largura
			 * esperada.
			 *
			 * @param e evento de redimensionamento
			 */
			@Override
			public void componentResized(ComponentEvent e) {
				if (sidePanelSplit != null) {
					applyDockedDividerPosition(activeSidePanelEntry(), false);
				} else if (workspace != null && workspace.getOverlayLayer().isVisible()) {
					SidePanelHost.Entry active = activeSidePanelEntry();
					if (active != null) {
						workspace.setOverlayWidth(active.collapsed ? SIDE_PANEL_STRIP_WIDTH
								: clampSidePanelWidth(active, active.width));
					}
				}
			}
		});
		contentPanel = createContentPanel();
		workspace.getBaseLayer().add(contentPanel, BorderLayout.CENTER);
		add(workspace, BorderLayout.CENTER);

		// Rodapé
		footerBar = new FooterBar(eventBus, () -> controllerRoot);
		for (FooterActionRegistration registration : footerActionRegistrations) {
			footerBar.addFooterAction(registration.action(), registration.pluginId());
		}
		add(footerBar, BorderLayout.SOUTH);
		
		loadMenu();
		renderSidePanel();
		revalidate();
		repaint();
    }

	/**
	 * Registra como {@code lastItemMenu} o primeiro item cujo texto seja igual ao
	 * valor informado.
	 *
	 * @param id texto do item procurado
	 */
	public void lastItemMenu(String id) {
    	var op = itens.stream().filter(m->m.getText().equals(id)).findFirst();
    	if(op.isPresent()){
    		lastItemMenu = op.get();
    	}
	}

	/**
	 * Remove itens (e sub-itens) cujo id contenha o trecho informado, bem como
	 * grupos que ficarem sem sub-itens, e recarrega o menu. Deve ser executado na
	 * EDT.
	 *
	 * @param item trecho que deve estar contido no identificador do item
	 */
	public void removeMenu(String item) {
		log.trace("removeMenu: {}", item);
		var delete = new ArrayList<ItemMenu>();
		
		for (ItemMenu itemMenu : itens) {
			if(itemMenu.getId().contains(item)) {
				itemMenu.setEnabled(false);
				delete.add(itemMenu);
			}
			if(itemMenu.getSubItems()!=null) {
				var deleteSub = new ArrayList<ItemMenu>();
				for (ItemMenu subItemMenu : itemMenu.getSubItems()) {
					if(subItemMenu.getId().contains(item)) {
						if(itemMenu.getSubItems().size()<=1) {
							delete.add(itemMenu);
						}
						deleteSub.add(subItemMenu);
					}
				}
				deleteSub.forEach(subItemMenu->{
					sideMenu.removeMenu(subItemMenu);
					itemMenu.getSubItems().remove(subItemMenu);
				});
			}
		}
		delete.forEach(itemMenu->{
			sideMenu.removeMenu(itemMenu);
			itens.remove(itemMenu);
		});
		
		loadMenu();
	}
	

}
