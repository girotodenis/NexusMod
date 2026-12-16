package com.dsg.nexusmod.osgi.pf4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.events.OpenSettingsRequested;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.ui.HostEventBus;

/**
 * Teste de integração que valida o registro de observers de extensões PF4J pelo
 * {@link Pf4jOSGiAdapter} e o cancelamento das assinaturas ao parar o plugin.
 *
 * <p>Monta um JAR real contendo {@link FixturePlugin} e {@link FixtureObserverExtension}, instala-o,
 * publica eventos no {@link HostEventBus} e verifica o efeito observável da entrega e da remoção.</p>
 */
class ObserverAdapterIntegrationTest {

	/** Diretório temporário fornecido pelo JUnit para os arquivos do teste. */
	@TempDir
	Path tempDir;

	/**
	 * Cenário: um JAR de plugin com uma extensão observer é instalado no adaptador.<br>
	 * Ação: publica {@link OpenSettingsRequested} com o plugin iniciado, limpa a propriedade de
	 * observação, para o bundle e publica o evento novamente.<br>
	 * Resultado esperado: enquanto o plugin está iniciado, a propriedade
	 * {@code nexusmod.observer.received} contém o nome do evento; após {@code stopBundle}, a
	 * propriedade permanece ausente, indicando que a assinatura foi removida.
	 *
	 * @throws Exception se a montagem do JAR falhar ou o plugin não iniciar
	 */
	@Test
	void adapterRegistraObserverDaExtensaoEDesassinaAoPararPlugin() throws Exception {
		Path appHome = tempDir.resolve("app");
		Path pluginsDir = appHome.resolve("plugins");
		Path stagingDir = appHome.resolve("staging");
		Files.createDirectories(pluginsDir);
		Files.createDirectories(stagingDir);
		HostEnvironment environment = new HostEnvironment(appHome, pluginsDir, stagingDir);
		HostEventBus bus = new HostEventBus();
		Pf4jOSGiAdapter adapter = new Pf4jOSGiAdapter(null, environment, bus);
		Path jar = createObserverPluginJar(pluginsDir.resolve("observer-demo-1.0.0.jar"));

		System.clearProperty("nexusmod.observer.received");
		PluginInstallResult result = adapter.install(jar);
		assertTrue(result.success(), result.message());

		bus.publish(new OpenSettingsRequested());
		assertEquals("OpenSettingsRequested", System.getProperty("nexusmod.observer.received"));

		System.clearProperty("nexusmod.observer.received");
		adapter.stopBundle("observer-demo");
		bus.publish(new OpenSettingsRequested());
		assertNull(System.getProperty("nexusmod.observer.received"));
	}

	/**
	 * Cria um JAR de plugin contendo o descritor, {@link FixturePlugin}, a extensão observer e o
	 * índice {@code META-INF/extensions.idx}.
	 *
	 * @param jarPath caminho de destino do JAR
	 * @return o caminho do JAR criado
	 * @throws IOException se a escrita falhar
	 */
	private Path createObserverPluginJar(Path jarPath) throws IOException {
		try (OutputStream out = Files.newOutputStream(jarPath);
				JarOutputStream jar = new JarOutputStream(out)) {
			String properties = "plugin.id=observer-demo\nplugin.version=1.0.0\nplugin.class="
					+ FixturePlugin.class.getName() + "\nplugin.provider=Test\nplugin.description=Observer demo\n";
			writeEntry(jar, "plugin.properties", properties.getBytes(StandardCharsets.ISO_8859_1));
			copyClass(jar, FixturePlugin.class);
			copyClass(jar, FixtureObserverExtension.class);
			writeEntry(jar, "META-INF/extensions.idx",
					(FixtureObserverExtension.class.getName() + "\n").getBytes(StandardCharsets.UTF_8));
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
