package com.dsg.ui;

import java.awt.Frame;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.controller.Controller;
import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.ControllerRoot;
import com.dsg.nexusmod.controller.MenuItem;
import com.dsg.nexusmod.model.Progress;
import com.dsg.nexusmod.osgi.OSGiFramework;
import com.dsg.nexusmod.osgi.PluginContext;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.ui.FooterAction;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.SidePanelContributor;
import com.dsg.nexusmod.ui.TaskNotificationType;
import com.dsg.nexusmod.ui.ThemeRegistry;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.ui.componente.CustomSideMenu;
import com.dsg.ui.componente.NotificacaoEvent;
import com.dsg.ui.componente.TaskNotificationManager;
import com.dsg.ui.lifecycle.LifecycleDispatcher;
import com.dsg.ui.settings.AppearanceSettings;
import com.dsg.ui.settings.GlobalSettingsController;
import com.dsg.ui.theme.ThemeManager;

public class AppController implements ControllerRoot, ControllerContent<JPanelApp> {
	
	private static final Logger log = LoggerFactory.getLogger(AppController.class);
	
	private JPanelApp panel;
	private JFrame frame;
	// Referências fracas: evita acumular controllers já descartados a cada navegação.
	private final Set<Controller> initialized = Collections.synchronizedSet(
			Collections.newSetFromMap(new WeakHashMap<>()));
	private ControllerContent<? extends JPanel> currentContent;
	private final java.util.Map<ControllerContent<?>, String> contentPluginIds =
			Collections.synchronizedMap(new WeakHashMap<>());
	private TaskNotificationManager notificationManager;
	private boolean windowStateInitialized;
	
	private OSGiFramework osgiService;
	private SettingsService settingsService;
	private ThemeRegistry themeRegistry;
	private PluginUpdateService pluginUpdateService;
	private final java.util.Map<String, java.util.Set<Controller>> controllersByPlugin = new java.util.HashMap<>();

	private static final class SidePanelRegistration {
		final String pluginId;
		final SidePanelContributor contributor;
		final ControllerContent<? extends JPanel> controller;

		SidePanelRegistration(String pluginId, SidePanelContributor contributor,
				ControllerContent<? extends JPanel> controller) {
			this.pluginId = pluginId;
			this.contributor = contributor;
			this.controller = controller;
		}
	}

	private final java.util.Map<String, SidePanelRegistration> sidePanels = new java.util.LinkedHashMap<>();
	private final java.util.Set<String> visibleSidePanels = new java.util.HashSet<>();
	private String lastOpenSidePanelId;

	private final EventBus eventBus;

	private final AbstractEventListener<OpenSettingsRequested> eventOpenSettings = (data) -> openGlobalSettings();
	
	private final AbstractEventListener<Progress> eventProgressBar = (event) -> {
		panel.updateProgress(event.getValue(), event.getMessage());
	};
	
	private final AbstractEventListener<NotificacaoEvent> eventTask = (data)->{
		if (notificationManager != null) {
			notificationManager.addNotification(data.getMensagem(), data.getTipo());
		}
	};
	
	public AppController(JPanelApp panel, JFrame frame) {
		this(panel, frame, ContextApp.defaultBus());
	}

	public AppController(JPanelApp panel, JFrame frame, EventBus eventBus) {
		this.eventBus = eventBus == null ? new HostEventBus() : eventBus;
		this.panel = panel;
		this.frame = frame;
		this.panel.setEventBus(this.eventBus);
		this.panel.setControllerRoot(this);
		this.panel.setSidePanelListener(new JPanelApp.SidePanelListener() {
			@Override
			public void onSidePanelShown(String id) {
				handleSidePanelShown(id);
			}

			@Override
			public void onSidePanelHidden(String id) {
				handleSidePanelHidden(id);
			}

			@Override
			public void onSidePanelOpenChanged(String activeId) {
				handleSidePanelOpenChanged(activeId);
			}

			@Override
			public void onSidePanelCollapsedChanged(boolean collapsed) {
				handleSidePanelCollapsedChanged(collapsed);
			}

			@Override
			public void onSidePanelWidthChanged(String id, int width) {
				handleSidePanelWidthChanged(id, width);
			}
		});
		this.notificationManager = frame == null ? null : new TaskNotificationManager(frame.getLayeredPane());
		if (frame != null) {
			frame.addWindowListener(new WindowAdapter() {
				@Override
				public void windowClosing(WindowEvent e) {
					disposeSidePanelControllers();
				}
			});
		}
		
		registerEvent(Progress.class, eventProgressBar);
		registerEvent(NotificacaoEvent.class, eventTask);
		registerEvent(OpenSettingsRequested.class, eventOpenSettings);
	}

