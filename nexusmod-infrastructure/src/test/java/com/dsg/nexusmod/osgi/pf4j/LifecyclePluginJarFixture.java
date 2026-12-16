package com.dsg.nexusmod.osgi.pf4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/**
 * Monta o JAR do plugin fictício de ciclo de vida com telas, painéis,
 * contributors, listeners e observers.
 */
final class LifecyclePluginJarFixture {

	private LifecyclePluginJarFixture() {
	}

	/**
	 * Cria o JAR completo do plugin de ciclo de vida, incluindo {@code plugin.properties},
	 * {@code META-INF/extensions.idx} e as classes de fixture.
	 *
	 * @param jarPath caminho de destino do JAR
	 * @param version versão do plugin registrada no descritor
	 * @return o próprio caminho do JAR criado
	 * @throws IOException se a escrita do arquivo ou a leitura de classes falhar
	 */
	static Path createPluginJar(Path jarPath, String version) throws IOException {
		return createJar(jarPath, version, LifecycleFixturePlugin.class.getName(), true);
	}

	/**
	 * Cria um JAR cujo {@code plugin.class} aponta para uma classe inexistente, forçando falha na
	 * inicialização do plugin durante os testes.
	 *
	 * @param jarPath caminho de destino do JAR
	 * @param version versão do plugin registrada no descritor
	 * @return o próprio caminho do JAR criado
	 * @throws IOException se a escrita do arquivo falhar
	 */
	static Path createFailingStartJar(Path jarPath, String version) throws IOException {
		return createJar(jarPath, version, "com.dsg.nexusmod.osgi.pf4j.NaoExiste", false);
	}

	/**
	 * Monta o JAR com o descritor do plugin e, quando {@code fullFixture} é verdadeiro, copia as
	 * classes de fixture e o índice de extensões.
	 *
	 * @param jarPath caminho de destino
	 * @param version versão do plugin
	 * @param pluginClass nome completamente qualificado da classe do plugin
	 * @param fullFixture indica se todas as classes de fixture devem ser incluídas
	 * @return o próprio caminho do JAR criado
	 * @throws IOException se a escrita falhar
	 */
	private static Path createJar(Path jarPath, String version, String pluginClass, boolean fullFixture)
			throws IOException {
		Files.createDirectories(jarPath.getParent());
		try (OutputStream out = Files.newOutputStream(jarPath);
				JarOutputStream jar = new JarOutputStream(out)) {
			String properties = "plugin.id=" + LifecycleFixturePlugin.PLUGIN_ID + "\n"
					+ "plugin.version=" + version + "\n"
					+ "plugin.class=" + pluginClass + "\n"
					+ "plugin.provider=Lifecycle Fixture\n"
					+ "plugin.description=Plugin ficticio de ciclo de vida\n";
			writeEntry(jar, "plugin.properties", properties.getBytes(StandardCharsets.ISO_8859_1));
			if (!fullFixture) {
				copyClass(jar, FixturePlugin.class);
				return jarPath;
			}
			List<Class<?>> classes = List.of(
					LifecycleFixturePlugin.class,
					PluginLifecycleProbe.class,
					LifecycleProbeExtension.class,
					LifecycleScreenProvider.class,
					LifecycleSidePanelProvider.class,
					LifecycleFooterActionProvider.class,
					LifecycleSettingsContributor.class,
					LifecycleThemeContributor.class,
					LifecycleTestController.class);
			for (Class<?> type : classes) {
				copyClass(jar, type);
			}
			String index = String.join("\n",
					LifecycleProbeExtension.class.getName(),
					LifecycleScreenProvider.class.getName(),
					LifecycleSidePanelProvider.class.getName(),
					LifecycleFooterActionProvider.class.getName(),
					LifecycleSettingsContributor.class.getName(),
					LifecycleThemeContributor.class.getName())
					+ "\n";
			writeEntry(jar, "META-INF/extensions.idx", index.getBytes(StandardCharsets.UTF_8));
		}
		return jarPath;
	}

	/**
	 * Copia o bytecode de uma classe do classpath de testes para dentro do JAR.
	 *
	 * @param jar fluxo do JAR de destino
	 * @param type classe a copiar
	 * @throws IOException se a escrita falhar ou a classe não for encontrada como recurso
	 */
	private static void copyClass(JarOutputStream jar, Class<?> type) throws IOException {
		String path = type.getName().replace('.', '/') + ".class";
		try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
			if (in == null) {
				throw new IOException("Classe de fixture ausente: " + type.getName());
			}
			writeEntry(jar, path, in.readAllBytes());
		}
	}

	/**
	 * Escreve uma entrada textual ou binária no JAR.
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
