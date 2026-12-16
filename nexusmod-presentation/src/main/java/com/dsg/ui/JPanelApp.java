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

public class JPanelApp extends JPanel {

	private static final long serialVersionUID = 8898685804729074138L;

	public static final String DEFAULT_HEADER_TEXT = "Cabeçalho do Aplicativo";

	private static final Logger log = LoggerFactory.getLogger(JPanelApp.class);
	
	private HeaderBar headerPanel;
	private boolean sideMenuExpanded = true;
	private boolean sideMenuAutoWidth = true;
	private int sideMenuWidth = CustomSideMenu.DEFAULT_EXPANDED_WIDTH;
	private Consumer<Boolean> sideMenuToggleListener;
	private JPanel sideMenuPanel;
	private ContentHost contentPanel;
	private FooterBar footerBar;
	private UiHost controllerRoot;
	private EventBus eventBus = new HostEventBus();


	private static final int FOOTER_ICON_SIZE = 16;

	private static final int SIDE_PANEL_STRIP_WIDTH = 36;
	private static final int SIDE_PANEL_DIVIDER_SIZE = 5;
	private static final int SIDE_PANEL_FALLBACK_WINDOW_WIDTH = 1024;
	private static final int SIDE_PANEL_DEFAULT_WIDTH = 380;
	private static final int SIDE_PANEL_DEFAULT_MIN_WIDTH = 280;

	private SidePanelWorkspace workspace;
	private JSplitPane sidePanelSplit;
	private JPanel sidePanelDockContainer;
	private JPanel sidePanelStripContainer;
	private final SidePanelHost sidePanelHost = new SidePanelHost();
	private SidePanelListener sidePanelListener;
	private boolean adjustingSidePanelDivider;

	public interface SidePanelListener {
		default void onSidePanelShown(String id) {
		}

		default void onSidePanelHidden(String id) {
		}

		default void onSidePanelOpenChanged(String activeId) {
		}

		default void onSidePanelCollapsedChanged(boolean collapsed) {
		}

		default void onSidePanelWidthChanged(String id, int width) {
		}
	}

	private record FooterActionEntry(String id, String pluginId, FooterActionDefinition action) {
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
	
    public void setHeaderText(String text) {
        if (headerPanel != null) {
            headerPanel.setText(text);
        }
    }

    public String getHeaderText() {
        return headerPanel != null ? headerPanel.getText() : HeaderBar.DEFAULT_TEXT;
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

    public void setControllerRoot(UiHost controllerRoot) {
        this.controllerRoot = controllerRoot;
    }

    public void setEventBus(EventBus eventBus) {
        if (eventBus != null) {
            this.eventBus = eventBus;
            if (sideMenu != null) {
                sideMenu.setEventBus(eventBus);
            }
        }
    }

    public void addFooterAction(FooterActionDefinition action) {
        addFooterAction(action, null);
    }

    public void addFooterAction(FooterActionDefinition action, String pluginId) {
        if (footerBar != null) {
            footerBar.addFooterAction(action, pluginId);
        }
    }

    public void removeFooterAction(String id) {
        if (footerBar != null) {
            footerBar.removeFooterAction(id);
        }
    }

    public void removeFooterActionsByPlugin(String pluginId) {
        if (footerBar != null) {
            footerBar.removeFooterActionsByPlugin(pluginId);
        }
    }

    public void refreshFooterActions() {
        if (footerBar != null) {
            footerBar.refreshFooterActions();
        }
    }

    JPopupMenu getOpenFooterPopup() {
        return footerBar == null ? null : footerBar.getOpenFooterPopup();
    }

    private static Color blend(Color base, Color accent, float ratio) {
        float inverse = 1f - ratio;
        int red = Math.round(base.getRed() * inverse + accent.getRed() * ratio);
        int green = Math.round(base.getGreen() * inverse + accent.getGreen() * ratio);
        int blue = Math.round(base.getBlue() * inverse + accent.getBlue() * ratio);
        return new Color(Math.min(255, red), Math.min(255, green), Math.min(255, blue));
    }

    private static void runOnEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        } else {
            SwingUtilities.invokeLater(task);
        }
    }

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

