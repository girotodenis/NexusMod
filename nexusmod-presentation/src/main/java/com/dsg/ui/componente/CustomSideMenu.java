package com.dsg.ui.componente;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;

import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.MenuItemBadgeChanged;
import com.dsg.nexusmod.events.MenuItemVisibilityChanged;
import com.dsg.nexusmod.events.MenuToggleRequested;
import com.dsg.nexusmod.events.Subscription;
import com.dsg.ui.HostEventBus;
import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;

/**
 * Menu de navegação lateral da aplicação, com suporte a itens simples, grupos
 * expansíveis e sub-itens, modo expandido/recolhido e largura automática ou
 * fixa.
 *
 * <p>O componente mantém uma lista de {@link ItemMenu} convertidos em
 * componentes internos {@link MenuItem}, com ícones ({@link LabelWithBadge})
 * que podem exibir badges de notificação. As cores são derivadas do Look &amp;
 * Feel atual no momento da construção.</p>
 *
 * <p><strong>Eventos:</strong> assina {@link MenuToggleRequested} no
 * {@link EventBus} para alternar o estado expandido, e cada {@link MenuItem}
 * assina {@link MenuItemBadgeChanged} e {@link MenuItemVisibilityChanged} para
 * atualizar badge e visibilidade pelo id do item. O {@link #dispose()}
 * cancela essas assinaturas; {@link #clearMenu()} remove as assinaturas dos
 * itens.</p>
 *
 * <p><strong>Threads:</strong> todos os métodos de manipulação devem ser
 * executados na EDT, pois criam e alteram componentes Swing.</p>
 *
 * @see ItemMenu
 * @see com.dsg.ui.JPanelApp
 */
public class CustomSideMenu extends JPanel {
    /**
     * Largura padrão (em pixels) do menu lateral quando expandido.
     */
    public static final int DEFAULT_EXPANDED_WIDTH = 250;
    /**
     * Largura (em pixels) do menu lateral quando recolhido, exibindo apenas os
     * ícones.
     */
    public static final int DEFAULT_COLLAPSED_WIDTH = 64;
    /**
     * Largura mínima permitida para o menu expandido.
     */
    public static final int MIN_EXPANDED_WIDTH = 180;
    /**
     * Largura máxima permitida para o menu expandido.
     */
    public static final int MAX_EXPANDED_WIDTH = 480;

    private static final int ICON_SIZE = 20;
    private static final int ICON_TEXT_GAP = 8;
    private static final int ITEM_HEIGHT = 42;
    private static final int ITEM_PADDING_LEFT = 10;
    private static final int ITEM_PADDING_RIGHT = 10;
    private static final int SUBMENU_INDENT = 14;
    private static final int CHEVRON_SIZE = 14;
    private static final int MENU_CONTAINER_PADDING = 4;
    private static final int SCROLLBAR_WIDTH = 14;
    private static final int HIGHLIGHT_INSET = 5;
    private static final int HIGHLIGHT_ARC = 12;

	private static final long serialVersionUID = 670027307508379334L;

	/** Indica se o menu lateral está expandido. */
	private boolean expanded = true;
    /** Indica se a largura expandida é calculada automaticamente conforme o conteúdo. */
    private boolean autoWidth = true;
    /** Largura expandida configurada explicitamente; usada quando {@link #autoWidth} é falso. */
    private int configuredExpandedWidth = DEFAULT_EXPANDED_WIDTH;
    /** Largura atualmente aplicada à forma expandida do menu. */
    private int currentExpandedWidth = DEFAULT_EXPANDED_WIDTH;
    /** Largura fixa exibida quando o menu está recolhido. */
    private final int collapsedWidth = DEFAULT_COLLAPSED_WIDTH;
    /** Itens de primeiro nível exibidos no menu. */
    private final List<MenuItem> menuItems = new ArrayList<>();

    /** Contêiner interno que agrupa os itens do menu. */
    private final JPanel menuContainer;
    /** Botão que alterna entre os estados expandido e recolhido. */
    private final JButton toggleButton;
    /** Cor de fundo da barra lateral. */
    private final Color sidebarColor;
    /** Cor de fundo do contêiner de itens. */
    private final Color menuContainerColor;
    /** Cor de fundo padrão de um item de menu. */
    private final Color itemMenuColor;
    /** Cor de fundo de um item sob o cursor. */
    private final Color hoverColor;
    /** Cor de fundo de um item selecionado. */
    private final Color selectedColor;
    /** Cor da barra indicadora do item selecionado. */
    private final Color selectedBarColor;
    /** Cor do texto dos itens. */
    private final Color textColor;
    /** Cor do texto de itens desabilitados ou secundários. */
    private final Color mutedTextColor;
    /** Callback opcional notificado quando o estado expandido muda. */
    private Consumer<Boolean> toggleListener;
    /** Barramento de eventos usado para publicar/observar mudanças do menu. */
    private EventBus eventBus;
    /** Inscrição ativa no evento de alternância do menu. */
    private Subscription toggleSubscription;

