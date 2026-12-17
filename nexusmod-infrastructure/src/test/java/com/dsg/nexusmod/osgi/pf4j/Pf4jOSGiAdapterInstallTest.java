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
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginUninstallResult;

/**
 * Testes do fluxo de inspeção, instalação, atualização e desinstalação de plugins no
 * {@link Pf4jOSGiAdapter}.
 *
 * <p>Cada cenário monta JARs reais em um diretório temporário para validar regras de descritor,
 * compatibilidade de versão do host, dependências, idempotência, rollback em falha de início,
 * timeout e limpeza dos arquivos instalados.</p>
 */
class Pf4jOSGiAdapterInstallTest {

	/** Diretório temporário fornecido pelo JUnit para os arquivos do teste. */
	@TempDir
	Path tempDir;

	/** Diretório de plugins do ambiente de teste. */
	private Path pluginsDir;
	/** Adaptador OSGi/PF4J sob teste. */
	private Pf4jOSGiAdapter adapter;

	/**
	 * Prepara um ambiente de host temporário com as pastas de plugins e staging e cria um novo
	 * {@link Pf4jOSGiAdapter} antes de cada teste.
	 *
	 * @throws IOException se os diretórios não puderem ser criados
	 */
	@BeforeEach
	void setUp() throws IOException {
		Path appHome = tempDir.resolve("app");
		pluginsDir = appHome.resolve("plugins");
		Path stagingDir = appHome.resolve("staging");
		Files.createDirectories(pluginsDir);
		Files.createDirectories(stagingDir);
		HostEnvironment hostEnvironment = new HostEnvironment(appHome, pluginsDir, stagingDir);
		adapter = new Pf4jOSGiAdapter(null, hostEnvironment);
	}

