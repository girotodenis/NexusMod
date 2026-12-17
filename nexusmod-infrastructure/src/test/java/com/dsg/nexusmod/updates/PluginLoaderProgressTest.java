package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginLoader;
import com.dsg.nexusmod.osgi.pf4j.Pf4jOSGiAdapter;

/**
 * Verifica o listener de progresso de varredura do {@link PluginLoader}, usado
 * pela splash screen para exibir o avanço do carregamento dos plugins.
 */
class PluginLoaderProgressTest {

	private static final String PLUGIN_ID = PluginJarFixture.DEFAULT_PLUGIN_ID;

	@TempDir
	Path tempDir;

	private PluginLoader loader;

	@AfterEach
	void tearDown() {
		if (loader != null) {
			loader.stop();
		}
	}

	@Test
	void reportsScanStartAndEachProcessedJar() throws Exception {
		Path appHome = tempDir.resolve("app");
		Path pluginsDir = appHome.resolve("plugins");
		Files.createDirectories(pluginsDir);
		PluginJarFixture.writeInstallableJar(pluginsDir, "plugin-teste-1.0.0.jar",
				PLUGIN_ID, "1.0.0", PluginJarFixture.DEFAULT_HOMEPAGE);

		HostEnvironment env = new HostEnvironment(appHome, pluginsDir, appHome.resolve("staging"));
		Pf4jOSGiAdapter adapter = new Pf4jOSGiAdapter(new InMemorySettingsService(), env);
		loader = new PluginLoader(adapter);

		AtomicInteger scans = new AtomicInteger();
		List<String> processed = new CopyOnWriteArrayList<>();
		loader.setScanProgressListener(new PluginLoader.ScanProgressListener() {
			@Override
			public void onScanStarted(int totalJars) {
				scans.incrementAndGet();
				assertEquals(1, totalJars);
			}

			@Override
			public void onPluginProcessed(int processedCount, int totalJars, String pluginId, boolean installed) {
				processed.add(processedCount + "/" + totalJars + ":" + pluginId + ":" + installed);
			}
		});

		loader.startMonitoring(pluginsDir.toString());

		assertTrue(scans.get() >= 1);
		assertEquals(List.of("1/1:" + PLUGIN_ID + ":true"), processed);
	}
}
