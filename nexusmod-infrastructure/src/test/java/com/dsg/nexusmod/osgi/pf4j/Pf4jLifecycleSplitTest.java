package com.dsg.nexusmod.osgi.pf4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.bootstrap.HostPluginServicesFactory;
import com.dsg.nexusmod.di.ApplicationComposer;
import com.dsg.nexusmod.events.PluginUnloaded;
import com.dsg.nexusmod.osgi.ExtensionPointRegistry;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.ui.ScreenProvider;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.ui.HostEventBus;

/**
 * Testes da divisão do ciclo de vida PF4J entre inicialização por anotações e contribuidores
 * removidos no unload.
 *
 * <p>Verifica, com um JAR real contendo {@link LegacyOsgiPluginFixture} e
 * {@link SettingsContributorFixture}, que callbacks {@code OnInit}/{@code OnDispose} são executados,
 * que um {@link SettingsContributor} é registrado e removido, que {@code stopBundle} é idempotente e
 * que {@code uninstall} elimina o bundle.</p>
 */
class Pf4jLifecycleSplitTest {

	/** Diretório temporário fornecido pelo JUnit para os arquivos do teste. */
	@TempDir
	Path tempDir;

	/**
	 * Cenário: instalação de um plugin legado com anotações {@code OnInit}/{@code OnDispose}/{@code Inject}
	 * e um contribuidor de configurações.<br>
	 * Ação: instala o JAR, observa o registro do contribuidor e as propriedades de anotação; chama
	 * {@code stopBundle} duas vezes; assina {@link PluginUnloaded}; e por fim executa {@code uninstall}.<br>
	 * Resultado esperado: os callbacks de inicialização e injeção são executados, o contribuidor é
	 * registrado e depois removido, o descarte ocorre apenas uma vez, o plugin é removido da lista de
	 * bundles e o {@code uninstall} retorna sucesso, com o evento {@link PluginUnloaded} notificado.
	 *
	 * @throws Exception se a montagem do JAR falhar ou o plugin não iniciar
	 */
	@Test
	void extensaoConfiguradaPorAnotacoesEContribuidoresRemovidosNoUnload() throws Exception {
		System.clearProperty("nexusmod.annotated.init");
		System.clearProperty("nexusmod.annotated.events");
		System.clearProperty("nexusmod.annotated.dispose");

		Path appHome = tempDir.resolve("app");
		Path pluginsDir = appHome.resolve("plugins");
		Files.createDirectories(pluginsDir);
		HostEnvironment environment = new HostEnvironment(appHome, pluginsDir, appHome.resolve("staging"));
		HostEventBus bus = new HostEventBus();
		HostPluginServicesFactory servicesFactory = new HostPluginServicesFactory();
		servicesFactory.configure(null, null, null, environment, bus);
		servicesFactory.setComposer(new ApplicationComposer());

		List<SettingsContributor> contributors = new ArrayList<>();
		ExtensionPointRegistry registry = new ExtensionPointRegistry();
		registry.register(SettingsContributor.class, (extension, plugin) -> {
			if (extension != null) {
				contributors.add(extension);
			}
		});
		registry.registerUnload(SettingsContributor.class,
				(extension, plugin) -> contributors.removeIf(current -> current == extension));
		registry.register(ScreenProvider.class, (extension, plugin) -> {
		});

		AtomicReference<String> unloaded = new AtomicReference<>();
		bus.subscribe(PluginUnloaded.class, event -> unloaded.set(event.pluginId()));

		@SuppressWarnings("deprecation")
		Pf4jOSGiAdapter adapter = new Pf4jOSGiAdapter(null, environment, bus, registry, servicesFactory);
		Path jar = createPluginJar(pluginsDir.resolve("legacy-demo-1.0.0.jar"));

		PluginInstallResult result = adapter.install(jar);
		assertTrue(result.success(), result.message());
		assertEquals("true", System.getProperty("nexusmod.annotated.init"));
		assertEquals("true", System.getProperty("nexusmod.annotated.events"));
		assertEquals(1, contributors.size());

		adapter.stopBundle("legacy-demo");
		adapter.stopBundle("legacy-demo");

		assertEquals("1", System.getProperty("nexusmod.annotated.dispose"));
		assertTrue(contributors.isEmpty());
		assertEquals("legacy-demo", unloaded.get());

		assertTrue(adapter.uninstall("legacy-demo").success());
		assertFalse(adapter.bundles().stream().anyMatch(plugin -> "legacy-demo".equals(plugin.getPluginId())));
	}

	/**
	 * Cria o JAR do plugin legado com {@link FixturePlugin}, {@link LegacyOsgiPluginFixture} e
	 * {@link SettingsContributorFixture} no índice de extensões.
	 *
	 * @param jarPath caminho de destino do JAR
	 * @return o caminho do JAR criado
	 * @throws IOException se a escrita falhar
	 */
	private Path createPluginJar(Path jarPath) throws IOException {
		try (OutputStream out = Files.newOutputStream(jarPath);
				JarOutputStream jar = new JarOutputStream(out)) {
			String properties = "plugin.id=legacy-demo\nplugin.version=1.0.0\nplugin.class="
					+ FixturePlugin.class.getName() + "\nplugin.provider=Test\nplugin.description=Legacy demo\n";
			writeEntry(jar, "plugin.properties", properties.getBytes(StandardCharsets.ISO_8859_1));
			copyClass(jar, FixturePlugin.class);
			copyClass(jar, LegacyOsgiPluginFixture.class);
			copyClass(jar, SettingsContributorFixture.class);
			String index = LegacyOsgiPluginFixture.class.getName() + "\n"
					+ SettingsContributorFixture.class.getName() + "\n";
			writeEntry(jar, "META-INF/extensions.idx", index.getBytes(StandardCharsets.UTF_8));
		}
		return jarPath;
	}

	/**
	 * Copia o bytecode de uma classe para dentro do JAR.
	 *
	 * @param jar fluxo do JAR de destino
	 * @param type classe a copiar
	 * @throws IOException se a escrita falhar
	 */
	private static void copyClass(JarOutputStream jar, Class<?> type) throws IOException {
		String path = type.getName().replace('.', '/') + ".class";
		try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
			writeEntry(jar, path, in.readAllBytes());
		}
	}

	/**
	 * Escreve uma entrada no JAR.
	 *
	 * @param jar fluxo do JAR de destino
	 * @param name nome da entrada
	 * @param bytes conteúdo da entrada
	 * @throws IOException se a escrita falhar
	 */
	private static void writeEntry(JarOutputStream jar, String name, byte[] bytes) throws IOException {
		jar.putNextEntry(new JarEntry(name));
		jar.write(bytes);
		jar.closeEntry();
	}
}