    public void setSidePanelListener(SidePanelListener listener) {
        this.sidePanelListener = listener;
    }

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

    public void removeSidePanel(String id) {
        if (id == null) {
            return;
        }
        runOnEdtSync(() -> removeSidePanelInternal(id));
    }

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

    public boolean hasSidePanel(String id) {
        return findSidePanel(id) != null;
    }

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

    public int getSidePanelWidth(String id) {
        SidePanelHost.Entry entry = findSidePanel(id);
        return entry == null ? 0 : clampSidePanelWidth(entry, entry.width);
    }

    public int getActiveSidePanelWidth() {
        SidePanelHost.Entry entry = activeSidePanelEntry();
        if (entry == null) {
            return 0;
        }
        return entry.collapsed ? SIDE_PANEL_STRIP_WIDTH : clampSidePanelWidth(entry, entry.width);
    }

    public void openSidePanel(String id) {
        if (id == null) {
            return;
        }
        runOnEdtSync(() -> openSidePanelInternal(id));
    }

    public void closeSidePanel() {
        runOnEdtSync(() -> {
            if (sidePanelHost.activeId() != null) {
                changeSidePanelState(null, false);
            }
        });
    }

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

    public void collapseSidePanel() {
        runOnEdtSync(() -> {
            SidePanelHost.Entry entry = activeSidePanelEntry();
            if (entry == null || !entry.definition.collapsible() || entry.collapsed) {
                return;
            }
            changeSidePanelState(entry.id, true);
        });
    }

    public void expandSidePanel() {
        runOnEdtSync(() -> {
            SidePanelHost.Entry entry = activeSidePanelEntry();
            if (entry == null || !entry.collapsed) {
                return;
            }
            changeSidePanelState(entry.id, false);
        });
    }

    public boolean isSidePanelOpen() {
        return activeSidePanelEntry() != null;
    }

    public boolean isSidePanelCollapsed() {
        SidePanelHost.Entry entry = activeSidePanelEntry();
        return entry != null && entry.collapsed;
    }

    public boolean isSidePanelCollapsible() {
        SidePanelHost.Entry entry = activeSidePanelEntry();
        return entry != null && entry.definition.collapsible();
    }

    public String getActiveSidePanelId() {
        return sidePanelHost.activeId();
    }

    public SidePanelMode getActiveSidePanelMode() {
        SidePanelHost.Entry entry = activeSidePanelEntry();
        return entry == null ? null : entry.definition.mode();
    }

    JSplitPane getSidePanelSplitPane() {
        return sidePanelSplit;
    }

    SidePanelWorkspace getWorkspace() {
        return workspace;
    }

    JPanel getContentPanel() {
        return contentPanel;
    }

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

    private SidePanelHost.Entry findSidePanel(String id) {
        return sidePanelHost.find(id);
    }

    private SidePanelHost.Entry activeSidePanelEntry() {
        return sidePanelHost.active();
    }

    private void sortSidePanelEntries() {
        sidePanelHost.sort();
    }

    private List<SidePanelHost.Entry> dockedSidePanelEntries() {
        return sidePanelHost.docked();
    }

    private int clampSidePanelWidth(SidePanelHost.Entry entry, int desired) {
        int min = entry.definition.minWidth() > 0 ? entry.definition.minWidth() : SIDE_PANEL_DEFAULT_MIN_WIDTH;
        int windowWidth = availableWindowWidth();
        int rawMax = entry.definition.maxWidth() > 0 ? entry.definition.maxWidth() : windowWidth / 2;
        int max = Math.max(min, rawMax);
        return Math.max(min, Math.min(max, desired));
    }

