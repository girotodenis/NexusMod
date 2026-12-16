package com.dsg.ui;

import java.awt.Component;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.controller.AbstractEventListener;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.events.PluginUnloaded;
import com.dsg.nexusmod.model.Progress;
import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.nexusmod.ui.TaskNotificationType;
import com.dsg.nexusmod.ui.ThemeRegistry;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.ui.componente.CustomSideMenu;
import com.dsg.ui.componente.NotificacaoEvent;
import com.dsg.ui.componente.TaskNotificationManager;
import com.dsg.ui.contract.UiAdapters;
import com.dsg.ui.lifecycle.LifecycleDispatcher;
import com.dsg.ui.settings.AppearanceSettings;
import com.dsg.ui.settings.GlobalSettingsController;
import com.dsg.ui.theme.ThemeManager;

/**
 * Controller raiz da apresentação Swing. Implementa os contratos puros
 * {@link UiHost} e traduz definições declarativas da API em componentes Swing.
 */
public class AppController implements UiHost {

	private static final Logger log = LoggerFactory.getLogger(AppController.class);

	private JPanelApp panel;
	private final JFrame frame;
	private final LifecycleDispatcher lifecycle = new LifecycleDispatcher();
	private final Set<Object> initialized = Collections.synchronizedSet(
			Collections.newSetFromMap(new WeakHashMap<>()));
	private Object currentContent;
	private Object currentScreenDefinition;
	private final Map<Object, String> contentPluginIds = Collections.synchronizedMap(new WeakHashMap<>());
	private TaskNotificationManager notificationManager;
	private final WindowStateStore windowStateStore = new WindowStateStore();

	private PluginManagementUseCase pluginManagement;
	private SettingsService settingsService;
	private ThemeRegistry themeRegistry;
	private PluginUpdateService pluginUpdateService;

	private final Map<String, ScreenDefinition> screens = new LinkedHashMap<>();
	private final Map<String, String> screenPluginIds = new HashMap<>();
	private final Map<String, Set<Object>> controllersByPlugin = new HashMap<>();

	private static final class SidePanelRegistration {
		final String pluginId;
		final SidePanelDefinition definition;
		volatile Object controller;
		volatile JComponent component;

		SidePanelRegistration(String pluginId, SidePanelDefinition definition) {
			this.pluginId = pluginId;
			this.definition = definition;
		}
	}

	private final Map<String, SidePanelRegistration> sidePanels = new LinkedHashMap<>();
	private final Set<String> visibleSidePanels = new HashSet<>();
	private String lastOpenSidePanelId;

	private final EventBus eventBus;

	private final AbstractEventListener<OpenSettingsRequested> eventOpenSettings = (data) -> openGlobalSettings();
	private final AbstractEventListener<Progress> eventProgressBar = (event) -> {
		panel.updateProgress(event.getValue(), event.getMessage());
	};
	private final AbstractEventListener<NotificacaoEvent> eventTask = (data) -> {
		if (notificationManager != null) {
			notificationManager.addNotification(data.getMensagem(), data.getTipo());
		}
	};

	public AppController(JPanelApp panel, JFrame frame) {
		this(panel, frame, new HostEventBus());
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

		this.eventBus.subscribe(Progress.class, this.eventProgressBar::handleEvent);
		this.eventBus.subscribe(NotificacaoEvent.class, this.eventTask::handleEvent);
		this.eventBus.subscribe(OpenSettingsRequested.class, this.eventOpenSettings::handleEvent);
		this.eventBus.subscribe(PluginUnloaded.class, event -> SwingUtilities.invokeLater(
				() -> removeMenuByPlugin(event.pluginId())));
	}

	public JPanelApp getPanel() {
		return panel;
	}

	public void setAppServices(PluginManagementUseCase pluginManagement, SettingsService settingsService) {
		setAppServices(pluginManagement, settingsService, null, null);
	}

	public void setAppServices(PluginManagementUseCase pluginManagement, SettingsService settingsService,
			ThemeRegistry themeRegistry) {
		setAppServices(pluginManagement, settingsService, themeRegistry, null);
	}

	public void setAppServices(PluginManagementUseCase pluginManagement, SettingsService settingsService,
			ThemeRegistry themeRegistry, PluginUpdateService pluginUpdateService) {
		this.pluginManagement = pluginManagement;
		this.settingsService = settingsService;
		this.themeRegistry = themeRegistry;
		this.pluginUpdateService = pluginUpdateService;
		applySavedAppearance();
	}

