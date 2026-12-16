package com.dsg.nexusmod.osgi.pf4j;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import com.dsg.nexusmod.bootstrap.HostPluginServicesFactory;
import com.dsg.nexusmod.di.ApplicationComposer;
import com.dsg.nexusmod.events.ObserverExtension;
import com.dsg.nexusmod.osgi.ExtensionPointRegistry;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.ui.FooterActionProvider;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SidePanelProvider;
import com.dsg.nexusmod.ui.ThemeContributor;
import com.dsg.nexusmod.theme.DefaultThemeRegistry;
import com.dsg.ui.AppController;
import com.dsg.ui.HostEventBus;
import com.dsg.ui.JPanelApp;
import com.formdev.flatlaf.FlatDarculaLaf;

/**
 * Host completo (PF4J + registries + UI Swing) usado nos testes de ciclo de
 * vida e vazamentos da Fase 4.
 */
final class LifecycleTestHost {

	final Path appHome;
	final Path pluginsDir;
	final HostEnvironment environment;
	final HostEventBus bus = new HostEventBus();
	final LifecycleTestSettingsService settingsService = new LifecycleTestSettingsService();
	final DefaultThemeRegistry themeRegistry = new DefaultThemeRegistry();
	final ExtensionPointRegistry registry = new ExtensionPointRegistry();
	final HostPluginServicesFactory servicesFactory = new HostPluginServicesFactory();
	final List<WeakReference<ClassLoader>> classLoaderRefs = new CopyOnWriteArrayList<>();
	volatile ScreenDefinition currentScreen;

	final Pf4jOSGiAdapter adapter;
	final AppController appController;
	final JPanelApp panel;

	LifecycleTestHost(Path tempDir) throws Exception {
		appHome = tempDir.resolve("app");
		pluginsDir = appHome.resolve("plugins");
		Path stagingDir = appHome.resolve("staging");
		Files.createDirectories(pluginsDir);
		Files.createDirectories(stagingDir);
		environment = new HostEnvironment(appHome, pluginsDir, stagingDir);
		servicesFactory.configure(null, settingsService, null, environment, bus);
		servicesFactory.setComposer(new ApplicationComposer());
		adapter = new Pf4jOSGiAdapter(settingsService, environment, bus, registry, servicesFactory);

		AtomicReference<JPanelApp> panelRef = new AtomicReference<>();
		AtomicReference<AppController> controllerRef = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			JPanelApp createdPanel = new JPanelApp(FlatDarculaLaf.class);
			AppController createdController = new AppController(createdPanel, null, bus);
			panelRef.set(createdPanel);
			controllerRef.set(createdController);
		});
		panel = panelRef.get();
		appController = controllerRef.get();

		wireExtensionPoints();
	}

	private void wireExtensionPoints() {
		registry.register(SettingsContributor.class, (extension, plugin) -> settingsService.register(extension));
		registry.registerUnload(SettingsContributor.class,
				(extension, plugin) -> settingsService.unregister(extension));

		registry.register(ThemeContributor.class, (extension, plugin) -> themeRegistry.register(extension));
		registry.registerUnload(ThemeContributor.class, (extension, plugin) -> themeRegistry.unregister(extension));

		registry.register(ObserverExtension.class, (extension, plugin) -> {
		});

		registry.register(ScreenProvider.class, (provider, plugin) -> {
			if (provider == null || plugin == null) {
				return;
			}
			classLoaderRefs.add(new WeakReference<>(provider.getClass().getClassLoader()));
			for (ScreenDefinition screen : provider.screens()) {
				currentScreen = screen;
				appController.addMenuItem(screen, plugin.getPluginId());
			}
		});
		registry.registerUnload(ScreenProvider.class, (provider, plugin) -> {
		});

		registry.register(SidePanelProvider.class, (provider, plugin) -> {
			if (provider != null && plugin != null) {
				provider.sidePanels().forEach(panelDef -> appController.addSidePanel(panelDef, plugin.getPluginId()));
			}
		});
		registry.registerUnload(SidePanelProvider.class, (provider, plugin) -> {
			if (plugin != null) {
				appController.removeSidePanelsByPlugin(plugin.getPluginId());
			}
		});

		registry.register(FooterActionProvider.class, (provider, plugin) -> {
			if (provider != null && plugin != null) {
				provider.footerActions().forEach(action -> appController.addFooterAction(action, plugin.getPluginId()));
			}
		});
		registry.registerUnload(FooterActionProvider.class, (provider, plugin) -> {
			if (plugin != null) {
				appController.removeFooterActionsByPlugin(plugin.getPluginId());
			}
		});
	}

	void flushEdt() {
		onEdt(() -> {
		});
	}

	void openCurrentScreen() {
		ScreenDefinition screen = currentScreen;
		onEdt(() -> appController.openScreen(screen));
	}

	void loadMenu() {
		onEdt(panel::loadMenu);
	}

	int activeEventBusSubscriptions() {
		try {
			Field field = HostEventBus.class.getDeclaredField("subscriptions");
			field.setAccessible(true);
			Object value = field.get(bus);
			if (!(value instanceof Map<?, ?> map)) {
				throw new IllegalStateException("Campo subscriptions inesperado");
			}
			int total = 0;
			for (Object entry : map.values()) {
				if (entry instanceof Collection<?> collection) {
					total += collection.size();
				}
			}
			return total;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Não foi possível ler assinaturas do EventBus", e);
		}
	}

	static void onEdt(ThrowingRunnable runnable) {
		if (SwingUtilities.isEventDispatchThread()) {
			try {
				runnable.run();
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
			return;
		}
		AtomicReference<Throwable> failure = new AtomicReference<>();
		try {
			SwingUtilities.invokeAndWait(() -> {
				try {
					runnable.run();
				} catch (Throwable t) {
					failure.set(t);
				}
			});
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		} catch (java.lang.reflect.InvocationTargetException e) {
			throw new IllegalStateException(e.getCause());
		}
		if (failure.get() != null) {
			if (failure.get() instanceof RuntimeException runtime) {
				throw runtime;
			}
			if (failure.get() instanceof Error error) {
				throw error;
			}
			throw new IllegalStateException(failure.get());
		}
	}

	interface ThrowingRunnable {
		void run() throws Exception;
	}
}
