package com.dsg.nexusmod.osgi.pf4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginUninstallResult;

import static com.dsg.nexusmod.osgi.pf4j.LifecycleFixturePlugin.PLUGIN_ID;
import static com.dsg.nexusmod.osgi.pf4j.LifecycleTestHost.onEdt;

/**
 * Testa a resiliência do ciclo de vida de plugins submetidos a várias rodadas de
 * hot reload, verificando que os classloaders das versões antigas são coletados
 * pelo garbage collector e que a memória retida não cresce de forma monotônica.
 *
 * Cada ciclo instala uma versão do plugin, aciona seus pontos de extensão de UI e
 * observadores, tenta uma atualização que falha na inicialização (forçando o
 * rollback para a versão anterior) e, por fim, desinstala o plugin.
 */
class PluginHotReloadTest {

	private static final int CYCLES = 10;
	private static final long HEAP_GROWTH_TOLERANCE = 16L * 1024 * 1024;
	private static final long SIGNIFICANT_HEAP_STEP = 256L * 1024;

	@TempDir
	Path tempDir;

	/**
	 * Executa {@code CYCLES} ciclos completos de instalação, uso, falha de
	 * atualização com rollback e desinstalação do plugin de demonstração.
	 *
	 * Em cada ciclo, o cenário é montado instalando a versão {@code 1.0.0}, abrindo
	 * menu, tela e painéis laterais, tentando instalar uma versão {@code 2.0.0} cujo
	 * start falha e desinstalando o plugin em seguida. A ação verifica se todas as
	 * referências fracas de classloaders criadas no ciclo são coletadas e armazena
	 * uma amostra de heap usado.
	 *
	 * O resultado esperado é que nenhuma referência de classloader permaneça viva,
	 * que o crescimento de heap entre a primeira e a última amostra fique dentro da
	 * tolerância e que não ocorram aumentos significativos consecutivos em todos os
	 * ciclos (indicando ausência de vazamento monotônico).
	 */
	@Test
	void ciclosDeHotReloadNaoRetemClassLoadersNemCrescemMonotonicamente() throws Exception {
		PluginLifecycleProbe.resetAll();
		LifecycleTestHost host = new LifecycleTestHost(tempDir);
		List<Long> heapSamples = new ArrayList<>();

		for (int cycle = 1; cycle <= CYCLES; cycle++) {
			Path v1 = LifecyclePluginJarFixture.createPluginJar(
					host.pluginsDir.resolve("lifecycle-demo-1.0.0-c" + cycle + ".jar"), "1.0.0");
			PluginInstallResult installed = host.adapter.install(v1);
			assertTrue(installed.success(), "ciclo " + cycle + ": " + installed.message());

			host.loadMenu();
			host.openCurrentScreen();
			onEdt(() -> host.appController.openSidePanel("lifecycle-dock"));
			host.flushEdt();

			Path failingV2 = LifecyclePluginJarFixture.createFailingStartJar(
					host.pluginsDir.resolve("lifecycle-demo-2.0.0-c" + cycle + ".jar"), "2.0.0");
			PluginInstallResult update = host.adapter.install(failingV2);
			assertFalse(update.success(), "ciclo " + cycle + ": atualização deveria falhar");
			assertTrue(update.rollbackAttempted());
			assertTrue(update.rollbackSucceeded(), "ciclo " + cycle + ": rollback deveria restaurar a versão anterior");
			host.flushEdt();

			host.openCurrentScreen();
			host.flushEdt();

			PluginUninstallResult uninstalled = host.adapter.uninstall(PLUGIN_ID);
			assertTrue(uninstalled.success(), "ciclo " + cycle + ": " + uninstalled.message());
			host.flushEdt();
			host.currentScreen = null;

			for (WeakReference<ClassLoader> reference : host.classLoaderRefs) {
				assertTrue(MemoryProbe.awaitCollected(reference, Duration.ofSeconds(5)),
						"ciclo " + cycle + ": ClassLoader permaneceu retido");
			}
			host.classLoaderRefs.removeIf(reference -> reference.get() == null);

			heapSamples.add(MemoryProbe.usedHeapAfterGc());
		}

		assertTrue(host.classLoaderRefs.isEmpty(), "todos os classloaders dos ciclos devem ser coletados");
		long first = heapSamples.get(0);
		long last = heapSamples.get(heapSamples.size() - 1);
		assertTrue(last - first <= HEAP_GROWTH_TOLERANCE,
				"heap retido cresceu além do tolerado: " + first + " -> " + last + " " + heapSamples);

		int significantIncreases = 0;
		for (int i = 1; i < heapSamples.size(); i++) {
			if (heapSamples.get(i) > heapSamples.get(i - 1) + SIGNIFICANT_HEAP_STEP) {
				significantIncreases++;
			}
		}
		assertTrue(significantIncreases < heapSamples.size() - 1,
				"heap retido cresceu monotonicamente: " + heapSamples);
		assertEquals(CYCLES, heapSamples.size());
	}
}