    private int availableWindowWidth() {
        if (getWidth() > 0) {
            return getWidth();
        }
        if (workspace != null && workspace.getWidth() > 0) {
            return workspace.getWidth();
        }
        return SIDE_PANEL_FALLBACK_WINDOW_WIDTH;
    }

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
            JPanel overlay = active.collapsed ? createSidePanelStrip(active) : createSidePanelDock(active);
            if (active.collapsed) {
                sidePanelStripContainer = overlay;
            } else {
                sidePanelDockContainer = overlay;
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

    private static String sidePanelTitle(SidePanelHost.Entry entry) {
        String title = entry.definition.title();
        return title == null || title.isBlank() ? entry.id : title;
    }

    private Color sidePanelBackground() {
        Color base = UIManager.getColor("Panel.background");
        if (base == null && contentPanel != null) {
            base = contentPanel.getBackground();
        }
        return base == null ? Color.LIGHT_GRAY : base;
    }

    private Color sidePanelBorderColor() {
        Color background = sidePanelBackground();
        Color foreground = UIManager.getColor("Label.foreground");
        if (foreground == null) {
            foreground = background.darker();
        }
        return blend(background, foreground, 0.18f);
    }

    private void fireSidePanelShown(String id) {
        if (sidePanelListener != null && id != null) {
            sidePanelListener.onSidePanelShown(id);
        }
    }

    private void fireSidePanelHidden(String id) {
        if (sidePanelListener != null && id != null) {
            sidePanelListener.onSidePanelHidden(id);
        }
    }

    private void fireSidePanelOpenChanged(String activeId) {
        if (sidePanelListener != null) {
            sidePanelListener.onSidePanelOpenChanged(activeId);
        }
    }

    private void fireSidePanelCollapsedChanged(boolean collapsed) {
        if (sidePanelListener != null) {
            sidePanelListener.onSidePanelCollapsedChanged(collapsed);
        }
    }

    private void fireSidePanelWidthChanged(String id, int width) {
        if (sidePanelListener != null && id != null) {
            sidePanelListener.onSidePanelWidthChanged(id, width);
        }
    }
    
    public void addMenuItem(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action) {
    	addMenuItem(text, icon, action, 0, null);
    }
    
    public void addMenuItem(String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action, int order, String pluginId) {
    	runOnEdtSync(() -> {
    		ItemMenu item = new ItemMenu(text, icon, action, null);
    		item.setOrder(order);
    		item.setPluginId(pluginId);
    		itens.add(item);
    	});
    }
    
    public void addMenuItem(String group, String text, Icon icon, Consumer<CustomSideMenu.MenuItem> action) {
    	addMenuItem(group, text, icon, action, 0, null);
    }
    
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
    private JPanel createSideMenuPanel() {
    	if(sideMenu!=null) {
    		sideMenu.dispose();
    		sideMenu.removeAll();
    	}
    	sideMenu = createSideMenu();
        return sideMenu;
    }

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
    private ContentHost createContentPanel() {
        return new ContentHost();
    }

    public void updateProgress(int value, String message) {
        if (footerBar != null) {
            footerBar.updateProgress(value, message);
        }
    }

    // Método para mostrar um JPanel como conteúdo do header
    public void showHeader(JPanel panel) {
        if (headerPanel != null) {
            headerPanel.showContent(panel);
        }
    }

    public void showContent(JPanel panel) {
        if (contentPanel != null) {
            contentPanel.showContent(panel);
        }
    }

    public void clearContent() {
        if (contentPanel != null) {
            contentPanel.clearContent();
        }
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
		
		headerPanel = new HeaderBar();
		headerPanel.setText(DEFAULT_HEADER_TEXT);
		add(headerPanel, BorderLayout.NORTH);
		
		// Menu lateral
		sideMenuPanel = createSideMenuPanel();
		add(sideMenuPanel, BorderLayout.WEST);

		// Conteúdo principal (com camada para painel lateral dock/overlay)
		workspace = new SidePanelWorkspace();
		workspace.addComponentListener(new ComponentAdapter() {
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
		add(footerBar, BorderLayout.SOUTH);
		
		loadMenu();
		renderSidePanel();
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
