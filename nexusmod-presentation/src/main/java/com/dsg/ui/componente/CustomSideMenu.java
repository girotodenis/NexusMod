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

// Classe para o menu lateral
public class CustomSideMenu extends JPanel {
    public static final int DEFAULT_EXPANDED_WIDTH = 250;
    public static final int DEFAULT_COLLAPSED_WIDTH = 64;
    public static final int MIN_EXPANDED_WIDTH = 180;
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

	private boolean expanded = true;
    private boolean autoWidth = true;
    private int configuredExpandedWidth = DEFAULT_EXPANDED_WIDTH;
    private int currentExpandedWidth = DEFAULT_EXPANDED_WIDTH;
    private final int collapsedWidth = DEFAULT_COLLAPSED_WIDTH;
    private final List<MenuItem> menuItems = new ArrayList<>();

    private final JPanel menuContainer;
    private final JButton toggleButton;
    private final Color sidebarColor;
    private final Color menuContainerColor;
    private final Color itemMenuColor;
    private final Color hoverColor;
    private final Color selectedColor;
    private final Color selectedBarColor;
    private final Color textColor;
    private final Color mutedTextColor;
    private Consumer<Boolean> toggleListener;
    private EventBus eventBus;
    private Subscription toggleSubscription;

    public CustomSideMenu() {
    	this(new HostEventBus());
    }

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
     * fixa no valor informado.
     */
    public void setWidthMode(boolean autoWidth, int width) {
        this.autoWidth = autoWidth;
        this.configuredExpandedWidth = clampExpandedWidth(width);
        applyExpandedState();
    }

    public boolean isAutoWidth() {
        return autoWidth;
    }

    public int getConfiguredExpandedWidth() {
        return configuredExpandedWidth;
    }

    public int getExpandedWidth() {
        return currentExpandedWidth;
    }

    // Método para alternar entre expandir e encolher o menu
    private void toggleMenu() {
        expanded = !expanded;
        applyExpandedState();
        if (toggleListener != null) {
            toggleListener.accept(expanded);
        }
    }

    /**
     * Define o estado expandido/encolhido sem notificar o usuário.
     */
    public void setExpanded(boolean expanded) {
        if (this.expanded != expanded) {
            this.expanded = expanded;
            applyExpandedState();
        }
    }

    public boolean isExpanded() {
        return expanded;
    }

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

    public void setToggleListener(Consumer<Boolean> toggleListener) {
        this.toggleListener = toggleListener;
    }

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

    private static int clampExpandedWidth(int width) {
        if (width <= 0) {
            return DEFAULT_EXPANDED_WIDTH;
        }
        return Math.max(MIN_EXPANDED_WIDTH, Math.min(MAX_EXPANDED_WIDTH, width));
    }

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

    private Font menuFont() {
        Font base = UIManager.getFont("Label.font");
        if (base == null) {
            base = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
        }
        return base.deriveFont(14f);
    }

    // Método para adicionar um item de menu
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

    public void clearMenu() {
		for (MenuItem menuItem : new ArrayList<>(menuItems)) {
			menuItem.disposeBusEvents();
		}
		menuItems.clear();
		menuContainer.removeAll();
		applyExpandedState();
	}

    public void dispose() {
		if (toggleSubscription != null) {
			toggleSubscription.unsubscribe();
			toggleSubscription = null;
		}
		toggleListener = null;
		clearMenu();
	}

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

    // Classe interna para representar um item de menu
    public class MenuItem extends JPanel {

    	private static final long serialVersionUID = 5652164465879606302L;

    	private final ItemMenu item;
    	private LabelWithBadge labelIcon;
		private final JLabel label;
		private final JLabel chevronLabel;
        private boolean submenuExpanded = false;
        private boolean hovered = false;
        private boolean selected = false;
        private boolean itemVisible = true;
        private boolean hasSubMenu = false;
        private boolean collapsedLayout = false;
        protected MenuItem root;
        private final List<CustomSideMenu.MenuItem> filhos = new ArrayList<CustomSideMenu.MenuItem>();

        private Subscription badgeSubscription;
        private Subscription visibilitySubscription;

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

        private boolean matchesMenu(String menuId) {
        	if (menuId == null) {
        		return false;
        	}
        	String id = this.item.getId();
        	return id.equals(menuId) || id.endsWith("." + menuId);
        }

        private void unregisterBusEvents(EventBus bus) {
        	disposeBusEvents();
        }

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

        private void installMouseListeners(Component... components) {
            MouseAdapter adapter = new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (!isEnabled() || !SwingUtilities.isLeftMouseButton(e)) {
                        return;
                    }
                    handleClick();
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    if (isEnabled()) {
                        setHovered(true);
                    }
                }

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

        private void handleClick() {
            if (hasSubMenu) {
                toggleSubMenu();
            } else if (item.getAction() != null) {
                clearSelection();
                setSelected(true);
                item.getAction().accept(CustomSideMenu.MenuItem.this);
            }
        }

        private void clearSelection() {
            for (MenuItem menuItem : menuItems) {
                menuItem.setSelected(false);
            }
        }

        private void setHovered(boolean hovered) {
            if (this.hovered != hovered) {
                this.hovered = hovered;
                repaint();
            }
        }

        private void setSelected(boolean selected) {
            if (this.selected != selected) {
                this.selected = selected;
                repaint();
            }
        }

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

        // Define os sub-itens do menu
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

        private void updateChevronIcon() {
            chevronLabel.setIcon(AppIcons.get(submenuExpanded ? AppIcon.CHEVRON_DOWN : AppIcon.CHEVRON_RIGHT,
                    CHEVRON_SIZE, mutedTextColor));
        }

		// Alterna a exibição dos sub-itens
        private void toggleSubMenu() {
            submenuExpanded = !submenuExpanded;
            updateChevronIcon();
            refreshChildVisibility();
            revalidate();
            repaint();
        }

        private void refreshChildVisibility() {
            for (MenuItem filho : filhos) {
                filho.refreshVisibility();
            }
        }

        private void refreshVisibility() {
            boolean visible = itemVisible
                    && (root == null || (CustomSideMenu.this.expanded && root.itemVisible && root.submenuExpanded));
            setVisible(visible);
        }

        private void setItemVisible(boolean visible) {
            this.itemVisible = visible;
            setEnabled(visible);
            this.item.setEnabled(visible);
            refreshVisibility();
            if (hasSubMenu) {
                refreshChildVisibility();
            }
        }

        public void setBadgeNumber(int badgeNumber) {
        	labelIcon.setBadgeNumber(badgeNumber);
        }

		public String getText() {
			return this.item.getText();
		}

		public Icon getIcon() {
			return this.item.getIcon();
		}

		public Consumer<CustomSideMenu.MenuItem> getAction() {
			return this.item.getAction();
		}

		public String getId() {
			return this.item.getId();
		}

		public String getPluginId() {
			return this.item.getPluginId();
		}

    }

    private static final class MenuContainer extends JPanel implements Scrollable {
        private static final long serialVersionUID = 1L;

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 64;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    private static Color safeColor(Color color, Color fallback) {
        return color != null ? color : fallback;
    }

    private static Color mix(Color from, Color to, float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        int red = Math.round(from.getRed() + (to.getRed() - from.getRed()) * clamped);
        int green = Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * clamped);
        int blue = Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * clamped);
        return new Color(red, green, blue);
    }

}