	/**
	 * Injeta os serviços da base usados pelas telas internas (configurações
	 * globais, temas, etc.).
	 */
	public void setAppServices(OSGiFramework osgiService, SettingsService settingsService) {
		setAppServices(osgiService, settingsService, null, null);
	}

	public void setAppServices(OSGiFramework osgiService, SettingsService settingsService, ThemeRegistry themeRegistry) {
		setAppServices(osgiService, settingsService, themeRegistry, null);
	}

	public void setAppServices(OSGiFramework osgiService, SettingsService settingsService,
			ThemeRegistry themeRegistry, PluginUpdateService pluginUpdateService) {
		this.osgiService = osgiService;
		this.settingsService = settingsService;
		this.themeRegistry = themeRegistry;
		this.pluginUpdateService = pluginUpdateService;
		applySavedAppearance();
	}

	/**
	 * Aplica o tema salvo nas configurações (chamado na inicialização).
	 */
	public void applySavedTheme() {
		if (settingsService == null) {
			return;
		}
		new ThemeManager(this, settingsService, themeRegistry).apply(
				settingsService.get(ThemeManager.THEME_NS, ThemeManager.THEME_KEY, ThemeManager.DEFAULT_THEME));
		applySavedAppearance();
	}

	/**
	 * Aplica texto do cabeçalho e estado inicial do menu lateral persistidos nas
	 * configurações globais de aparência.
	 */
	public void applySavedAppearance() {
		if (settingsService == null || panel == null) {
			return;
		}
		AppearanceSettings appearance = new AppearanceSettings(settingsService);
		panel.setHeaderText(appearance.headerText());
		panel.configureSideMenuWidth(appearance.menuWidthAuto(), appearance.menuWidth());
		panel.setSideMenuExpanded(appearance.initialMenuExpanded());
		panel.setSideMenuToggleListener(appearance::rememberMenuState);
		applySavedWindowState(appearance);
	}