	public void applySavedTheme() {
		if (settingsService == null) {
			return;
		}
		new ThemeManager(this, settingsService, themeRegistry).apply(
				settingsService.get(ThemeManager.THEME_NS, ThemeManager.THEME_KEY, ThemeManager.DEFAULT_THEME));
		applySavedAppearance();
	}

	public void applySavedAppearance() {
		if (settingsService == null || panel == null) {
			return;
		}
		runOnEdtSync(() -> {
			AppearanceSettings appearance = new AppearanceSettings(settingsService);
			panel.setHeaderText(appearance.headerText());
			panel.configureSideMenuWidth(appearance.menuWidthAuto(), appearance.menuWidth());
			panel.setSideMenuExpanded(appearance.initialMenuExpanded());
			panel.setSideMenuToggleListener(appearance::rememberMenuState);
			windowStateStore.apply(frame, appearance);
		});
	}

	public void openGlobalSettings() {
		if (pluginManagement == null || settingsService == null) {
			log.warn("Serviços da base ainda não inicializados");
			return;
		}
		runOnEdtSync(() -> {
			if (panel != null) {
				panel.setSideMenuExpanded(false);
			}
			showContent(new GlobalSettingsController(this, pluginManagement, settingsService,
					new ThemeManager(this, settingsService, themeRegistry), pluginUpdateService));
		});
	}

	@Override
	public void addMenuItem(ScreenDefinition screen) {
		addMenuItem(screen, null);
	}

	public void addMenuItem(ScreenDefinition screen, String pluginId) {
		if (screen == null || screen.id() == null) {
			return;
		}
		runOnEdtSync(() -> {
			screens.put(screen.id(), screen);
			if (pluginId != null) {
				screenPluginIds.put(screen.id(), pluginId);
				contentPluginIds.put(screen, pluginId);
			}
			Object icon = UiAdapters.icon(screen.iconDescription(), "FileView.fileIcon");
			Runnable action = () -> openScreen(screen);
			log.debug("Registrando menu {} (plugin={})", screen.id(), pluginId);
			panel.addMenuItem(screen.group(), screen.title(), (javax.swing.Icon) icon,
					item -> action.run(), screen.order(), pluginId);
		});
	}

	@Override
	public void openScreen(ScreenDefinition screen) {
		if (screen == null) {
			return;
		}
		runOnEdtSync(() -> {
			String pluginId = screenPluginIds.get(screen.id());
			Object controller = screen.create();
			showScreen(controller, screen, pluginId);
		});
	}

	@Override
	public void showContent(Object screen) {
		if (screen == null) {
			return;
		}
		runOnEdtSync(() -> showScreen(screen, null, null));
	}

	public void showContent(Object screen, String pluginId) {
		if (screen == null) {
			return;
		}
		runOnEdtSync(() -> {
			if (pluginId != null) {
				contentPluginIds.put(screen, pluginId);
			}
			showScreen(screen, null, pluginId);
		});
	}

	private void showScreen(Object controller, ScreenDefinition definitionOverride, String pluginId) {
		if (controller == null) {
			return;
		}
		hideCurrent(controller);
		if (!initialized.contains(controller)) {
			lifecycle.init(controller, this);
			initialized.add(controller);
		}
		lifecycle.change(controller, this);
		currentContent = controller;
		currentScreenDefinition = definitionOverride;
		if (pluginId != null) {
			contentPluginIds.put(controller, pluginId);
		}
		JComponent view = UiAdapters.view(controller);
		if (view instanceof JComponent) {
			panel.showContent(view instanceof JPanel ? (JPanel) view : wrap(view));
		}
	}

	private static JPanel wrap(Component component) {
		JPanel holder = new JPanel();
		holder.add(component);
		return holder;
	}

