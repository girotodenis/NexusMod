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
 * Host completo (PF4J + registries + UI Swing) usado nos testes de ciclo de vida e vazamentos da
 * Fase 4.
 *
 * <p>Monta um ambiente temporário com diretórios de aplicação, plugins e staging, instancia o
 * {@link Pf4jOSGiAdapter}, o barramento de eventos, os registries de contribuidores e componente
 * Swing reais na EDT, de modo que os testes exercitem o fluxo completo de instalação, execução de
 * extensões e descarte de plugins.</p>
 */
final class LifecycleTestHost {

	/** Diretório raiz da aplicação de teste. */
	final Path appHome;
	/** Diretório onde os JARs de plugins são instalados. */
	final Path pluginsDir;
	/** Ambiente do host com as pastas de aplicação, plugins e staging. */
	final HostEnvironment environment;
	/** Barramento de eventos do host. */
	final HostEventBus bus = new HostEventBus();
	/** Serviço de configurações em memória. */
	final LifecycleTestSettingsService settingsService = new LifecycleTestSettingsService();
	/** Registro de temas do host. */
	final DefaultThemeRegistry themeRegistry = new DefaultThemeRegistry();
	/** Registro de pontos de extensão usado pelo adaptador. */
	final ExtensionPointRegistry registry = new ExtensionPointRegistry();
	/** Fábrica de serviços injetáveis nas extensões de plugin. */
	final HostPluginServicesFactory servicesFactory = new HostPluginServicesFactory();
	/** Referências fracas aos classloaders dos provedores de tela, usadas em testes de vazamento. */
	final List<WeakReference<ClassLoader>> classLoaderRefs = new CopyOnWriteArrayList<>();
	/** Última tela definida por um {@link ScreenProvider} registrado. */
	volatile ScreenDefinition currentScreen;

	/** Adaptador OSGi/PF4J sob teste. */
	final Pf4jOSGiAdapter adapter;
	/** Controlador da aplicação Swing do host. */
	final AppController appController;
	/** Painel principal Swing do host. */
	final JPanelApp panel;

	/**
	 * Inicializa o host de teste criando os diretórios, configurando fábrica de serviços e
	 * registries, e instanciando o painel e o controlador Swing na EDT.
	 *
	 * @param tempDir diretório temporário base do teste
	 * @throws Exception se a criação dos diretórios ou a execução na EDT falhar
	 */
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

	/**
	 * Conecta o {@link ExtensionPointRegistry} aos serviços e à UI do host, definindo callbacks de
	 * registro e remoção para cada tipo de extensão suportado.
	 */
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

	/**
	 * Executa uma tarefa vazia na EDT e aguarda sua conclusão, sincronizando eventos pendentes.
	 */
	void flushEdt() {
		onEdt(() -> {
		});
	}

	/**
	 * Abre na EDT a última tela registrada por provedores de tela.
	 */
	void openCurrentScreen() {
		ScreenDefinition screen = currentScreen;
		onEdt(() -> appController.openScreen(screen));
	}

	/**
	 * Recarrega o menu do painel principal na EDT.
	 */
	void loadMenu() {
		onEdt(panel::loadMenu);
	}

	/**
	 * Conta as assinaturas ativas no barramento do host via reflexão no campo
	 * {@code subscriptions}, auxiliando na verificação de vazamentos após unload.
	 *
	 * @return total de assinaturas registradas no {@link HostEventBus}
	 * @throws IllegalStateException se o campo não puder ser lido ou tiver tipo inesperado
	 */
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

	/**
	 * Executa a tarefa fornecida na Event Dispatch Thread, aguardando a conclusão quando chamada de
	 * outra thread e propagando exceções.
	 *
	 * @param runnable tarefa a executar na EDT
	 * @throws IllegalStateException se a execução falhar ou for interrompida
	 */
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

	/**
	 * Tarefa executável que pode lançar exceções verificadas, usada por {@link #onEdt}.
	 */
	interface ThrowingRunnable {
		/**
		 * Executa a tarefa.
		 *
		 * @throws Exception se a execução falhar
		 */
		void run() throws Exception;
	}
}
