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

/**
 * Testa a liberação de escopo de plugin pelo
 * {@link HostPluginServicesFactory}, verificando que a sessão do plugin é
 * encerrada e seus atributos são limpos de forma idempotente.
 */
class PluginScopeReleaseTest {

	@TempDir
	Path tempDir;

	/**
	 * Valida que {@code release} fecha a sessão do plugin e remove seus atributos
	 * mesmo quando chamado mais de uma vez.
	 *
	 * O cenário cria o ambiente de host e os serviços do plugin {@code scope-demo},
	 * armazena um valor na sessão e confirma que ela está aberta. A ação chama
	 * {@code release} duas vezes para o mesmo identificador. O resultado esperado é
	 * que a sessão esteja fechada e que o mapa de atributos esteja vazio.
	 */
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
