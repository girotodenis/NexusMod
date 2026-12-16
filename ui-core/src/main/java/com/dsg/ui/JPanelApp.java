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
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.font.TextAttribute;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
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

import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.ui.FooterAction;
import com.dsg.nexusmod.ui.FooterMenuItem;
import com.dsg.ui.componente.CustomSideMenu;
import com.dsg.ui.componente.ItemMenu;
import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;
import com.dsg.ui.util.UIUtils;

public class JPanelApp extends JPanel {

	private static final long serialVersionUID = 8898685804729074138L;

	public static final String DEFAULT_HEADER_TEXT = "Cabeçalho do Aplicativo";

	private static final Logger log = LoggerFactory.getLogger(JPanelApp.class);
	
	private JPanel headerPanel;
	private JLabel headerTitleLabel;
	private boolean customHeaderVisible;
	private String headerText = DEFAULT_HEADER_TEXT;
	private boolean sideMenuExpanded = true;
	private boolean sideMenuAutoWidth = true;
	private int sideMenuWidth = CustomSideMenu.DEFAULT_EXPANDED_WIDTH;
	private Consumer<Boolean> sideMenuToggleListener;
	private JPanel sideMenuPanel;
	private JPanel contentPanel;
	private JPanel footerPanel;
	private JPanel footerActionsPanel;
	private JLabel infoLabel;
	private ControllerRoot controllerRoot;
	private final List<FooterActionEntry> footerActions = new ArrayList<>();
	private JPopupMenu openFooterPopup;
	private String openFooterPopupActionId;
	
	private static final int FOOTER_ICON_SIZE = 16;
	
	private record FooterActionEntry(String id, String pluginId, FooterAction action) {
	}
	
	CustomSideMenu sideMenu;
	List<ItemMenu> itens = new ArrayList<ItemMenu>();
	ItemMenu lastItemMenu;
	
