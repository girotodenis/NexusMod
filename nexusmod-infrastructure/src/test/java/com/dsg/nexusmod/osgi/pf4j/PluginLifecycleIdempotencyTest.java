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

/**
 * Valida a idempotência das operações de parada e descarte do ciclo de vida dos
 * plugins, garantindo que chamadas repetidas não disparem novamente callbacks de
 * {@code stop}/{@code dispose} nem publiquem eventos duplicados de
 * {@code PluginUnloaded}.
 */
class PluginLifecycleIdempotencyTest {

	@TempDir
	Path tempDir;

	/**
	 * Verifica que chamadas repetidas a {@code stopBundle} para o mesmo plugin são
	 * idempotentes.
	 *
	 * O cenário instala o plugin de demonstração e assina o evento
	 * {@code PluginUnloaded}. A ação chama {@code stopBundle} três vezes seguidas e,
	 * depois, desinstala o plugin. O resultado esperado é que {@code start},
	 * {@code stop} e {@code dispose} tenham sido executados exatamente uma vez, que
	 * o evento {@code PluginUnloaded} tenha sido publicado uma única vez e que a
	 * desinstalação não incremente novamente os contadores.
	 */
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

	/**
	 * Verifica que parar o framework completo mais de uma vez não repete o ciclo de
	 * encerramento dos plugins carregados.
	 *
	 * O cenário instala o plugin de demonstração e chama {@code adapter.stop()} duas
	 * vezes. O resultado esperado é uma única execução de {@code stop} e
	 * {@code dispose} no plugin e uma única publicação de {@code PluginUnloaded}.
	 */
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
