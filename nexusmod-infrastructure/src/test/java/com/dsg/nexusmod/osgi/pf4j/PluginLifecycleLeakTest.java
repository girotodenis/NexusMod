package com.dsg.nexusmod.osgi.pf4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginUninstallResult;

import static com.dsg.nexusmod.osgi.pf4j.LifecycleFixturePlugin.PLUGIN_ID;
import static com.dsg.nexusmod.osgi.pf4j.LifecycleTestHost.onEdt;

/**
 * Testa a ausência de vazamentos de referências após o unload de um plugin.
 * Verifica que classloaders, contribuidores de configuração e tema, ouvintes do
 * barramento de eventos, menus e recursos de UI são liberados corretamente quando
 * o plugin é desinstalado ou parado.
 */
class PluginLifecycleLeakTest {

	@TempDir
	Path tempDir;

	/**
	 * Valida que o classloader do plugin é coletado após o unload completo e que
	 * todos os recursos registrados são removidos.
	 *
	 * O cenário instala o plugin, carrega menu, tela, painéis laterais e observador
	 * de abertura de configurações, exercitando os pontos de extensão de UI e o
	 * barramento de eventos. A ação desinstala o plugin, limpa a tela atual e força a
	 * coleta do classloader. O resultado esperado inclui remoção dos contribuidores
	 * de settings e tema, ausência de novos callbacks do observador após o unload,
	 * retorno da contagem de assinaturas do EventBus ao valor inicial,
	 * {@code stop}/{@code dispose} únicos, execução dos callbacks de UI apenas na EDT
	 * e coleta bem-sucedida da referência fraca do classloader.
	 */
	@Test
	void classLoaderDoPluginEhColetadoAposUnload() throws Exception {
		PluginLifecycleProbe.resetAll();
		LifecycleTestHost host = new LifecycleTestHost(tempDir);
		int baselineSubscriptions = host.activeEventBusSubscriptions();

		Path jar = LifecyclePluginJarFixture.createPluginJar(
				host.pluginsDir.resolve("lifecycle-demo-1.0.0.jar"), "1.0.0");
		PluginInstallResult installed = host.adapter.install(jar);
		assertTrue(installed.success(), installed.message());

		host.loadMenu();
		host.openCurrentScreen();
		onEdt(() -> host.appController.openSidePanel("lifecycle-dock"));
		onEdt(() -> host.appController.openSidePanel("lifecycle-overlay"));
		onEdt(() -> host.appController.closeSidePanel());
		host.flushEdt();

		assertEquals(1, host.settingsService.getContributors().size());
		assertEquals(1, host.themeRegistry.getContributors().size());
		int beforeObserver = PluginLifecycleProbe.count(PLUGIN_ID, "observer.settings");
		host.bus.publish(new OpenSettingsRequested());
		assertEquals(beforeObserver + 1, PluginLifecycleProbe.count(PLUGIN_ID, "observer.settings"));

		PluginUninstallResult uninstalled = host.adapter.uninstall(PLUGIN_ID);
		assertTrue(uninstalled.success());
		host.flushEdt();
		host.currentScreen = null;

		assertTrue(host.settingsService.getContributors().isEmpty());
		assertTrue(host.themeRegistry.getContributors().isEmpty());
		host.bus.publish(new OpenSettingsRequested());
		assertEquals(beforeObserver + 1, PluginLifecycleProbe.count(PLUGIN_ID, "observer.settings"));
		assertEquals(baselineSubscriptions, host.activeEventBusSubscriptions(),
				"EventBus não deve manter listeners do plugin removido");
		assertEquals(1, PluginLifecycleProbe.counts(PLUGIN_ID).stop());
		assertEquals(1, PluginLifecycleProbe.counts(PLUGIN_ID).dispose());
		assertEquals(0, PluginLifecycleProbe.count(PLUGIN_ID, "ui.init.off-edt.screen"));
		assertEquals(0, PluginLifecycleProbe.count(PLUGIN_ID, "ui.dispose.off-edt.screen"));
		assertEquals(0, PluginLifecycleProbe.count(PLUGIN_ID, "ui.panel.off-edt.screen"));
		assertEquals(1, PluginLifecycleProbe.count(PLUGIN_ID, "ui.init.edt.screen"));
		assertEquals(1, PluginLifecycleProbe.count(PLUGIN_ID, "ui.dispose.edt.screen"));
		assertEquals(1, PluginLifecycleProbe.count(PLUGIN_ID, "ui.dispose.edt.dock"));
		assertEquals(1, PluginLifecycleProbe.count(PLUGIN_ID, "ui.dispose.edt.overlay"));

		WeakReference<ClassLoader> classLoader = host.classLoaderRefs.get(host.classLoaderRefs.size() - 1);
		assertTrue(MemoryProbe.awaitCollected(classLoader, Duration.ofSeconds(10)),
				"ClassLoader do plugin deveria ser coletado após unload + GC");
	}

	/**
	 * Valida que parar o bundle remove contribuidores, ouvintes de eventos e menus
	 * registrados pelo plugin.
	 *
	 * O cenário instala o plugin, abre menu e tela e confirma a presença dos
	 * contribuidores e de assinaturas extras no barramento. A ação para o bundle e
	 * publica um evento de abertura de configurações. O resultado esperado é que os
	 * contribuidores sejam removidos, o observador não seja mais acionado e o número
	 * de assinaturas ativas volte ao baseline.
	 */
	@Test
	void unloadRemoveContributorsListenersEMenusDoPlugin() throws Exception {
		PluginLifecycleProbe.resetAll();
		LifecycleTestHost host = new LifecycleTestHost(tempDir);
		int baselineSubscriptions = host.activeEventBusSubscriptions();

		Path jar = LifecyclePluginJarFixture.createPluginJar(
				host.pluginsDir.resolve("lifecycle-demo-1.0.0.jar"), "1.0.0");
		assertTrue(host.adapter.install(jar).success());
		host.loadMenu();
		host.openCurrentScreen();
		host.flushEdt();

		assertEquals(1, host.settingsService.getContributors().size());
		assertEquals(1, host.themeRegistry.getContributors().size());
		assertTrue(host.activeEventBusSubscriptions() > baselineSubscriptions);

		host.adapter.stopBundle(PLUGIN_ID);
		host.flushEdt();

		assertTrue(host.settingsService.getContributors().isEmpty());
		assertTrue(host.themeRegistry.getContributors().isEmpty());
		host.bus.publish(new OpenSettingsRequested());
		assertEquals(0, PluginLifecycleProbe.count(PLUGIN_ID, "observer.settings"));
		assertEquals(baselineSubscriptions, host.activeEventBusSubscriptions());
	}
}