	public JPanelApp(Class<?> classLook) {
		try {
			log.trace("constructio JPanelApp");
			updateAll(classLook);
			
			
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
	
	public JPanelApp(String classLook) {
		try {
			updateAll(classLook);
			
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
	
	 // Método para criar o cabeçalho
    private JPanel createHeaderPanel() {
        JPanel headerPanel = new JPanel();
        headerPanel.setPreferredSize(new Dimension(800, 50));
        headerPanel.setLayout(new FlowLayout(FlowLayout.LEFT));
        headerTitleLabel = new JLabel(headerText);
        headerTitleLabel.setFont(new Font("Arial", Font.BOLD, 16));
        headerPanel.add(headerTitleLabel);
        customHeaderVisible = false;
        return headerPanel;
    }

    public void setHeaderText(String text) {
        this.headerText = normalizeHeaderText(text);
        if (headerTitleLabel != null && !customHeaderVisible) {
            headerTitleLabel.setText(this.headerText);
        }
    }

    public String getHeaderText() {
        return headerText;
    }

    private static String normalizeHeaderText(String text) {
        if (text == null || text.isBlank()) {
            return DEFAULT_HEADER_TEXT;
        }
        return text.trim();
    }

    public void setSideMenuExpanded(boolean expanded) {
        this.sideMenuExpanded = expanded;
        if (sideMenu != null) {
            sideMenu.setExpanded(expanded);
        }
    }

    public boolean isSideMenuExpanded() {
        return sideMenuExpanded;
    }

    public void configureSideMenuWidth(boolean autoWidth, int width) {
        this.sideMenuAutoWidth = autoWidth;
        this.sideMenuWidth = width;
        if (sideMenu != null) {
            sideMenu.setWidthMode(autoWidth, width);
        }
    }

    public boolean isSideMenuAutoWidth() {
        return sideMenuAutoWidth;
    }

    public int getSideMenuWidth() {
        return sideMenuWidth;
    }

    public void setSideMenuToggleListener(Consumer<Boolean> listener) {
        this.sideMenuToggleListener = listener;
    }

    public void setControllerRoot(ControllerRoot controllerRoot) {
        this.controllerRoot = controllerRoot;
    }

    public void addFooterAction(FooterAction action) {
        addFooterAction(action, null);
    }

    public void addFooterAction(FooterAction action, String pluginId) {
        if (action == null) {
            return;
        }
        runOnEdt(() -> {
            String id = action.id();
            removeFooterActionInternal(id);
            footerActions.add(new FooterActionEntry(id, pluginId, action));
            renderFooterActions();
        });
    }

    public void removeFooterAction(String id) {
        runOnEdt(() -> {
            if (removeFooterActionInternal(id)) {
                renderFooterActions();
            }
        });
    }

    public void removeFooterActionsByPlugin(String pluginId) {
        if (pluginId == null) {
            return;
        }
        runOnEdt(() -> {
            boolean removed = false;
            List<FooterActionEntry> toRemove = new ArrayList<>();
            for (FooterActionEntry entry : footerActions) {
                if (pluginId.equals(entry.pluginId())) {
                    toRemove.add(entry);
                }
            }
            for (FooterActionEntry entry : toRemove) {
                if (entry.id() != null && entry.id().equals(openFooterPopupActionId)) {
                    closeFooterPopup();
                }
                footerActions.remove(entry);
                removed = true;
            }
            if (removed) {
                renderFooterActions();
            }
        });
    }

    public void refreshFooterActions() {
        runOnEdt(this::renderFooterActions);
    }

    JPopupMenu getOpenFooterPopup() {
        return openFooterPopup;
    }

    private boolean removeFooterActionInternal(String id) {
        List<FooterActionEntry> toRemove = new ArrayList<>();
        for (FooterActionEntry entry : footerActions) {
            if (id == null ? entry.id() == null : id.equals(entry.id())) {
                toRemove.add(entry);
            }
        }
        if (toRemove.isEmpty()) {
            return false;
        }
        if (openFooterPopupActionId != null
                && (id == null ? openFooterPopupActionId == null : openFooterPopupActionId.equals(id))) {
            closeFooterPopup();
        }
        footerActions.removeAll(toRemove);
        return true;
    }

    private void renderFooterActions() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::renderFooterActions);
            return;
        }
        closeFooterPopup();
        if (footerActionsPanel == null) {
            return;
        }
        footerActionsPanel.removeAll();
        List<FooterActionEntry> sorted = new ArrayList<>(footerActions);
        sorted.sort(Comparator.comparingInt(entry -> entry.action().order()));
        for (FooterActionEntry entry : sorted) {
            footerActionsPanel.add(createFooterActionComponent(entry));
        }
        footerActionsPanel.revalidate();
        footerActionsPanel.repaint();
    }

    private JLabel createFooterActionComponent(FooterActionEntry entry) {
        JLabel label = new JLabel(normalizeFooterIcon(entry.action().icon()));
        label.setToolTipText(entry.action().tooltip());
        label.setCursor(new Cursor(Cursor.HAND_CURSOR));
        label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        if (entry.action().active()) {
            label.setOpaque(true);
            label.setBackground(activeFooterBackground());
        }
        label.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    triggerFooterAction(entry, label);
                }
            }
        });
        return label;
    }

    private void triggerFooterAction(FooterActionEntry entry, JLabel anchor) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> triggerFooterAction(entry, anchor));
            return;
        }
        try {
            List<FooterMenuItem> items = entry.action().menuItems();
            if (items != null && !items.isEmpty()) {
                showFooterPopup(entry, anchor, items);
            } else {
                entry.action().onAction(controllerRoot);
            }
        } catch (RuntimeException e) {
            log.error("Erro ao executar ação de rodapé {}", entry.id(), e);
        }
    }

    private void showFooterPopup(FooterActionEntry entry, JLabel anchor, List<FooterMenuItem> items) {
        closeFooterPopup();
        JPopupMenu popup = new JPopupMenu();
        for (FooterMenuItem item : items) {
            if (item == null) {
                continue;
            }
            if (item.isSeparator()) {
                popup.add(new JSeparator());
                continue;
            }
            JMenuItem menuItem = new JMenuItem(item.text(), item.icon());
            menuItem.setEnabled(item.enabled());
            if (item.enabled() && item.action() != null) {
                menuItem.addActionListener(e -> item.action().accept(controllerRoot));
            }
            popup.add(menuItem);
        }
        popup.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                clearFooterPopup(popup);
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
                clearFooterPopup(popup);
            }
        });
        openFooterPopup = popup;
        openFooterPopupActionId = entry.id();
        if (anchor.isShowing()) {
            popup.show(anchor, 0, -popup.getPreferredSize().height);
        } else {
            popup.setVisible(true);
        }
    }

    private void clearFooterPopup(JPopupMenu popup) {
        if (openFooterPopup == popup) {
            openFooterPopup = null;
            openFooterPopupActionId = null;
        }
    }

    private void closeFooterPopup() {
        if (openFooterPopup != null) {
            JPopupMenu popup = openFooterPopup;
            openFooterPopup = null;
            openFooterPopupActionId = null;
            popup.setVisible(false);
        }
    }

    private Color activeFooterBackground() {
        Color base = footerActionsPanel != null ? footerActionsPanel.getBackground() : null;
        if (base == null) {
            base = UIManager.getColor("Panel.background");
        }
        if (base == null) {
            base = Color.LIGHT_GRAY;
        }
        Color accent = UIManager.getColor("Component.accentColor");
        if (accent == null) {
            accent = UIManager.getColor("List.selectionBackground");
        }
        if (accent == null) {
            accent = new Color(70, 130, 180);
        }
        return blend(base, accent, 0.25f);
    }

    private static Color blend(Color base, Color accent, float ratio) {
        float inverse = 1f - ratio;
        int red = Math.round(base.getRed() * inverse + accent.getRed() * ratio);
        int green = Math.round(base.getGreen() * inverse + accent.getGreen() * ratio);
        int blue = Math.round(base.getBlue() * inverse + accent.getBlue() * ratio);
        return new Color(Math.min(255, red), Math.min(255, green), Math.min(255, blue));
    }

    private static Icon normalizeFooterIcon(Icon icon) {
        if (icon == null) {
            return AppIcons.get(AppIcon.PLUGINS, FOOTER_ICON_SIZE);
        }
        int width = icon.getIconWidth();
        int height = icon.getIconHeight();
        if (width <= 0 || height <= 0) {
            return icon;
        }
        if (width == FOOTER_ICON_SIZE && height == FOOTER_ICON_SIZE) {
            return icon;
        }
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.translate(x, y);
                    g2.scale(FOOTER_ICON_SIZE / (double) width, FOOTER_ICON_SIZE / (double) height);
                    icon.paintIcon(c, g2, 0, 0);
                } finally {
                    g2.dispose();
                }
            }

            @Override
            public int getIconWidth() {
                return FOOTER_ICON_SIZE;
            }

            @Override
            public int getIconHeight() {
                return FOOTER_ICON_SIZE;
            }
        };
    }

    private static void runOnEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        } else {
            SwingUtilities.invokeLater(task);
        }
    }
    
    public void addMenuItem(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action) {
    	addMenuItem(text, icon, action, 0, null);
    }
    
    public void addMenuItem(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action, int order, String pluginId) {
    	ItemMenu item = new ItemMenu(text, icon, action, null);
    	item.setOrder(order);
    	item.setPluginId(pluginId);
    	itens.add(item);
    }
    
    public void addMenuItem(String group, String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action) {
    	addMenuItem(group, text, icon, action, 0, null);
    }
    
    public void addMenuItem(String group, String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action, int order, String pluginId) {
    	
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
    }
    

    // Método para criar o menu lateral
    private JPanel createSideMenuPanel() {
    	if(sideMenu!=null) {
    		sideMenu.removeAll();
    	}
    	sideMenu = createSideMenu();
        return sideMenu;
    }

    private CustomSideMenu createSideMenu() {
        CustomSideMenu menu = new CustomSideMenu();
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

	public void loadMenu() {
		log.trace("loadMenu");
		if(sideMenu==null) {
			sideMenu = createSideMenu();
    	}
		
    	List<ItemMenu> sorted = new ArrayList<>(itens);
    	sorted.sort(Comparator.comparingInt(ItemMenu::getOrder));
    	sorted.forEach(item->{
    		if(item.getSubItems() != null) {
    			item.getSubItems().sort(Comparator.comparingInt(ItemMenu::getOrder));
    		}
    		sideMenu.addMenuItem(item);
    	});
	}

	public void removeMenuByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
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
	}
    
    // Método para criar o conteúdo principal
    private JPanel createContentPanel() {
        JPanel contentPanel = new JPanel();
        Color padrao = contentPanel.getBackground();
        MatteBorder borda = new MatteBorder(2, 0, 2, 0, UIUtils.ajustColor(padrao, -10)); // Borda vermelha com espessura 5
        contentPanel.setBorder(borda);
        return contentPanel; // Inicializa um painel vazio
    }
    
   
    // Método para criar o rodapé
    private JPanel createFooterPanel() {
    	
    	JPanel footerPanel = new JPanel();
        footerPanel.setPreferredSize(new Dimension(800, 30));
        footerPanel.setLayout(new BorderLayout());
        
        // Progress Bar (só aparece quando o progresso > 0)
        JProgressBar progressBar = new JProgressBar(0, 100);
        progressBar.setValue(0); // Inicialmente sem progresso
        progressBar.setStringPainted(true);
        progressBar.setVisible(false); // Inicialmente invisível
        progressBar.setPreferredSize(new Dimension(800, 10)); // Altura reduzida para 10px
        footerPanel.add(progressBar, BorderLayout.NORTH);
        
        // Painel para as labels de informação e versão
        JPanel infoPanel = new JPanel();
        infoPanel.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        
        infoLabel = new JLabel();
        infoLabel.setFont(new Font("Arial", Font.PLAIN, 12));
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0.9;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(0, 10, 0, 0);
        infoPanel.add(infoLabel, gbc);
        
        JLabel versionLabel = new JLabel("Versão 1.0");
        versionLabel.setFont(new Font("Arial", Font.PLAIN, 12));
        versionLabel.setForeground(Color.BLUE);
        versionLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
        versionLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        
        Font underlinedFont = versionLabel.getFont().deriveFont(
                Collections.singletonMap(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON));
        versionLabel.setFont(underlinedFont);
        
        gbc.gridx = 1;
        gbc.weightx = 0.01;
        gbc.anchor = GridBagConstraints.EAST;
        infoPanel.add(versionLabel, gbc);
        
     // Ícone de log
        JLabel logLabel = new JLabel(AppIcons.get(AppIcon.LOGS, 16));
        logLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
        logLabel.setToolTipText("Logs");
        logLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        
        gbc.gridx = 2;
        gbc.weightx = 0.01;
        gbc.anchor = GridBagConstraints.EAST;
        gbc.insets = new Insets(0, 0, 0, 10);
        infoPanel.add(logLabel, gbc);
        
        // Container de ícones de ações contribuídas por plugins (entre Logs e Configurações)
        footerActionsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        footerActionsPanel.setOpaque(false);
        
        gbc.gridx = 3;
        gbc.weightx = 0.01;
        gbc.anchor = GridBagConstraints.EAST;
        gbc.insets = new Insets(0, 0, 0, 0);
        infoPanel.add(footerActionsPanel, gbc);
        
        // Botão de engrenagem: abre as configurações globais do sistema
        JLabel settingsLabel = new JLabel(AppIcons.get(AppIcon.SETTINGS, 16));
        settingsLabel.setCursor(new Cursor(Cursor.HAND_CURSOR));
        settingsLabel.setToolTipText("Configurações globais");
        settingsLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        settingsLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                ContextApp.getInstance().fireEvent("app.openSettings", null);
            }
        });
        
        gbc.gridx = 4;
        gbc.weightx = 0.01;
        gbc.anchor = GridBagConstraints.EAST;
        gbc.insets = new Insets(0, 0, 0, 10);
        infoPanel.add(settingsLabel, gbc);
        
        footerPanel.add(infoPanel, BorderLayout.CENTER);
        //
        // Método para atualizar o progresso
        //updateProgress(0); // Inicializa com progresso zero
        
        // Adiciona evento de clique para abrir o modal
        versionLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                showVersionModal();
            }
        });
        
        logLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