    /**
     * Cria o menu lateral usando um {@link HostEventBus} próprio.
     *
     * @see #CustomSideMenu(EventBus)
     */
    public CustomSideMenu() {
    	this(new HostEventBus());
    }

    /**
     * Cria o menu lateral, calcula as cores derivadas do Look &amp; Feel atual,
     * monta o botão de toggle, o contêiner de itens com rolagem e assina os eventos
     * {@link MenuToggleRequested} no barramento informado.
     *
     * <p>O componente deve ser criado na EDT. As cores são fixadas no momento da
     * construção; uma troca de tema reconstrói a casca e, portanto, o menu.</p>
     *
     * @param eventBus barramento de eventos compartilhado (se {@code null}, cria um
     *        {@link HostEventBus})
     */
    public CustomSideMenu(EventBus eventBus) {
    	this.eventBus = eventBus == null ? new HostEventBus() : eventBus;
    	Color base = safeColor(UIManager.getColor("Panel.background"), new Color(0xF2F2F2));
    	Color foreground = safeColor(UIManager.getColor("Label.foreground"), base.darker());
    	Color accent = UIManager.getColor("Component.accentColor");
    	if (accent == null) {
    		accent = UIManager.getColor("List.selectionBackground");
    	}
    	if (accent == null) {
    		accent = new Color(0x3B82F6);
    	}

    	this.textColor = foreground;
    	this.sidebarColor = mix(base, foreground, 0.05f);
    	this.menuContainerColor = sidebarColor;
    	this.itemMenuColor = sidebarColor;
    	this.hoverColor = mix(sidebarColor, foreground, 0.09f);
    	this.selectedColor = mix(sidebarColor, accent, 0.24f);
    	this.selectedBarColor = accent;
    	this.mutedTextColor = mix(foreground, sidebarColor, 0.35f);

    	setLayout(new BorderLayout());
        setPreferredSize(new Dimension(DEFAULT_EXPANDED_WIDTH, 600));
        setBackground(this.sidebarColor);
        setBorder(new MatteBorder(0, 0, 0, 1, mix(sidebarColor, foreground, 0.12f)));

        // Botão para expandir/encolher o menu
        toggleButton = new JButton();
        toggleButton.setContentAreaFilled(false);
        toggleButton.setBorderPainted(false);
        toggleButton.setFocusPainted(false);
        toggleButton.setOpaque(false);
        toggleButton.setPreferredSize(new Dimension(50, 46));
        toggleButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        toggleButton.addActionListener(e -> eventBus.publish(new MenuToggleRequested()));

        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.setBackground(this.sidebarColor);
        topPanel.add(toggleButton, BorderLayout.CENTER);
        add(topPanel, BorderLayout.NORTH);

        // Contêiner para itens de menu
        menuContainer = new MenuContainer();
        menuContainer.setLayout(new BoxLayout(menuContainer, BoxLayout.Y_AXIS));
        menuContainer.setBackground(this.menuContainerColor);
        menuContainer.setBorder(new EmptyBorder(MENU_CONTAINER_PADDING, MENU_CONTAINER_PADDING,
                MENU_CONTAINER_PADDING, MENU_CONTAINER_PADDING));

        JScrollPane scrollPane = new JScrollPane(menuContainer);
        scrollPane.setBorder(null);
        scrollPane.getViewport().setBackground(this.menuContainerColor);
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);

        add(scrollPane, BorderLayout.CENTER);

