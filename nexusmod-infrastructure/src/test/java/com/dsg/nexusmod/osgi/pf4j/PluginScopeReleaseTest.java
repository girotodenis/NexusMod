package com.dsg.nexusmod.osgi.pf4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.bootstrap.HostPluginServicesFactory;
import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginScope;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.osgi.PluginState;
import com.dsg.ui.HostEventBus;

class PluginScopeReleaseTest {

	@TempDir
	Path tempDir;

	@Test
	void releaseFechaESimulaSessaoDoPluginDeFormaIdempotente() throws Exception {
		Path appHome = tempDir.resolve("app");
		Path pluginsDir = appHome.resolve("plugins");
		Path stagingDir = appHome.resolve("staging");
		Files.createDirectories(pluginsDir);
		Files.createDirectories(stagingDir);
		HostEnvironment environment = new HostEnvironment(appHome, pluginsDir, stagingDir);
		HostPluginServicesFactory factory = new HostPluginServicesFactory();
		factory.configure(null, null, null, environment, new HostEventBus());

		Plugin plugin = new Plugin("scope-demo", "1.0.0", PluginState.STARTED, "demo");
		PluginServices services = factory.servicesFor(plugin);
		PluginScope scope = services.scope();
		scope.session().put("chave", "valor");
		assertEquals("valor", scope.session().get("chave", String.class).orElse(null));
		assertFalse(scope.session().isClosed());

		factory.release("scope-demo");
		factory.release("scope-demo");

		assertTrue(scope.session().isClosed());
		assertTrue(scope.session().attributes().isEmpty());
	}
}