	private void hideCurrent(Object next) {
		if (currentContent == null || currentContent == next) {
			return;
		}
		Object previous = currentContent;
		ScreenDefinition previousDefinition = (ScreenDefinition) currentScreenDefinition;
		currentContent = null;
		currentScreenDefinition = null;
		try {
			lifecycle.hide(previous, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar onHide de {}", previous.getClass().getSimpleName(), e);
		}
		try {
			lifecycle.dispose(previous, this);
			initialized.remove(previous);
			if (previousDefinition != null) {
				previousDefinition.dispose(previous);
			}
		} catch (RuntimeException e) {
			log.error("Erro ao descartar tela {}", previousDefinition == null ? "" : previousDefinition.id(), e);
		}
	}

	private void disposeController(Object controller, boolean wasVisible) {
		if (wasVisible) {
			try {
				lifecycle.hide(controller, this);
			} catch (RuntimeException e) {
				log.error("Erro ao executar onHide de {}", controller.getClass().getSimpleName(), e);
			}
		}
		try {
			lifecycle.dispose(controller, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar onDispose de {}", controller.getClass().getSimpleName(), e);
		}
		initialized.remove(controller);
	}

	public void addController(Object controller, String pluginId) {
		if (controller == null) {
			return;
		}
		runOnEdtSync(() -> {
			if (pluginId != null) {
				controllersByPlugin.computeIfAbsent(pluginId, k -> new HashSet<>()).add(controller);
			}
			if (!initialized.contains(controller)) {
				lifecycle.init(controller, this);
				initialized.add(controller);
			}
		});
	}

	@Override
	public void removeMenuByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		runOnEdtSync(() -> {
			removeSidePanelsByPlugin(pluginId);
			panel.removeFooterActionsByPlugin(pluginId);
			panel.removeMenuByPlugin(pluginId);
			for (Map.Entry<String, ScreenDefinition> entry : new ArrayList<>(screens.entrySet())) {
				if (pluginId.equals(screenPluginIds.get(entry.getKey()))) {
					screens.remove(entry.getKey());
					screenPluginIds.remove(entry.getKey());
					contentPluginIds.remove(entry.getValue());
				}
			}
			if (currentContent != null && pluginId.equals(contentPluginIds.get(currentContent))) {
				Object previous = currentContent;
				hideCurrent(null);
				contentPluginIds.remove(previous);
				panel.clearContent();
			}
			Set<Object> controllers = controllersByPlugin.remove(pluginId);
			if (controllers != null) {
				for (Object controller : controllers) {
					boolean wasVisible = controller == currentContent;
					if (wasVisible) {
						hideCurrent(null);
						contentPluginIds.remove(controller);
						panel.clearContent();
					}
					disposeController(controller, wasVisible);
				}
			}
		});
	}

	public void addSidePanel(SidePanelDefinition definition, String pluginId) {
		if (definition == null || definition.id() == null || definition.id().isBlank()) {
			return;
		}
		runOnEdtSync(() -> {
			String id = definition.id();
			if (sidePanels.containsKey(id)) {
				removeSidePanel(id);
			}
			sidePanels.put(id, new SidePanelRegistration(pluginId, definition));
			panel.addSidePanel(definition, pluginId, new JPanel());

			AppearanceSettings settings = appearanceSettings();
			if (settings != null) {
				int savedWidth = settings.sidePanelWidth(id, -1);
				boolean collapsed = settings.sidePanelCollapsed(id, definition.startCollapsed());
				panel.applySidePanelState(id, savedWidth > 0 ? savedWidth : null, collapsed);
				if (settings.sidePanelOpen(id) && shouldRestoreSidePanel(id, settings)) {
					panel.openSidePanel(id);
				}
			}
		});
	}

	private boolean shouldRestoreSidePanel(String id, AppearanceSettings settings) {
		String active = settings.activeSidePanel();
		return active == null || active.isBlank() || active.equals(id) || !sidePanels.containsKey(active);
	}

	public void removeSidePanel(String id) {
		if (id == null) {
			return;
		}
		runOnEdtSync(() -> {
			SidePanelRegistration registration = sidePanels.get(id);
			if (registration == null) {
				return;
			}
			Object controller = registration.controller;
			if (controller != null) {
				visibleSidePanels.remove(id);
				try {
					lifecycle.hide(controller, this);
				} catch (RuntimeException e) {
					log.error("Erro ao executar onHide do painel lateral {}", id, e);
				}
			}
			panel.removeSidePanel(id);
			sidePanels.remove(id);
			visibleSidePanels.remove(id);
			if (id.equals(lastOpenSidePanelId)) {
				lastOpenSidePanelId = null;
			}
			if (controller != null) {
				discardSidePanelController(id, registration);
			}
		});
	}

	public void removeSidePanelsByPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		runOnEdtSync(() -> {
			List<String> ids = new ArrayList<>();
			for (Map.Entry<String, SidePanelRegistration> entry : sidePanels.entrySet()) {
				if (pluginId.equals(entry.getValue().pluginId)) {
					ids.add(entry.getKey());
				}
			}
			ids.forEach(this::removeSidePanel);
		});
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
		if (registration == null) {
			visibleSidePanels.add(id);
			return;
		}
		Object controller = ensureSidePanelController(id, registration);
		visibleSidePanels.add(id);
		if (controller == null) {
			return;
		}
		try {
			if (!initialized.contains(controller)) {
				lifecycle.init(controller, this);
				initialized.add(controller);
			}
			lifecycle.change(controller, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar lifecycle do painel lateral {}", id, e);
		}
	}

	private Object ensureSidePanelController(String id, SidePanelRegistration registration) {
		Object controller = registration.controller;
		if (controller != null) {
			return controller;
		}
		try {
			controller = registration.definition.create();
		} catch (RuntimeException e) {
			log.error("Erro ao criar conteúdo do painel lateral {}", id, e);
			return null;
		}
		if (controller == null) {
			return null;
		}
		registration.controller = controller;
		JComponent content = UiAdapters.view(controller);
		registration.component = content;
		panel.setSidePanelContent(id, content instanceof JPanel ? (JPanel) content : wrap(content));
		return controller;
	}

	private void handleSidePanelHidden(String id) {
		if (!visibleSidePanels.remove(id)) {
			return;
		}
		SidePanelRegistration registration = sidePanels.get(id);
		if (registration == null || registration.controller == null) {
			return;
		}
		Object controller = registration.controller;
		try {
			lifecycle.hide(controller, this);
		} catch (RuntimeException e) {
			log.error("Erro ao executar onHide do painel lateral {}", id, e);
		}
		if (registration.definition.mode() == SidePanelMode.OVERLAY) {
			discardSidePanelController(id, registration);
		}
	}

	private void discardSidePanelController(String id, SidePanelRegistration registration) {
		Object controller = registration.controller;
		if (controller == null) {
			return;
		}
		registration.controller = null;
		registration.component = null;
		initialized.remove(controller);
		try {
			lifecycle.dispose(controller, this);
			registration.definition.dispose(controller);
		} catch (RuntimeException e) {
			log.error("Erro ao descartar painel lateral {}", id, e);
		}
		panel.setSidePanelContent(id, new JPanel());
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
		runOnEdtSync(() -> {
			for (String id : new HashSet<>(visibleSidePanels)) {
				SidePanelRegistration registration = sidePanels.get(id);
				if (registration != null && registration.controller != null) {
					try {
						lifecycle.hide(registration.controller, this);
					} catch (RuntimeException e) {
						log.error("Erro ao executar onHide do painel lateral {}", id, e);
					}
				}
			}
			visibleSidePanels.clear();
			for (Map.Entry<String, SidePanelRegistration> entry : sidePanels.entrySet()) {
				if (entry.getValue().controller != null) {
					discardSidePanelController(entry.getKey(), entry.getValue());
				}
			}
		});
	}

	public void addFooterAction(FooterActionDefinition action) {
		addFooterAction(action, null);
	}

	public void addFooterAction(FooterActionDefinition action, String pluginId) {
		if (action == null) {
			return;
		}
		panel.addFooterAction(action, pluginId);
	}

	public void removeFooterAction(String id) {
		panel.removeFooterAction(id);
	}

	public void removeFooterActionsByPlugin(String pluginId) {
		panel.removeFooterActionsByPlugin(pluginId);
	}

	@Override
	public void refreshFooterActions() {
		panel.refreshFooterActions();
	}

	public <T> void fireEvent(T event) {
		eventBus.publish(event);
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
			throw new IllegalStateException("Interrompido aguardando EDT", e);
		} catch (java.lang.reflect.InvocationTargetException e) {
			Throwable cause = e.getCause();
			if (cause instanceof RuntimeException runtime) {
				throw runtime;
			}
			if (cause instanceof Error error) {
				throw error;
			}
			throw new IllegalStateException(cause);
		}
	}

	@Override
	public void addNotification(String message, TaskNotificationType type) {
		eventBus.publish(new NotificacaoEvent(message, type));
	}

	@Override
	public void removeMenu(String itemMenu) {
		panel.removeMenu(itemMenu);
	}

	public JFrame getFrame() {
		return frame;
	}

	public void updateAll(Class<?> lookAndFeel) {
		log.trace("{} updateAll", this.getClass().getSimpleName());
		panel.updateAll(lookAndFeel);
	}

	public void updateAll(javax.swing.LookAndFeel lookAndFeel) {
		log.trace("{} updateAll", this.getClass().getSimpleName());
		panel.updateAll(lookAndFeel);
	}
}
