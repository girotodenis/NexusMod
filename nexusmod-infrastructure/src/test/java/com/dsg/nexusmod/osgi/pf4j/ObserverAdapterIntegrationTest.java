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

class ObserverAdapterIntegrationTest {

	@TempDir
	Path tempDir;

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

	private static void copyClass(JarOutputStream jar, Class<?> type) throws IOException {
		String path = type.getName().replace('.', '/') + ".class";
		try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
			writeEntry(jar, path, in.readAllBytes());
		}
	}

	private static void writeEntry(JarOutputStream jar, String name, byte[] bytes) throws IOException {
		jar.putNextEntry(new JarEntry(name));
		jar.write(bytes);
		jar.closeEntry();
	}
}
