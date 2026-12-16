package com.dsg.nexusmod.osgi.pf4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.events.PluginUnloaded;
import com.dsg.nexusmod.osgi.PluginInstallResult;

import static com.dsg.nexusmod.osgi.pf4j.LifecycleFixturePlugin.PLUGIN_ID;

class PluginLifecycleIdempotencyTest {

	@TempDir
	Path tempDir;

	@Test
	void stopBundleEDisposeSaoIdempotentes() throws Exception {
		PluginLifecycleProbe.resetAll();
		LifecycleTestHost host = new LifecycleTestHost(tempDir);
		AtomicInteger unloadedEvents = new AtomicInteger();
		host.bus.subscribe(PluginUnloaded.class,
				event -> {
					if (PLUGIN_ID.equals(event.pluginId())) {
						unloadedEvents.incrementAndGet();
					}
				});

		Path jar = LifecyclePluginJarFixture.createPluginJar(
				host.pluginsDir.resolve("lifecycle-demo-1.0.0.jar"), "1.0.0");
		PluginInstallResult installed = host.adapter.install(jar);
		assertTrue(installed.success(), installed.message());

		host.adapter.stopBundle(PLUGIN_ID);
		host.adapter.stopBundle(PLUGIN_ID);
		host.adapter.stopBundle(PLUGIN_ID);
		host.flushEdt();

		PluginLifecycleProbe.Counts counts = PluginLifecycleProbe.counts(PLUGIN_ID);
		assertEquals(1, counts.start());
		assertEquals(1, counts.stop());
		assertEquals(1, counts.dispose());
		assertEquals(1, unloadedEvents.get());

		assertTrue(host.adapter.uninstall(PLUGIN_ID).success());
		host.flushEdt();
		PluginLifecycleProbe.Counts afterUninstall = PluginLifecycleProbe.counts(PLUGIN_ID);
		assertEquals(1, afterUninstall.stop());
		assertEquals(1, afterUninstall.dispose());
		assertEquals(1, unloadedEvents.get());
	}

	@Test
	void stopDoFrameworkEIdempotente() throws Exception {
		PluginLifecycleProbe.resetAll();
		LifecycleTestHost host = new LifecycleTestHost(tempDir);
		AtomicInteger unloadedEvents = new AtomicInteger();
		host.bus.subscribe(PluginUnloaded.class,
				event -> {
					if (PLUGIN_ID.equals(event.pluginId())) {
						unloadedEvents.incrementAndGet();
					}
				});
		Path jar = LifecyclePluginJarFixture.createPluginJar(
				host.pluginsDir.resolve("lifecycle-demo-1.0.0.jar"), "1.0.0");
		assertTrue(host.adapter.install(jar).success());

		host.adapter.stop();
		host.adapter.stop();
		host.flushEdt();

		PluginLifecycleProbe.Counts counts = PluginLifecycleProbe.counts(PLUGIN_ID);
		assertEquals(1, counts.stop());
		assertEquals(1, counts.dispose());
		assertEquals(1, unloadedEvents.get());
	}
}