        this.toggleSubscription = eventBus.subscribe(MenuToggleRequested.class, event -> toggleMenu());
        applyExpandedState();
    }

    /**
     * Define se a largura expandida será automática (ajustada ao conteúdo) ou
     * fixa no valor informado, e reaplica o estado visual. Executado na EDT.
     *
     * @param autoWidth {@code true} para calcular a largura pelo conteúdo
     * @param width largura fixa em pixels quando {@code autoWidth} é
     *        {@code false}; valores não positivos usam o padrão
     */
    public void setWidthMode(boolean autoWidth, int width) {
        this.autoWidth = autoWidth;
        this.configuredExpandedWidth = clampExpandedWidth(width);
        applyExpandedState();
    }

    /**
     * Informa se a largura expandida é calculada automaticamente pelo conteúdo.
     *
     * @return {@code true} no modo automático
     */
    public boolean isAutoWidth() {
        return autoWidth;
    }

    /**
     * Retorna a largura expandida configurada (valor fixo ou base do modo
     * automático), já limitada aos limites mínimos e máximos.
     *
     * @return largura configurada em pixels
     */
    public int getConfiguredExpandedWidth() {
        return configuredExpandedWidth;
    }

    /**
     * Retorna a largura expandida atualmente aplicada, considerando o modo
     * automático.
     *
     * @return largura efetiva em pixels
     */
    public int getExpandedWidth() {
        return currentExpandedWidth;
    }

    // Método para alternar entre expandir e encolher o menu
    /**
     * Alterna o estado expandido/recolhido, aplica-o visualmente e notifica o
     * {@code toggleListener} registrado. Executado na EDT pelo evento
     * {@link MenuToggleRequested}.
     */
    private void toggleMenu() {
        expanded = !expanded;
        applyExpandedState();
        if (toggleListener != null) {
            toggleListener.accept(expanded);
        }
    }

    /**
     * Define o estado expandido/encolhido sem notificar o usuário (não aciona
     * {@code toggleListener}) e reaplica o layout quando o estado muda. Deve ser
     * chamado na EDT.
     *
     * @param expanded {@code true} para expandir o menu
     */
    public void setExpanded(boolean expanded) {
        if (this.expanded != expanded) {
            this.expanded = expanded;
            applyExpandedState();
        }
    }

    /**
     * Informa se o menu está expandido.
     *
     * @return {@code true} se expandido
     */
    public boolean isExpanded() {
        return expanded;
    }

    /**
     * Troca o barramento de eventos do menu, migrando as assinaturas: cancela a
     * assinatura de toggle antiga, desregistra os eventos de badge/visibilidade de
     * todos os itens no barramento anterior e os registra no novo. Executado na
     * EDT.
     *
     * @param eventBus novo barramento (se {@code null}, cria um
     *        {@link HostEventBus}); se for o mesmo já em uso, nada acontece
     */
    public void setEventBus(EventBus eventBus) {
        EventBus next = eventBus == null ? new HostEventBus() : eventBus;
        if (this.eventBus == next) {
            return;
        }
        if (toggleSubscription != null) {
            toggleSubscription.unsubscribe();
            toggleSubscription = null;
        }
        if (this.eventBus != null) {
            for (MenuItem item : menuItems) {
                item.unregisterBusEvents(this.eventBus);
            }
        }
        this.eventBus = next;
        this.toggleSubscription = this.eventBus.subscribe(MenuToggleRequested.class, event -> toggleMenu());
        for (MenuItem item : menuItems) {
            item.registerBusEvents(this.eventBus);
        }
    }

    /**
     * Define o listener chamado quando o usuário alterna o estado do menu.
     *
     * @param toggleListener consumidor que recebe o novo estado (pode ser
     *        {@code null})
     */
    public void setToggleListener(Consumer<Boolean> toggleListener) {
        this.toggleListener = toggleListener;
    }

    /**
     * Aplica visualmente o estado expandido/recolhido: recalcula o tamanho
     * preferido, atualiza o ícone do botão de toggle e chama
     * {@link MenuItem#updateView(boolean)} em todos os itens. Executado na EDT.
     */
    private void applyExpandedState() {
        int height = getPreferredSize() != null && getPreferredSize().height > 0 ? getPreferredSize().height : 600;
        if (expanded) {
            currentExpandedWidth = resolveExpandedWidth();
            setPreferredSize(new Dimension(currentExpandedWidth, height));
        } else {
            setPreferredSize(new Dimension(collapsedWidth, height));
        }
        updateToggleButton();
        for (MenuItem item : menuItems) {
            item.updateView(expanded);
        }
        revalidate();
        repaint();
    }

    /**
     * Calcula a largura expandida: no modo fixo retorna o valor configurado; no modo
     * automático mede a largura máxima dos itens com as métricas da fonte do menu,
     * somando margens e barra de rolagem, e limita ao intervalo permitido.
     *
     * @return largura em pixels
     */
    private int resolveExpandedWidth() {
        if (!autoWidth) {
            return clampExpandedWidth(configuredExpandedWidth);
        }
        FontMetrics fm = menuContainer.getFontMetrics(menuFont());
        int maxContent = 0;
        for (MenuItem item : menuItems) {
            maxContent = Math.max(maxContent, item.preferredContentWidth(fm));
        }
        int total = maxContent + MENU_CONTAINER_PADDING * 2 + SCROLLBAR_WIDTH + 2;
        return clampExpandedWidth(total);
    }

    /**
     * Limita a largura expandida informada ao intervalo
     * [{@link #MIN_EXPANDED_WIDTH}, {@link #MAX_EXPANDED_WIDTH}], usando o padrão
     * quando o valor não é positivo.
     *
     * @param width largura desejada em pixels
     * @return largura limitada
     */
    private static int clampExpandedWidth(int width) {
        if (width <= 0) {
            return DEFAULT_EXPANDED_WIDTH;
        }
        return Math.max(MIN_EXPANDED_WIDTH, Math.min(MAX_EXPANDED_WIDTH, width));
    }

    /**
     * Atualiza o ícone, a dica de ferramenta, o alinhamento e as margens do botão
     * de toggle conforme o estado expandido/recolhido.
     */
    private void updateToggleButton() {
        if (toggleButton == null) {
            return;
        }
        toggleButton.setIcon(AppIcons.get(expanded ? AppIcon.SIDEBAR_COLLAPSE : AppIcon.SIDEBAR_EXPAND,
                ICON_SIZE, textColor));
        toggleButton.setToolTipText(expanded ? "Recolher menu" : "Expandir menu");
        toggleButton.setHorizontalAlignment(expanded ? SwingConstants.LEFT : SwingConstants.CENTER);
        toggleButton.setBorder(expanded ? new EmptyBorder(10, 14, 10, 10) : new EmptyBorder(10, 0, 10, 0));
    }

    /**
     * Obtém a fonte base do menu a partir do Look &amp; Feel atual.
     *
     * @return fonte com tamanho 14 usado nos itens
     */
    private Font menuFont() {
        Font base = UIManager.getFont("Label.font");
        if (base == null) {
            base = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
        }
        return base.deriveFont(14f);
    }

    // Método para adicionar um item de menu
    /**
     * Adiciona um item de menu folha ao contêiner visual, ignorando textos já
     * existentes, e reaplica o estado de expansão. Executado na EDT.
     *
     * @param text texto do item
     * @param icon ícone do item
     * @param action ação executada no clique
     */
    private void addMenuItem(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action) {
    	if(menuItems.stream().anyMatch(item -> item.getText().equals(text) )) {
    		return;
    	}

    	MenuItem item = new MenuItem(new ItemMenu(text, icon, action, null));
        menuItems.add(item);
        menuContainer.add(item);
        applyExpandedState();
    }

    // Método para adicionar um item de menu com sub-itens
    /**
     * Adiciona um item de grupo (com ícone de pasta padrão quando nenhum é
     * informado) e seus sub-itens ao contêiner visual. Ignora grupos cujo texto já
     * exista. Executado na EDT.
     *
     * @param text texto do grupo
     * @param icon ícone do grupo (pode ser {@code null})
     * @param subItems sub-itens já construídos
     */
    private void addMenuItemWithSubItems(String text, Icon icon, List<MenuItem> subItems) {
    	if(menuItems.stream().anyMatch(item -> item.getText().equals(text) )) {
    		return;
    	}
        Icon groupIcon = icon != null ? icon : AppIcons.get(AppIcon.FOLDER, ICON_SIZE, textColor);
        MenuItem item = new MenuItem(new ItemMenu(text, groupIcon, null, null));
        item.setSubItems(subItems, item);
        menuItems.add(item);
        menuContainer.add(item);

        for (MenuItem menuItem : subItems) {
        	 menuItems.add(menuItem);
             menuContainer.add(menuItem);
		}

        applyExpandedState();
    }

    /**
     * Converte um {@link ItemMenu} em componente(s) visuais e os adiciona ao menu.
     *
     * <p>Se o item possuir ação, é adicionado como item folha; caso contrário é
     * tratado como grupo e seus sub-itens são convertidos em
     * {@link CustomSideMenu.MenuItem}. Duplicatas de texto são ignoradas. Deve ser
     * executado na EDT.</p>
     *
     * @param item item intermediário a adicionar
     */
    public void addMenuItem(ItemMenu item) {
    	if(item.getAction() != null) {
			addMenuItem(item.getText(), item.getIcon(), item.getAction());
		}else {
			if (menuItems.stream()
					.anyMatch(menuItem -> menuItem.root == null && menuItem.getText().equals(item.getText()))) {
				return;
			}
			List<CustomSideMenu.MenuItem> subItems = new ArrayList<>();
			if (item.getSubItems() != null) {
				item.getSubItems().forEach(subitem->{
					subItems.add(new MenuItem(subitem));
				});
			}
			addMenuItemWithSubItems(item.getText(), item.getIcon(), subItems);
		}
	}

    /**
     * Remove todos os itens do menu, cancelando as assinaturas de eventos de cada
     * item antes de limpar o contêiner visual. Executado na EDT.
     */
    public void clearMenu() {
		for (MenuItem menuItem : new ArrayList<>(menuItems)) {
			menuItem.disposeBusEvents();
		}
		menuItems.clear();
		menuContainer.removeAll();
		applyExpandedState();
	}

    /**
     * Libera o menu: cancela a assinatura de {@link MenuToggleRequested}, remove o
     * listener de toggle e limpa os itens e suas assinaturas. Chamado antes de
     * reconstruir o menu na troca de tema ou descarte do painel.
     */
    public void dispose() {
		if (toggleSubscription != null) {
			toggleSubscription.unsubscribe();
			toggleSubscription = null;
		}
		toggleListener = null;
		clearMenu();
	}

    /**
     * Remove do menu visual os itens cujo id seja igual ao do {@link ItemMenu}
     * informado, desabilitando-os, ocultando-os, zerando o badge e cancelando suas
     * assinaturas de eventos. Executado na EDT.
     *
     * @param itemMenu item intermediário a remover
     */
    public void removeMenu(ItemMenu itemMenu) {
		itemMenu.setEnabled(false);
		var delete = new ArrayList<MenuItem>();
		for (MenuItem menuItem : menuItems) {
			if(menuItem.getId().equals(itemMenu.getId())){
				menuItem.setEnabled(false);
				menuItem.setVisible(false);
				menuItem.setBadgeNumber(0);
				delete.add(menuItem);
				menuItem.disposeBusEvents();
			}
		}
		delete.forEach(menuItem->{
			menuContainer.remove(menuItem);
			menuItems.remove(menuItem);
		});
		applyExpandedState();
	}

    /**
     * Componente visual de um item de menu (folha ou grupo), responsável por
     * renderizar ícone com badge, texto, chevron de submenu, estados de hover e
     * seleção e por disparar a ação associada.
     *
     * <p>Os itens mantêm assinaturas próprias nos eventos
     * {@code MenuItemBadgeChanged} e {@code MenuItemVisibilityChanged} do
     * {@link EventBus}, canceladas em {@link #disposeBusEvents()}. Sub-itens
     * referenciam o item raiz por {@link #root} e só ficam visíveis quando o
     * menu está expandido e o submenu do raiz está aberto.</p>
     */
    public class MenuItem extends JPanel {

    	private static final long serialVersionUID = 5652164465879606302L;

    	/** Modelo do item de menu representado por este componente. */
    	private final ItemMenu item;
    	/** Rótulo com ícone e badge associado ao item. */
    	private LabelWithBadge labelIcon;
		/** Rótulo textual do item de menu. */
		private final JLabel label;
		/** Rótulo do indicador de submenu (chevron). */
		private final JLabel chevronLabel;
        /** Indica se o submenu deste item está aberto. */
        private boolean submenuExpanded = false;
        /** Indica se o cursor está sobre o item. */
        private boolean hovered = false;
        /** Indica se o item está selecionado. */
        private boolean selected = false;
        /** Indica se o item está visível na árvore de menu. */
        private boolean itemVisible = true;
        /** Indica se o item possui submenu. */
        private boolean hasSubMenu = false;
        /** Indica se o item está renderizado no modo recolhido do menu. */
        private boolean collapsedLayout = false;
        /** Item raiz do submenu ao qual este item pertence, quando houver. */
        protected MenuItem root;
        /** Itens filhos exibidos quando o submenu está expandido. */
        private final List<CustomSideMenu.MenuItem> filhos = new ArrayList<CustomSideMenu.MenuItem>();

        /** Inscrição ativa no evento de mudança de badge. */
        private Subscription badgeSubscription;
        /** Inscrição ativa no evento de mudança de visibilidade. */
        private Subscription visibilitySubscription;

        /**
         * Assina os eventos {@link MenuItemBadgeChanged} e
         * {@link MenuItemVisibilityChanged} no barramento informado, aplicando as
         * mudanças somente quando o id do evento corresponde a este item.
         *
         * @param bus barramento de eventos (se {@code null}, não assina nada)
         */
        private void registerBusEvents(EventBus bus) {
        	if (bus == null) {
        		return;
        	}
        	badgeSubscription = bus.subscribe(MenuItemBadgeChanged.class, event -> {
        		if (matchesMenu(event.menuId())) {
        			this.setBadgeNumber(event.badgeNumber());
        			labelIcon.setVisible(true);
        		}
        	});
        	visibilitySubscription = bus.subscribe(MenuItemVisibilityChanged.class, event -> {
        		if (matchesMenu(event.menuId())) {
        			setItemVisible(event.visible());
        		}
        	});
        }

        /**
         * Verifica se o id informado corresponde a este item, seja por igualdade exata
         * ou por sufixo precedido de ponto (permitindo ids abreviados).
         *
         * @param menuId id recebido no evento (pode ser {@code null})
         * @return {@code true} se corresponde a este item
         */
        private boolean matchesMenu(String menuId) {
        	if (menuId == null) {
        		return false;
        	}
        	String id = this.item.getId();
        	return id.equals(menuId) || id.endsWith("." + menuId);
        }

        /**
         * Cancela as assinaturas de eventos deste item. O parâmetro {@code bus} é
         * mantido por compatibilidade; as assinaturas guardadas são independentes dele.
         *
         * @param bus barramento de eventos de origem
         */
        private void unregisterBusEvents(EventBus bus) {
        	disposeBusEvents();
        }

        /**
         * Cancela as assinaturas de badge e visibilidade registradas, limpando as
         * referências.
         */
        private void disposeBusEvents() {
        	if (badgeSubscription != null) {
        		badgeSubscription.unsubscribe();
        		badgeSubscription = null;
        	}
        	if (visibilitySubscription != null) {
        		visibilitySubscription.unsubscribe();
        		visibilitySubscription = null;
        	}
        }

        /**
         * Cria o componente visual de um item de menu, montando ícone com badge,
         * rótulo e chevron, registrando os eventos no barramento e instalando os
         * listeners de mouse. Deve ser criado na EDT.
         *
         * @param item modelo intermediário do item
         */
        public MenuItem(ItemMenu item) {
        	this.item = item;

            setOpaque(false);
            setLayout(new BorderLayout(ICON_TEXT_GAP, 0));
            setBackground(itemMenuColor);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, ITEM_HEIGHT));
            setPreferredSize(new Dimension(Integer.MAX_VALUE, ITEM_HEIGHT));
            setBorder(new EmptyBorder(6, ITEM_PADDING_LEFT, 6, ITEM_PADDING_RIGHT));

            Icon icon = this.item.getIcon();
            if (icon == null) {
                icon = AppIcons.get(AppIcon.FILE, ICON_SIZE, textColor);
            }
            labelIcon = new LabelWithBadge(icon, 0, ICON_SIZE, ICON_SIZE);

            label = new JLabel(this.item.getText(), JLabel.LEFT);
            label.setFont(menuFont());
            label.setForeground(textColor);
            label.setOpaque(false);

            chevronLabel = new JLabel();
            chevronLabel.setPreferredSize(new Dimension(CHEVRON_SIZE, CHEVRON_SIZE));
            chevronLabel.setHorizontalAlignment(SwingConstants.CENTER);
            chevronLabel.setOpaque(false);
            chevronLabel.setVisible(false);

            add(labelIcon, BorderLayout.WEST);
            add(label, BorderLayout.CENTER);
            add(chevronLabel, BorderLayout.EAST);

			registerBusEvents(eventBus);

            installMouseListeners(this, labelIcon, label, chevronLabel);
            if (this.item.getAction() != null) {
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            }
        }

        /**
         * Instala um único adaptador de mouse em todos os componentes informados para
         * tratar clique (executar a ação ou alternar submenu), hover ao entrar e
         * remoção do hover ao sair — considerando a geometria do item como um todo para
         * evitar cintilação ao mover entre ícone, texto e chevron.
         *
         * @param components componentes filhos que devem receber o listener
         */
        private void installMouseListeners(Component... components) {
            MouseAdapter adapter = new MouseAdapter() {
                /**
                 * Executa o clique esquerdo quando o item está habilitado:
                 * alterna o submenu ou dispara a ação do item.
                 *
                 * @param e evento de mouse
                 */
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (!isEnabled() || !SwingUtilities.isLeftMouseButton(e)) {
                        return;
                    }
                    handleClick();
                }

                /**
                 * Ativa o estado de hover quando o item está habilitado.
                 *
                 * @param e evento de mouse
                 */
                @Override
                public void mouseEntered(MouseEvent e) {
                    if (isEnabled()) {
                        setHovered(true);
                    }
                }

                /**
                 * Desativa o hover apenas quando o ponteiro sai realmente da
                 * área total do item (e não ao passar entre seus filhos).
                 *
                 * @param e evento de mouse
                 */
                @Override
                public void mouseExited(MouseEvent e) {
                    Point p = SwingUtilities.convertPoint((Component) e.getSource(), e.getPoint(), MenuItem.this);
                    if (!contains(p)) {
                        setHovered(false);
                    }
                }
            };
            for (Component component : components) {
                component.addMouseListener(adapter);
            }
        }

        /**
         * Trata o clique no item: alterna o submenu quando há sub-itens ou limpa a
         * seleção dos demais, seleciona este item e invoca sua ação.
         */
        private void handleClick() {
            if (hasSubMenu) {
                toggleSubMenu();
            } else if (item.getAction() != null) {
                clearSelection();
                setSelected(true);
                item.getAction().accept(CustomSideMenu.MenuItem.this);
            }
        }

        /**
         * Remove o estado selecionado de todos os itens do menu.
         */
        private void clearSelection() {
            for (MenuItem menuItem : menuItems) {
                menuItem.setSelected(false);
            }
        }

        /**
         * Atualiza o estado de hover e repinta apenas quando o estado muda.
         *
         * @param hovered {@code true} ao entrar com o mouse
         */
        private void setHovered(boolean hovered) {
            if (this.hovered != hovered) {
                this.hovered = hovered;
                repaint();
            }
        }

        /**
         * Atualiza o estado de seleção e repinta apenas quando o estado muda.
         *
         * @param selected {@code true} para marcar o item como selecionado
         */
        private void setSelected(boolean selected) {
            if (this.selected != selected) {
                this.selected = selected;
                repaint();
            }
        }

        /**
         * Desenha o fundo arredondado de destaque (selecionado ou hover) e a barra
         * vertical de seleção à esquerda, antes de pintar os filhos.
         *
         * @param g contexto gráfico
         */
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            if (selected || hovered) {
                g2.setColor(selected ? selectedColor : hoverColor);
                g2.fillRoundRect(HIGHLIGHT_INSET, 3, Math.max(0, w - HIGHLIGHT_INSET * 2),
                        Math.max(0, h - 6), HIGHLIGHT_ARC, HIGHLIGHT_ARC);
            }
            if (selected) {
                g2.setColor(selectedBarColor);
                g2.fillRoundRect(HIGHLIGHT_INSET, 9, 3, Math.max(0, h - 18), 3, 3);
            }
            g2.dispose();
        }

        // Atualiza a visualização do item com base no estado do menu
        /**
         * Ajusta a aparência do item ao estado do menu lateral: fonte em negrito para
         * grupos, visibilidade do texto e do chevron, recuo de sub-itens, layout
         * recolhido (somente ícone) e recálculo de visibilidade.
         *
         * @param expanded {@code true} se o menu estiver expandido
         */
        public void updateView(boolean expanded) {
            Font font = menuFont();
            if (hasSubMenu) {
                font = font.deriveFont(Font.BOLD);
            }
            label.setFont(font);
            label.setForeground(textColor);
            label.setText(item.getText());
            label.setVisible(expanded);
            chevronLabel.setVisible(expanded && hasSubMenu);
            configureLayout(expanded);

            if (expanded) {
                int left = ITEM_PADDING_LEFT + (root != null ? SUBMENU_INDENT : 0);
                setBorder(new EmptyBorder(6, left, 6, ITEM_PADDING_RIGHT));
            } else {
                setBorder(new EmptyBorder(6, 4, 6, 4));
            }

            if (root != null) {
                refreshVisibility();
            } else if (hasSubMenu) {
                refreshChildVisibility();
            }
            revalidate();
            repaint();
        }

        /**
         * Reorganiza os filhos do item conforme o modo expandido/recolhido, apenas
         * quando o layout precisa mudar: recolhido mostra só o ícone centralizado;
         * expandido mostra ícone, texto e chevron.
         *
         * @param expanded {@code true} se o menu estiver expandido
         */
        private void configureLayout(boolean expanded) {
            boolean collapsedNow = !expanded;
            if (collapsedLayout == collapsedNow) {
                return;
            }
            collapsedLayout = collapsedNow;
            removeAll();
            if (collapsedNow) {
                labelIcon.setHorizontalAlignment(SwingConstants.CENTER);
                add(labelIcon, BorderLayout.CENTER);
            } else {
                labelIcon.setHorizontalAlignment(SwingConstants.LEFT);
                add(labelIcon, BorderLayout.WEST);
                add(label, BorderLayout.CENTER);
                add(chevronLabel, BorderLayout.EAST);
            }
        }

        /**
         * Calcula a largura necessária para exibir o texto do item com ícone (e
         * chevron, se houver submenu), incluindo margens e recuo.
         *
         * @param fm métricas da fonte usada no menu
         * @return largura preferida em pixels
         */
        int preferredContentWidth(FontMetrics fm) {
            String text = item.getText() == null ? "" : item.getText();
            int width = ITEM_PADDING_LEFT + ITEM_PADDING_RIGHT
                    + (root != null ? SUBMENU_INDENT : 0)
                    + labelIcon.getPreferredSize().width
                    + ICON_TEXT_GAP
                    + fm.stringWidth(text);
            if (hasSubMenu) {
                width += ICON_TEXT_GAP + CHEVRON_SIZE;
            }
            return width;
        }

        /**
         * Define os sub-itens do menu, transformando este item em um grupo
         * expansível.
         *
         * @param subItems lista de sub-itens a associar
         * @param item item raiz ao qual os sub-itens pertencem
         */
        public void setSubItems(List<MenuItem> subItems, MenuItem item ) {
            hasSubMenu = true;
            label.setFont(label.getFont().deriveFont(Font.BOLD));
            chevronLabel.setVisible(expanded);
            updateChevronIcon();
            for (MenuItem subItem : subItems) {
            	subItem.root = item;
                filhos.add(subItem);
                subItem.updateView(expanded);
            }
            refreshChildVisibility();
            revalidate();
            repaint();
        }

        /**
         * Atualiza o ícone do chevron conforme o submenu esteja aberto ou fechado.
         */
        private void updateChevronIcon() {
            chevronLabel.setIcon(AppIcons.get(submenuExpanded ? AppIcon.CHEVRON_DOWN : AppIcon.CHEVRON_RIGHT,
                    CHEVRON_SIZE, mutedTextColor));
        }

		// Alterna a exibição dos sub-itens
        /**
         * Alterna a exibição dos sub-itens do grupo e atualiza o chevron.
         */
        private void toggleSubMenu() {
            submenuExpanded = !submenuExpanded;
            updateChevronIcon();
            refreshChildVisibility();
            revalidate();
            repaint();
        }

        /**
         * Recalcula a visibilidade de todos os sub-itens deste grupo.
         */
        private void refreshChildVisibility() {
            for (MenuItem filho : filhos) {
                filho.refreshVisibility();
            }
        }

        /**
         * Calcula e aplica a visibilidade deste item: itens de primeiro nível seguem
         * {@code itemVisible}; sub-itens só aparecem quando o menu está expandido, o
         * grupo raiz está visível e seu submenu está aberto.
         */
        private void refreshVisibility() {
            boolean visible = itemVisible
                    && (root == null || (CustomSideMenu.this.expanded && root.itemVisible && root.submenuExpanded));
            setVisible(visible);
        }

        /**
         * Define a visibilidade do item, propagando também para os sub-itens e
         * atualizando o estado habilitado.
         *
         * @param visible {@code true} para exibir o item
         */
        private void setItemVisible(boolean visible) {
            this.itemVisible = visible;
            setEnabled(visible);
            this.item.setEnabled(visible);
            refreshVisibility();
            if (hasSubMenu) {
                refreshChildVisibility();
            }
        }

        /**
         * Define o número exibido no badge do ícone do item.
         *
         * @param badgeNumber valor do badge; {@code <= 0} oculta o badge
         */
        public void setBadgeNumber(int badgeNumber) {
        	labelIcon.setBadgeNumber(badgeNumber);
        }

		/**
		 * Retorna o texto do item.
		 *
		 * @return o texto do item
		 */
		public String getText() {
			return this.item.getText();
		}

		/**
		 * Retorna o ícone do item.
		 *
		 * @return o ícone do item
		 */
		public Icon getIcon() {
			return this.item.getIcon();
		}

		/**
		 * Retorna a ação do item.
		 *
		 * @return a ação executada no clique, ou {@code null}
		 */
		public Consumer<CustomSideMenu.MenuItem> getAction() {
			return this.item.getAction();
		}

		/**
		 * Retorna o identificador do item.
		 *
		 * @return o id do item
		 */
		public String getId() {
			return this.item.getId();
		}

		/**
		 * Retorna o plugin de origem do item.
		 *
		 * @return o plugin de origem, ou {@code null}
		 */
		public String getPluginId() {
			return this.item.getPluginId();
		}

    }

    /**
     * Contêiner interno dos itens de menu que implementa {@link Scrollable} para
     * controlar os incrementos de rolagem e acompanhar a largura do viewport,
     * evitando rolagem horizontal.
     */
    private static final class MenuContainer extends JPanel implements Scrollable {
        private static final long serialVersionUID = 1L;

        /**
         * Retorna o tamanho preferido do viewport, igual ao tamanho preferido do
         * contêiner.
         *
         * @return dimensão preferida
         */
        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        /**
         * Retorna o incremento de rolagem por unidade.
         *
         * @param visibleRect área visível
         * @param orientation orientação da rolagem
         * @param direction direção da rolagem
         * @return incremento em pixels (16)
         */
        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        /**
         * Retorna o incremento de rolagem por bloco.
         *
         * @param visibleRect área visível
         * @param orientation orientação da rolagem
         * @param direction direção da rolagem
         * @return incremento em pixels (64)
         */
        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 64;
        }

        /**
         * Indica que o contêiner acompanha a largura do viewport, evitando rolagem
         * horizontal.
         *
         * @return sempre {@code true}
         */
        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        /**
         * Indica que o contêiner não acompanha a altura do viewport, permitindo a
         * rolagem vertical.
         *
         * @return sempre {@code false}
         */
        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /**
     * Retorna a cor informada ou um fallback quando ela é nula.
     *
     * @param color cor preferida
     * @param fallback cor de reserva
     * @return cor não nula
     */
    private static Color safeColor(Color color, Color fallback) {
        return color != null ? color : fallback;
    }

    /**
     * Mistura duas cores segundo uma proporção, saturando o fator no intervalo
     * [0, 1].
     *
     * @param from cor de origem
     * @param to cor de destino
     * @param ratio proporção da cor de destino
     * @return nova cor resultante
     */
    private static Color mix(Color from, Color to, float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        int red = Math.round(from.getRed() + (to.getRed() - from.getRed()) * clamped);
        int green = Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * clamped);
        int blue = Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * clamped);
        return new Color(red, green, blue);
    }

}
