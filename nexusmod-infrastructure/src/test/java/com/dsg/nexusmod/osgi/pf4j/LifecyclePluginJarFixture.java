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

	static Path createPluginJar(Path jarPath, String version) throws IOException {
		return createJar(jarPath, version, LifecycleFixturePlugin.class.getName(), true);
	}

	static Path createFailingStartJar(Path jarPath, String version) throws IOException {
		return createJar(jarPath, version, "com.dsg.nexusmod.osgi.pf4j.NaoExiste", false);
	}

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

	private static void copyClass(JarOutputStream jar, Class<?> type) throws IOException {
		String path = type.getName().replace('.', '/') + ".class";
		try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
			if (in == null) {
				throw new IOException("Classe de fixture ausente: " + type.getName());
			}
			writeEntry(jar, path, in.readAllBytes());
		}
	}

	private static void writeEntry(JarOutputStream jar, String name, byte[] bytes) throws IOException {
		jar.putNextEntry(new JarEntry(name));
		jar.write(bytes);
		jar.closeEntry();
	}
}
