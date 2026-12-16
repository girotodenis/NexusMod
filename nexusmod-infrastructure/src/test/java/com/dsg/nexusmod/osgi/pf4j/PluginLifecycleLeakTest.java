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

class PluginLifecycleLeakTest {

	@TempDir
	Path tempDir;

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