	/**
	 * Cenário: JARs inexistente, sem {@code plugin.properties}, com descritor incompleto e descritor
	 * válido são inspecionados.<br>
	 * Ação: chama {@code inspect} em cada arquivo.<br>
	 * Resultado esperado: os três primeiros são rejeitados com os códigos {@code INVALID_PATH} e
	 * {@code INVALID_DESCRIPTOR} (com mensagens citando campos obrigatórios ausentes), enquanto o
	 * JAR válido retorna {@code valid}, {@code pluginId}, {@code version} e {@code pluginClass}
	 * extraídos corretamente.
	 *
	 * @throws IOException se a criação dos JARs falhar
	 */
	@Test
	void inspectRejectsMissingAndInvalidDescriptors() throws IOException {
		PluginInspection missing = adapter.inspect(pluginsDir.resolve("nao-existe.jar"));
		assertFalse(missing.isValid());
		assertEquals(PluginInstallErrorCode.INVALID_PATH, missing.issues().get(0).code());

		Path withoutDescriptor = pluginsDir.resolve("sem.properties.jar");
		createJarWithProperties(withoutDescriptor, Map.of(), false);
		PluginInspection noProperties = adapter.inspect(withoutDescriptor);
		assertFalse(noProperties.isValid());
		assertEquals(PluginInstallErrorCode.INVALID_DESCRIPTOR, noProperties.issues().get(0).code());

		Path incomplete = pluginsDir.resolve("incompleto.jar");
		createJarWithProperties(incomplete, Map.of("plugin.id", "incompleto"), true);
		PluginInspection incompleteInspection = adapter.inspect(incomplete);
		assertFalse(incompleteInspection.isValid());
		assertTrue(incompleteInspection.issues().stream()
				.anyMatch(issue -> issue.message().contains("plugin.version")));
		assertTrue(incompleteInspection.issues().stream()
				.anyMatch(issue -> issue.message().contains("plugin.class")));

		Path valid = createPluginJar(pluginsDir.resolve("valido.jar"), "valido", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		PluginInspection validInspection = adapter.inspect(valid);
		assertTrue(validInspection.isValid());
		assertEquals("valido", validInspection.pluginId());
		assertEquals("1.0.0", validInspection.version());
		assertEquals(FixturePlugin.class.getName(), validInspection.pluginClass());
	}

	/**
	 * Cenário: JARs com versão inválida, requisito de host incompatível, dependência obrigatória
	 * ausente, dependência opcional ausente e dependência com versão incompatível são inspecionados.<br>
	 * Ação: chama {@code inspect} em cada um (e instala um plugin base para o cenário de versão).<br>
	 * Resultado esperado: cada falha retorna o código esperado ({@code INVALID_DESCRIPTOR},
	 * {@code HOST_INCOMPATIBLE}, {@code DEPENDENCY_MISSING}, {@code DEPENDENCY_VERSION_MISMATCH}),
	 * enquanto a dependência opcional é aceita e marcada como opcional.
	 *
	 * @throws IOException se a criação dos JARs falhar
	 */
	@Test
	void inspectValidatesVersionHostCompatibilityAndDependencies() throws IOException {
		Path invalidVersion = createPluginJar(pluginsDir.resolve("versao-invalida.jar"), "versao-invalida",
				"nao-e-semver", FixturePlugin.class.getName(), Map.of());
		PluginInspection versionInspection = adapter.inspect(invalidVersion);
		assertFalse(versionInspection.isValid());
		assertEquals(PluginInstallErrorCode.INVALID_DESCRIPTOR, versionInspection.issues().get(0).code());

		Path incompatibleHost = createPluginJar(pluginsDir.resolve("host-incompativel.jar"), "host-incompativel",
				"1.0.0", FixturePlugin.class.getName(), Map.of("plugin.requires", ">=1.0.0"));
		PluginInspection hostInspection = adapter.inspect(incompatibleHost);
		assertFalse(hostInspection.isValid());
		assertEquals(PluginInstallErrorCode.HOST_INCOMPATIBLE, hostInspection.issues().get(0).code());

		Path missingDependency = createPluginJar(pluginsDir.resolve("dependencia-ausente.jar"), "dependencia-ausente",
				"1.0.0", FixturePlugin.class.getName(), Map.of("plugin.dependencies", "plugin-inexistente"));
		PluginInspection dependencyInspection = adapter.inspect(missingDependency);
		assertFalse(dependencyInspection.isValid());
		assertEquals(PluginInstallErrorCode.DEPENDENCY_MISSING, dependencyInspection.issues().get(0).code());

		Path optionalDependency = createPluginJar(pluginsDir.resolve("dependencia-opcional.jar"),
				"dependencia-opcional", "1.0.0", FixturePlugin.class.getName(),
				Map.of("plugin.dependencies", "plugin-inexistente?"));
		PluginInspection optionalInspection = adapter.inspect(optionalDependency);
		assertTrue(optionalInspection.isValid());
		assertTrue(optionalInspection.dependencies().get(0).optional());

		Path baseJar = createPluginJar(pluginsDir.resolve("base-plugin-1.0.0.jar"), "base-plugin", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		assertTrue(adapter.install(baseJar).success());

		Path versionMismatch = createPluginJar(pluginsDir.resolve("exige-base-2.jar"), "exige-base-2", "1.0.0",
				FixturePlugin.class.getName(), Map.of("plugin.dependencies", "base-plugin@>=2.0.0"));
		PluginInspection mismatchInspection = adapter.inspect(versionMismatch);
		assertFalse(mismatchInspection.isValid());
		assertEquals(PluginInstallErrorCode.DEPENDENCY_VERSION_MISMATCH,
				mismatchInspection.issues().get(0).code());
	}

	/**
	 * Cenário: instalação de um plugin válido e reinstalação do mesmo JAR.<br>
	 * Ação: chama {@code install} duas vezes e verifica o estado do bundle.<br>
	 * Resultado esperado: ambas as instalações retornam sucesso sem rollback, com estado
	 * {@code STARTED}; o plugin permanece carregado uma única vez com versão {@code 1.0.0}.
	 *
	 * @throws IOException se a criação do JAR falhar
	 */
	@Test
	void installStartsPluginAndSameJarReinstallIsIdempotent() throws IOException {
		Path jar = createPluginJar(pluginsDir.resolve("demo-1.0.0.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());

		PluginInstallResult first = adapter.install(jar);
		assertTrue(first.success());
		assertEquals("demo", first.pluginId());
		assertEquals("1.0.0", first.version());
		assertEquals("STARTED", first.state());
		assertFalse(first.rollbackAttempted());

		assertLoadedState("demo", "1.0.0", "STARTED");

		PluginInstallResult second = adapter.install(jar);
		assertTrue(second.success());
		assertEquals("STARTED", second.state());
		assertFalse(second.rollbackAttempted());
		assertLoadedState("demo", "1.0.0", "STARTED");
	}

	/**
	 * Cenário: um plugin já instalado e um novo JAR com descritor inválido para o mesmo id.<br>
	 * Ação: tenta instalar o JAR inválido.<br>
	 * Resultado esperado: a instalação falha com {@code INVALID_DESCRIPTOR}, sem tentativa de
	 * rollback, e o plugin previamente instalado continua carregado na versão {@code 1.0.0}.
	 *
	 * @throws IOException se a criação dos JARs falhar
	 */
	@Test
	void installInvalidDescriptorDoesNotTouchInstalledPlugin() throws IOException {
		Path oldJar = createPluginJar(pluginsDir.resolve("demo-1.0.0.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		assertTrue(adapter.install(oldJar).success());

		Path invalid = createJarWithProperties(pluginsDir.resolve("demo-2.0.0.jar"),
				Map.of("plugin.id", "demo", "plugin.version", "2.0.0"), true);
		PluginInstallResult result = adapter.install(invalid);

		assertFalse(result.success());
		assertEquals(PluginInstallErrorCode.INVALID_DESCRIPTOR, result.errorCode());
		assertFalse(result.rollbackAttempted());
		assertLoadedState("demo", "1.0.0", "STARTED");
	}

	/**
	 * Cenário: dois JARs em caminhos diferentes declaram o mesmo plugin na mesma versão.<br>
	 * Ação: instala o primeiro e tenta instalar o segundo.<br>
	 * Resultado esperado: a segunda instalação é rejeitada com {@code DUPLICATE_VERSION} e o plugin
	 * original permanece ativo na versão {@code 1.0.0}.
	 *
	 * @throws IOException se a criação dos JARs falhar
	 */
	@Test
	void installRejectsSameVersionFromDifferentPath() throws IOException {
		Path firstJar = createPluginJar(pluginsDir.resolve("demo-a.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		assertTrue(adapter.install(firstJar).success());

		Path secondJar = createPluginJar(pluginsDir.resolve("demo-b.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		PluginInstallResult result = adapter.install(secondJar);

		assertFalse(result.success());
		assertEquals(PluginInstallErrorCode.DUPLICATE_VERSION, result.errorCode());
		assertLoadedState("demo", "1.0.0", "STARTED");
	}

	/**
	 * Cenário: uma nova versão do plugin é instalada sobre uma versão anterior.<br>
	 * Ação: instala {@code demo 1.0.0} e depois {@code demo 2.0.0}.<br>
	 * Resultado esperado: a atualização retorna sucesso e estado {@code STARTED} na versão
	 * {@code 2.0.0}; o JAR antigo é removido do diretório de plugins e o novo permanece.
	 *
	 * @throws IOException se a criação dos JARs falhar
	 */
	@Test
	void installReplacesDifferentVersionAndRemovesOldJarFromPluginsDir() throws IOException {
		Path oldJar = createPluginJar(pluginsDir.resolve("demo-1.0.0.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		assertTrue(adapter.install(oldJar).success());

		Path newJar = createPluginJar(pluginsDir.resolve("demo-2.0.0.jar"), "demo", "2.0.0",
				FixturePlugin.class.getName(), Map.of());
		PluginInstallResult result = adapter.install(newJar);

		assertTrue(result.success());
		assertEquals("2.0.0", result.version());
		assertEquals("STARTED", result.state());
		assertLoadedState("demo", "2.0.0", "STARTED");
		assertFalse(Files.exists(oldJar));
		assertTrue(Files.exists(newJar));
	}

	/**
	 * Cenário: a nova versão do plugin referencia uma classe inexistente e falha ao iniciar.<br>
	 * Ação: instala a versão {@code 2.0.0} defeituosa sobre a {@code 1.0.0} funcional.<br>
	 * Resultado esperado: a instalação falha com {@code START_FAILED}, tenta e obtém sucesso no
	 * rollback, restaura a versão anterior com mensagem indicando restauração e mantém o JAR antigo
	 * no diretório de plugins.
	 *
	 * @throws IOException se a criação dos JARs falhar
	 */
	@Test
	void installRollsBackWhenNewVersionFailsToStart() throws IOException {
		Path oldJar = createPluginJar(pluginsDir.resolve("demo-1.0.0.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		assertTrue(adapter.install(oldJar).success());

		Path failingJar = createPluginJar(pluginsDir.resolve("demo-2.0.0.jar"), "demo", "2.0.0",
				"com.dsg.nexusmod.osgi.pf4j.NaoExiste", Map.of());
		PluginInstallResult result = adapter.install(failingJar);

		assertFalse(result.success());
		assertEquals(PluginInstallErrorCode.START_FAILED, result.errorCode());
		assertTrue(result.rollbackAttempted());
		assertTrue(result.rollbackSucceeded());
		assertTrue(result.message().contains("versão anterior restaurada"));
		assertLoadedState("demo", "1.0.0", "STARTED");
		assertTrue(Files.exists(oldJar));
	}

	/**
	 * Cenário: um JAR instalado é sobrescrito no mesmo caminho por uma versão defeituosa.<br>
	 * Ação: reescreve o arquivo com o mesmo id/versão apontando para classe inexistente e tenta
	 * instalá-lo.<br>
	 * Resultado esperado: a instalação falha com {@code START_FAILED}, o rollback usando o backup do
	 * plugin instalado é bem-sucedido, o plugin retorna ao estado {@code STARTED 1.0.0} e o JAR
	 * restaurado é considerado válido por {@code inspect}.
	 *
	 * @throws IOException se a criação dos JARs falhar
	 */
	@Test
	void installRollsBackInPlaceOverwriteUsingInstalledBackup() throws IOException {
		Path jar = createPluginJar(pluginsDir.resolve("demo.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		assertTrue(adapter.install(jar).success());

		createPluginJar(jar, "demo", "1.0.0", "com.dsg.nexusmod.osgi.pf4j.NaoExiste", Map.of());
		PluginInstallResult result = adapter.install(jar);

		assertFalse(result.success());
		assertEquals(PluginInstallErrorCode.START_FAILED, result.errorCode());
		assertTrue(result.rollbackAttempted());
		assertTrue(result.rollbackSucceeded());
		assertLoadedState("demo", "1.0.0", "STARTED");
		assertTrue(adapter.inspect(jar).isValid());
	}

	/**
	 * Cenário: instalação de uma atualização com timeout praticamente nulo.<br>
	 * Ação: chama {@code install} com {@link PluginInstallOptions} cujo timeout é de um nanossegundo.<br>
	 * Resultado esperado: a operação falha com {@code TIMEOUT}, sem tentativa de rollback, e o plugin
	 * previamente instalado permanece ativo na versão {@code 1.0.0}.
	 *
	 * @throws IOException se a criação dos JARs falhar
	 */
	@Test
	void installTimeoutLeavesInstalledPluginUntouched() throws IOException {
		Path oldJar = createPluginJar(pluginsDir.resolve("demo-1.0.0.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		assertTrue(adapter.install(oldJar).success());

		Path newJar = createPluginJar(pluginsDir.resolve("demo-2.0.0.jar"), "demo", "2.0.0",
				FixturePlugin.class.getName(), Map.of());
		PluginInstallResult result = adapter.install(newJar,
				PluginInstallOptions.defaults().withTimeout(Duration.ofNanos(1)));

		assertFalse(result.success());
		assertEquals(PluginInstallErrorCode.TIMEOUT, result.errorCode());
		assertFalse(result.rollbackAttempted());
		assertLoadedState("demo", "1.0.0", "STARTED");
	}

	/**
	 * Cenário: desinstalação de um plugin instalado e nova tentativa de desinstalação.<br>
	 * Ação: chama {@code uninstall("demo")} duas vezes.<br>
	 * Resultado esperado: a primeira remove o bundle da lista de plugins; a segunda falha com código
	 * {@code NOT_INSTALLED}.
	 *
	 * @throws IOException se a criação do JAR falhar
	 */
	@Test
	void uninstallRemovesPluginAndReportsMissingPlugin() throws IOException {
		Path jar = createPluginJar(pluginsDir.resolve("demo-1.0.0.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		assertTrue(adapter.install(jar).success());

		PluginUninstallResult uninstall = adapter.uninstall("demo");
		assertTrue(uninstall.success());
		assertTrue(adapter.bundles().stream().noneMatch(plugin -> "demo".equals(plugin.getPluginId())));

		PluginUninstallResult again = adapter.uninstall("demo");
		assertFalse(again.success());
		assertEquals(PluginInstallErrorCode.NOT_INSTALLED, again.errorCode());
	}

	/**
	 * Cenário: plugin carregado instalado na pasta de plugins.<br>
	 * Ação: chama o legado {@code deleteBundle("demo")}.<br>
	 * Resultado esperado: o plugin é descarregado do runtime, some das listas de bundles e
	 * plugins disponíveis e o JAR é apagado do disco.
	 *
	 * @throws IOException se a criação do JAR falhar
	 */
	@Test
	void deleteBundleRemovesLoadedPluginAndJar() throws IOException {
		Path jar = createPluginJar(pluginsDir.resolve("demo-1.0.0.jar"), "demo", "1.0.0",
				FixturePlugin.class.getName(), Map.of());
		assertTrue(adapter.install(jar).success());

		adapter.deleteBundle("demo");

		assertTrue(adapter.bundles().stream().noneMatch(plugin -> "demo".equals(plugin.getPluginId())));
		assertTrue(adapter.availablePlugins().stream().noneMatch(plugin -> "demo".equals(plugin.getPluginId())));
		assertFalse(Files.exists(jar));
	}

	/**
	 * Cenário: JAR válido na pasta de plugins que ainda não foi carregado no gerenciador.<br>
	 * Ação: chama {@code deleteBundle("aguardando")}.<br>
	 * Resultado esperado: o JAR é apagado do disco e uma nova tentativa retorna
	 * {@code NOT_INSTALLED}.
	 *
	 * @throws IOException se a criação do JAR falhar
	 */
	@Test
	void deleteBundleRemovesDiscoveredJarNotLoaded() throws IOException {
		Path jar = createPluginJar(pluginsDir.resolve("aguardando-1.0.0.jar"), "aguardando", "1.0.0",
				FixturePlugin.class.getName(), Map.of());

		adapter.deleteBundle("aguardando");

		assertFalse(Files.exists(jar));
		PluginUninstallResult again = adapter.uninstall("aguardando");
		assertFalse(again.success());
		assertEquals(PluginInstallErrorCode.NOT_INSTALLED, again.errorCode());
	}

	/**
	 * Verifica que o plugin está carregado no adaptador com a versão e o estado esperados.
	 *
	 * @param pluginId identificador do plugin
	 * @param version versão esperada
	 * @param state estado esperado
	 */
	private void assertLoadedState(String pluginId, String version, String state) {
		List<Plugin> bundles = adapter.bundles();
		Plugin found = bundles.stream()
				.filter(plugin -> pluginId.equals(plugin.getPluginId()))
				.findFirst()
				.orElse(null);
		assertTrue(found != null, "Plugin '" + pluginId + "' deveria estar carregado");
		assertEquals(version, found.getVersao());
		assertEquals(state, found.getState());
	}

	/**
	 * Cria um JAR de plugin com o descritor padrão preenchido e propriedades extras opcionais.
	 *
	 * @param jarPath caminho de destino do JAR
	 * @param pluginId identificador do plugin
	 * @param version versão do plugin
	 * @param pluginClass nome completamente qualificado da classe do plugin
	 * @param extraProperties propriedades adicionais do descritor
	 * @return o caminho do JAR criado
	 * @throws IOException se a escrita falhar
	 */
	private Path createPluginJar(Path jarPath, String pluginId, String version, String pluginClass,
			Map<String, String> extraProperties) throws IOException {
		Map<String, String> properties = new LinkedHashMap<>();
		properties.put("plugin.id", pluginId);
		properties.put("plugin.version", version);
		properties.put("plugin.class", pluginClass);
		properties.put("plugin.provider", "Test Provider");
		properties.put("plugin.description", "Plugin de teste");
		properties.putAll(extraProperties);
		return createJarWithProperties(jarPath, properties, true);
	}

	/**
	 * Cria um JAR contendo opcionalmente o descritor com as propriedades informadas e o bytecode de
	 * {@link FixturePlugin}.
	 *
	 * @param jarPath caminho de destino do JAR
	 * @param properties propriedades gravadas em {@code plugin.properties}
	 * @param includeDescriptor indica se o arquivo {@code plugin.properties} deve ser incluído
	 * @return o caminho do JAR criado
	 * @throws IOException se a escrita falhar
	 */
	private Path createJarWithProperties(Path jarPath, Map<String, String> properties, boolean includeDescriptor)
			throws IOException {
		Files.createDirectories(jarPath.getParent());
		try (OutputStream out = Files.newOutputStream(jarPath);
				JarOutputStream jar = new JarOutputStream(out)) {
			if (includeDescriptor) {
				jar.putNextEntry(new JarEntry("plugin.properties"));
				StringBuilder content = new StringBuilder();
				properties.forEach((key, value) -> content.append(key).append('=').append(value).append('\n'));
				jar.write(content.toString().getBytes(StandardCharsets.ISO_8859_1));
				jar.closeEntry();
			}
			jar.putNextEntry(new JarEntry(FixturePlugin.class.getName().replace('.', '/') + ".class"));
			try (InputStream classBytes = FixturePlugin.class
					.getResourceAsStream(FixturePlugin.class.getSimpleName() + ".class")) {
				jar.write(classBytes.readAllBytes());
			}
			jar.closeEntry();
		}
		return jarPath;
	}
}