	private void applySavedWindowState(AppearanceSettings appearance) {
		if (frame == null || windowStateInitialized) {
			return;
		}
		windowStateInitialized = true;
		SwingUtilities.invokeLater(() -> {
			if (frame == null) {
				return;
			}
			frame.addWindowStateListener(e -> {
				boolean wasMaximized = (e.getOldState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
				boolean nowMaximized = (e.getNewState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
				if (wasMaximized != nowMaximized) {
					appearance.rememberWindowState(nowMaximized);
				}
			});
			frame.addWindowListener(new WindowAdapter() {
				@Override
				public void windowClosing(WindowEvent e) {
					boolean maximized = (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
					appearance.rememberWindowState(maximized);
				}
			});
			if (appearance.initialWindowMaximized()) {
				frame.setExtendedState(frame.getExtendedState() | Frame.MAXIMIZED_BOTH);
			} else if (appearance.windowStartupMode() == AppearanceSettings.WindowStartupMode.NORMAL) {
				frame.setExtendedState(Frame.NORMAL);
			}
		});
	}

	public void openGlobalSettings() {
		if (osgiService == null || settingsService == null) {
			log.warn("Serviços da base ainda não inicializados");
			return;
		}
		if (panel != null) {
			panel.setSideMenuExpanded(false);
		}
		showContent(new GlobalSettingsController(this, osgiService, settingsService,
				new ThemeManager(this, settingsService, themeRegistry), pluginUpdateService));
	}
	
	private void show(CustomSideMenu.MenuItem itemMenu, ControllerContent<? extends JPanel> controller) {
		showContent(controller, itemMenu == null ? null : itemMenu.getPluginId());
	}
	
	
	public void header(ControllerContent<? extends JPanel> controller) {
		if(controller == null) {
			return;
		}
		initializeIfNeeded(controller);
		log.trace("onChange: {}", controller.getClass().getSimpleName());
		LifecycleDispatcher.change(controller, this);
		getPanel().showHeader(controller.getPanel());
	}
	

	public void showContent(ControllerContent<? extends JPanel> controller) {
		showContent(controller, null);
	}

	private void showContent(ControllerContent<? extends JPanel> controller, String pluginId) {
		
		if(controller == null) {
			return;
		}

		hideCurrent(controller);
		initializeIfNeeded(controller);

		log.trace("onChange: {}", controller.getClass().getSimpleName());
		LifecycleDispatcher.change(controller, this);

		currentContent = controller;
		if (pluginId != null) {
			contentPluginIds.put(controller, pluginId);
		}
		
		getPanel().showContent( controller.getPanel() );
		
	}

	private void initializeIfNeeded(ControllerContent<? extends JPanel> controller) {
		if(!initialized.contains(controller)) {
			log.trace("onInit: {}", controller.getClass().getSimpleName());
			LifecycleDispatcher.init(controller, this);
			initialized.add(controller);
		}
	}

	private void hideCurrent(ControllerContent<?> next) {
		if (currentContent == null || currentContent == next) {
			return;
		}
		ControllerContent<?> previous = currentContent;
		currentContent = null;
		try {
			log.trace("onHide: {}", previous.getClass().getSimpleName());
			LifecycleDispatcher.hide(previous, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar onHide de {}", previous.getClass().getSimpleName(), e);
		}
	}

	private void disposeController(Controller controller, boolean wasVisible) {
		if (wasVisible) {
			try {
				LifecycleDispatcher.hide(controller, this);
			} catch (RuntimeException e) {
				log.error("Erro ao executar onHide de {}", controller.getClass().getSimpleName(), e);
			}
		}
		try {
			LifecycleDispatcher.dispose(controller, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar onDispose de {}", controller.getClass().getSimpleName(), e);
		}
	}

	@Override
	public JPanelApp getPanel() {
		return panel;
	}

	@Override
	public void addMenuItem(MenuItem menuItem) {
		if (menuItem.getPluginId() == null && PluginContext.current() != null) {
			menuItem.setPluginId(PluginContext.current().getPluginId());
		}
		
		int order = menuItem.getOrder();
		String pluginId = menuItem.getPluginId();
		if (menuItem.getGroup() == null) {
			getPanel().addMenuItem(menuItem.getText(), menuItem.getIcon(), (item) -> show(item, menuItem.getController()), order, pluginId);
		} else {
			getPanel().addMenuItem(menuItem.getGroup(), menuItem.getText(), menuItem.getIcon(), (item) -> show(item, menuItem.getController()), order, pluginId);
		}
	}
	
	public void addController(Controller controller) {
		addController(controller, null);
	}

	public void addController(Controller controller, String pluginId) {
		if (pluginId != null) {
			controllersByPlugin.computeIfAbsent(pluginId, k -> new java.util.HashSet<>()).add(controller);
		}
		log.trace("onInit: {}", controller.getClass().getSimpleName());
		LifecycleDispatcher.init(controller, this);
	}

	@Override
	public void removeMenuByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		removeSidePanelsByPlugin(pluginId);
		getPanel().removeFooterActionsByPlugin(pluginId);
		getPanel().removeMenuByPlugin(pluginId);

		if (currentContent != null && pluginId.equals(contentPluginIds.get(currentContent))) {
			ControllerContent<?> previous = currentContent;
			currentContent = null;
			contentPluginIds.remove(previous);
			disposeController(previous, true);
			getPanel().clearContent();
		}
		
		java.util.Set<Controller> controllers = controllersByPlugin.remove(pluginId);
		if (controllers != null) {
			controllers.forEach(c -> {
				boolean wasVisible = (c == currentContent);
				if (wasVisible) {
					currentContent = null;
					contentPluginIds.remove(c);
					getPanel().clearContent();
				}
				log.trace("removendo controller: {}", c.getClass().getSimpleName());
				disposeController(c, wasVisible);
			});
		}
	}
	
	public void addSidePanel(SidePanelContributor contributor) {
		addSidePanel(contributor, null);
	}

	public void addSidePanel(SidePanelContributor contributor, String pluginId) {
		if (contributor == null || contributor.id() == null || contributor.id().isBlank()) {
			return;
		}
		String resolvedPluginId = pluginId;
		com.dsg.nexusmod.osgi.Plugin current = PluginContext.current();
		if (current != null) {
			resolvedPluginId = current.getPluginId();
		}
		String id = contributor.id();
		if (sidePanels.containsKey(id)) {
			removeSidePanel(id);
		}
		ControllerContent<? extends JPanel> controller = null;
		try {
			controller = contributor.createController();
		} catch (RuntimeException e) {
			log.error("Erro ao criar controller do painel lateral {}", id, e);
		}
		JPanel content = controller == null ? null : controller.getPanel();
		if (content == null) {
			content = new JPanel();
		}
		sidePanels.put(id, new SidePanelRegistration(resolvedPluginId, contributor, controller));
		panel.addSidePanel(contributor, resolvedPluginId, content);

		AppearanceSettings settings = appearanceSettings();
		if (settings != null) {
			int savedWidth = settings.sidePanelWidth(id, -1);
			boolean collapsed = settings.sidePanelCollapsed(id, contributor.startCollapsed());
			panel.applySidePanelState(id, savedWidth > 0 ? savedWidth : null, collapsed);
			if (settings.sidePanelOpen(id) && shouldRestoreSidePanel(id, settings)) {
				panel.openSidePanel(id);
			}
		}
	}

	private boolean shouldRestoreSidePanel(String id, AppearanceSettings settings) {
		String active = settings.activeSidePanel();
		return active == null || active.isBlank() || active.equals(id) || !sidePanels.containsKey(active);
	}

	public void removeSidePanel(String id) {
		if (id == null) {
			return;
		}
		SidePanelRegistration registration = sidePanels.get(id);
		if (registration == null) {
			return;
		}
		panel.removeSidePanel(id);
		sidePanels.remove(id);
		visibleSidePanels.remove(id);
		if (id.equals(lastOpenSidePanelId)) {
			lastOpenSidePanelId = null;
		}
		ControllerContent<? extends JPanel> controller = registration.controller;
		if (controller != null) {
			try {
				LifecycleDispatcher.dispose(controller, this);
			} catch (RuntimeException e) {
				log.error("Erro ao executar onDispose do painel lateral {}", id, e);
			}
		}
		if (controller != null) {
			initialized.remove(controller);
		}
	}

	public void removeSidePanelsByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		List<String> ids = new ArrayList<>();
		for (java.util.Map.Entry<String, SidePanelRegistration> entry : sidePanels.entrySet()) {
			if (pluginId.equals(entry.getValue().pluginId)) {
				ids.add(entry.getKey());
			}
		}
		for (String id : ids) {
			removeSidePanel(id);
		}
	}

	@Override
	public void openSidePanel(String id) {
		if (id == null || !sidePanels.containsKey(id)) {
			log.warn("Painel lateral não encontrado: {}", id);
			return;
		}
		panel.openSidePanel(id);
	}

	@Override
	public void closeSidePanel() {
		panel.closeSidePanel();
	}

	@Override
	public void toggleSidePanel(String id) {
		if (id == null || !sidePanels.containsKey(id)) {
			return;
		}
		panel.toggleSidePanel(id);
	}

	@Override
	public void collapseSidePanel() {
		panel.collapseSidePanel();
	}

	@Override
	public void expandSidePanel() {
		panel.expandSidePanel();
	}

	@Override
	public boolean isSidePanelOpen() {
		return panel.isSidePanelOpen();
	}

	@Override
	public boolean isSidePanelCollapsed() {
		return panel.isSidePanelCollapsed();
	}

	private AppearanceSettings appearanceSettings() {
		return settingsService == null ? null : new AppearanceSettings(settingsService);
	}

	private void handleSidePanelShown(String id) {
		SidePanelRegistration registration = sidePanels.get(id);
		if (registration == null || registration.controller == null) {
			visibleSidePanels.add(id);
			return;
		}
		ControllerContent<? extends JPanel> controller = registration.controller;
		try {
			initializeIfNeeded(controller);
			LifecycleDispatcher.change(controller, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar lifecycle do painel lateral {}", id, e);
		}
		visibleSidePanels.add(id);
	}

	private void handleSidePanelHidden(String id) {
		if (!visibleSidePanels.remove(id)) {
			return;
		}
		SidePanelRegistration registration = sidePanels.get(id);
		if (registration == null || registration.controller == null) {
			return;
		}
		try {
			LifecycleDispatcher.hide(registration.controller, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar onHide do painel lateral {}", id, e);
		}
	}

	private void handleSidePanelOpenChanged(String activeId) {
		AppearanceSettings settings = appearanceSettings();
		String previous = lastOpenSidePanelId;
		if (settings != null) {
			if (previous != null && !previous.equals(activeId)) {
				settings.saveSidePanelOpen(previous, false);
			}
			if (activeId != null) {
				settings.saveSidePanelOpen(activeId, true);
				settings.saveActiveSidePanel(activeId);
			} else {
				settings.saveActiveSidePanel("");
			}
		}
		lastOpenSidePanelId = activeId;
	}

	private void handleSidePanelCollapsedChanged(boolean collapsed) {
		String activeId = panel.getActiveSidePanelId();
		AppearanceSettings settings = appearanceSettings();
		if (activeId != null && settings != null) {
			settings.saveSidePanelCollapsed(activeId, collapsed);
		}
	}

	private void handleSidePanelWidthChanged(String id, int width) {
		AppearanceSettings settings = appearanceSettings();
		if (settings != null) {
			settings.saveSidePanelWidth(id, width);
		}
	}

	private void disposeSidePanelControllers() {
		for (String id : new HashSet<>(visibleSidePanels)) {
			SidePanelRegistration registration = sidePanels.get(id);
			if (registration != null && registration.controller != null) {
				try {
					LifecycleDispatcher.hide(registration.controller, this);
				} catch (RuntimeException e) {
					log.error("Erro ao executar onHide do painel lateral {}", id, e);
				}
			}
		}
		visibleSidePanels.clear();
		for (java.util.Map.Entry<String, SidePanelRegistration> entry : sidePanels.entrySet()) {
			ControllerContent<? extends JPanel> controller = entry.getValue().controller;
			if (controller != null) {
				try {
					LifecycleDispatcher.dispose(controller, this);
				} catch (RuntimeException e) {
					log.error("Erro ao executar onDispose do painel lateral {}", entry.getKey(), e);
				}
			}
		}
	}

	public void addFooterAction(FooterAction action) {
		addFooterAction(action, null);
	}

	public void addFooterAction(FooterAction action, String pluginId) {
		if (action == null) {
			return;
		}
		String resolvedPluginId = pluginId;
		com.dsg.nexusmod.osgi.Plugin current = PluginContext.current();
		if (current != null) {
			resolvedPluginId = current.getPluginId();
		}
		getPanel().addFooterAction(action, resolvedPluginId);
	}

	public void removeFooterAction(String id) {
		getPanel().removeFooterAction(id);
	}

	public void removeFooterActionsByPlugin(String pluginId) {
		getPanel().removeFooterActionsByPlugin(pluginId);
	}

	@Override
	public void refreshFooterActions() {
		getPanel().refreshFooterActions();
	}

	@Override
	public <T> void fireEvent(T event) {
		eventBus.publish(event);
	}

	@Override
	@Deprecated
	public <T> void fireEvent(String event, T date) {
		if (eventBus instanceof HostEventBus hostEventBus) {
			hostEventBus.fireEvent(event, date);
		} else if (date != null) {
			eventBus.publish(date);
		} else {
			log.warn("EventBus {} não suporta eventos legados por chave '{}'", eventBus.getClass().getName(), event);
		}
	}

	@Override
	public <T> void menuEvent(String menu, String event, T date) {
		fireEvent(String.format("com.dsg.ui.componente.CustomSideMenu$MenuItem.%s.%s", menu, event), date);
	}

	@Override
	public <T> void registerEvent(Class<T> eventClass, AbstractEventListener<T> eventListener) {
		if (eventBus instanceof HostEventBus hostEventBus) {
			hostEventBus.registerEvent(eventClass, eventListener);
		} else {
			eventBus.subscribe(eventClass, eventListener::handleEvent);
		}
	}

	@Override
	@Deprecated
	public <T> void registerEvent(String event, AbstractEventListener<T> eventListener) {
		if (eventBus instanceof HostEventBus hostEventBus) {
			hostEventBus.registerEvent(event, eventListener);
		} else {
			log.warn("EventBus {} não suporta registro legado por chave '{}'", eventBus.getClass().getName(), event);
		}
	}

	@Override
	public void addNotification(String message, TaskNotificationType type) {
		eventBus.publish(new NotificacaoEvent(message, type));
	}

	@Override
	public void removeMenu(String itemMenu) {

		getPanel().removeMenu(itemMenu);
	}

	@Override
	public JFrame getFrame() {
		return frame;
	}
	
	
	public void updateAll(Class lookAndFeel) {
		log.trace("{} updateAll",this.getClass().getSimpleName());
		getPanel().updateAll(lookAndFeel);
	}

	public void updateAll(javax.swing.LookAndFeel lookAndFeel) {
		log.trace("{} updateAll", this.getClass().getSimpleName());
		getPanel().updateAll(lookAndFeel);
	}

}