//            	showLogModal();
            	LogViewerDialog.showLogViewer(infoPanel);
            }
        });
        
        renderFooterActions();
        
        // Inicializa com progresso zero
        return footerPanel;
    }
    
 // Método para atualizar o progresso
    public void updateProgress(int value, String message) {
    	infoLabel.setText(message);
        JProgressBar progressBar = (JProgressBar) ((BorderLayout) footerPanel.getLayout())
                .getLayoutComponent(BorderLayout.NORTH);
        
        if (value > 0) {
            progressBar.setValue(value);
            progressBar.setVisible(true);
        } else {
            progressBar.setVisible(false);
        }
        footerPanel.revalidate();
        footerPanel.repaint();
    }
    
 // Método para mostrar o modal com informações da versão
    private void showVersionModal() {
    	 // Obtém a referência ao JFrame principal
        JFrame parentFrame = (JFrame) SwingUtilities.getWindowAncestor(footerPanel);
        
        // Cria o diálogo modal vinculado ao frame principal
        JDialog modal = new JDialog(parentFrame, "Informações da Versão", true);
        modal.setSize(800, 600);
        modal.setLocationRelativeTo(parentFrame); // Centraliza em relação ao frame principal
        modal.setLayout(new BorderLayout());
        modal.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        
        // Header do modal
        JPanel headerPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        JLabel titleLabel = new JLabel("Informações da Versão");
        titleLabel.setFont(new Font("Arial", Font.BOLD, 18));
        headerPanel.add(titleLabel);
        modal.add(headerPanel, BorderLayout.NORTH);
        
        // Conteúdo principal do modal
        JPanel contentPanel = new JPanel();
        contentPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        contentPanel.setLayout(new BorderLayout());
        
        // Aqui você pode adicionar o conteúdo que desejar
        JTextArea infoArea = new JTextArea();
        infoArea.setEditable(false);
        infoArea.setLineWrap(true);
        infoArea.setWrapStyleWord(true);
        infoArea.setText("Versão 1.0\n\n" +
                "Desenvolvido por: Sua Empresa\n" +
                "Data de lançamento: 01/01/2023\n\n" +
                "Descrição:\n" +
                "Este é um aplicativo Java Swing desenvolvido para...\n\n" +
                "Novidades desta versão:\n" +
                "- Recurso 1\n" +
                "- Recurso 2\n" +
                "- Correção de bugs");
        
        JScrollPane scrollPane = new JScrollPane(infoArea);
        contentPanel.add(scrollPane, BorderLayout.CENTER);
        modal.add(contentPanel, BorderLayout.CENTER);
        
        // Footer do modal com botão de fechar
        JPanel footerPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton closeButton = new JButton("Fechar");
        closeButton.addActionListener(e -> modal.dispose());
        footerPanel.add(closeButton);
        modal.add(footerPanel, BorderLayout.SOUTH);
        
        // Impede redimensionamento (opcional)
        modal.setResizable(false);
        
        // Adiciona tratamento de tecla Escape para fechar o diálogo
        modal.getRootPane().registerKeyboardAction(
                e -> modal.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );
        
        // Define o botão de fechar como default (responde ao Enter)
        modal.getRootPane().setDefaultButton(closeButton);
        
        // Exibe o modal
        modal.setVisible(true);
    }
    
 
    
    // Método para mostrar um JPanel como conteúdo do header
    public void showHeader(JPanel panel) {
    	// Limpar o painel de conteúdo existente
    	headerPanel.removeAll();
    	headerPanel.setPreferredSize(new Dimension(800, 50));
        headerPanel.setLayout(new FlowLayout(FlowLayout.LEFT));
    	
        headerPanel.add(panel);
        customHeaderVisible = true;
    	
    	// Atualizar o painel
        headerPanel.revalidate();
        headerPanel.repaint();
    }
    
 

    // Método para mostrar um JPanel como conteúdo
    public void showContent(JPanel panel) {
    	// Limpar o painel de conteúdo existente
        contentPanel.removeAll();
        contentPanel.setLayout(new BorderLayout());
        JScrollPane scrollPane = new JScrollPane(panel);
        scrollPane.setBorder(null);
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        // Adicionar o novo conteúdo ao painel de conteúdo
        contentPanel.add(scrollPane, BorderLayout.CENTER); // Adiciona o painel no centro
        // Atualizar o painel
        contentPanel.revalidate();
        contentPanel.repaint();
    }

    public void clearContent() {
        contentPanel.removeAll();
        contentPanel.revalidate();
        contentPanel.repaint();
    }
    
    public void updateAll(Class<?> classLook) {
    	updateAll(classLook.getName());
    }
    
    public void updateAll(String classLook) {
    	try {
    		log.trace("updateAll: "+classLook);
    		UIManager.setLookAndFeel(classLook);
    		rebuildShell();
		} catch (Exception e) {
			e.printStackTrace();
		}
    }

    public void updateAll(LookAndFeel lookAndFeel) {
    	try {
    		log.trace("updateAll: {}", lookAndFeel.getName());
    		UIManager.setLookAndFeel(lookAndFeel);
    		rebuildShell();
		} catch (Exception e) {
			e.printStackTrace();
		}
    }

    private void rebuildShell() {
		this.removeAll();
		setLayout(new BorderLayout());
		
		headerPanel = createHeaderPanel();
		add(headerPanel, BorderLayout.NORTH);
		
		// Menu lateral
		sideMenuPanel = createSideMenuPanel();
		add(sideMenuPanel, BorderLayout.WEST);

		// Conteúdo principal
		contentPanel = createContentPanel();
		add(contentPanel, BorderLayout.CENTER);

		// Rodapé
		footerPanel = createFooterPanel();
		add(footerPanel, BorderLayout.SOUTH);
		
		loadMenu();
		revalidate();
		repaint();
    }

	public void lastItemMenu(String id) {
    	var op = itens.stream().filter(m->m.getText().equals(id)).findFirst();
    	if(op.isPresent()){
    		lastItemMenu = op.get();
    	}
	}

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
