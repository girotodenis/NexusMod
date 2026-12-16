package com.dsg.nexusmod.osgi.pf4j;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Properties;

import org.pf4j.PluginManager;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInspection;

import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.normalizePath;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.readPluginProperties;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.trimToNull;

/**
 * Resolve e valida as dependências obrigatórias e opcionais declaradas em
 * {@code plugin.dependencies} de um plugin antes da instalação.
 *
 * <p>Colabora diretamente com {@link PluginDescriptorReader}, que delega a este resolvedor a
 * verificação das dependências descobertas no descritor, e com o {@link PluginManager} do
 * PF4J, utilizado tanto para consultar plugins já carregados quanto para validar restrições
 * de versão. Quando a dependência não está carregada no {@link PluginManager}, o resolvedor
 * varre a pasta de plugins do host ({@link HostEnvironment#getPluginsDir()}) em busca de um
 * JAR cujo {@code plugin.properties} declare o {@code plugin.id} procurado, permitindo
 * validar dependências que ainda serão instaladas.</p>
 *
 * <p>Os problemas encontrados não são lançados como exceção: eles são acumulados como
 * {@link PluginInspection.Issue} na lista fornecida pelo chamador, com códigos de
 * {@link PluginInstallErrorCode} ({@code INVALID_DESCRIPTOR}, {@code DEPENDENCY_MISSING} e
 * {@code DEPENDENCY_VERSION_MISMATCH}), de modo que a inspeção possa reportar todos os
 * problemas de uma só vez.</p>
 *
 * <p>Esta classe não mantém estado mutável além das referências recebidas no construtor e
 * não realiza sincronização própria; o acesso à pasta de plugins e ao {@link PluginManager}
 * deve ser feito sob o lock de operações do host ({@code PluginOperationLock}) quando
 * aplicável.</p>
 */
public class PluginDependencyResolver {

	/** Logger usado para registrar, em nível {@code TRACE}, arquivos ignorados na varredura. */
	private static final Logger log = LoggerFactory.getLogger(PluginDependencyResolver.class);

	/** Gerenciador PF4J usado para consultar plugins carregados e validar versões. */
	private final PluginManager pluginManager;

	/** Ambiente do host, fornecido para localizar a pasta de plugins em disco. */
	private final HostEnvironment hostEnvironment;

	/**
	 * Cria o resolvedor de dependências.
	 *
	 * @param pluginManager   gerenciador PF4J do host, usado para consultar plugins e
	 *                        restrições de versão
	 * @param hostEnvironment ambiente do host que expõe a pasta de plugins
	 */
	public PluginDependencyResolver(PluginManager pluginManager, HostEnvironment hostEnvironment) {
		this.pluginManager = pluginManager;
		this.hostEnvironment = hostEnvironment;
	}

	/**
	 * Avalia todas as dependências declaradas e acrescenta à lista {@code issues} as
	 * inconsistências encontradas.
	 *
	 * <p>Para cada dependência:</p>
	 * <ul>
	 *   <li>rejeita auto dependência (o plugin declarando a si mesmo) com
	 *       {@code INVALID_DESCRIPTOR};</li>
	 *   <li>procura a versão disponível via {@link #findDependencyVersion(String, Path)}; se
	 *       ausente e a dependência não for opcional, registra {@code DEPENDENCY_MISSING};</li>
	 *   <li>quando há restrição de versão diferente de vazia ou {@code *}, valida com o
	 *       {@code VersionManager} do PF4J e registra {@code DEPENDENCY_VERSION_MISMATCH} em
	 *       caso de incompatibilidade; restrições inválidas geram {@code INVALID_DESCRIPTOR}.</li>
	 * </ul>
	 *
	 * @param pluginId      identificador do plugin em inspeção, usado para detectar auto
	 *                      dependência
	 * @param currentJar    caminho do JAR em inspeção, excluído da varredura para não
	 *                      encontrar a si próprio
	 * @param dependencies  dependências extraídas do descritor
	 * @param issues        lista coletora onde os problemas são adicionados
	 */
	public void resolveIssues(String pluginId, Path currentJar, List<PluginInspection.Dependency> dependencies,
			List<PluginInspection.Issue> issues) {
		for (PluginInspection.Dependency dependency : dependencies) {
			if (pluginId != null && pluginId.equals(dependency.pluginId())) {
				issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
						"Plugin não pode depender de si mesmo ('" + pluginId + "')."));
				continue;
			}
			String dependencyVersion = findDependencyVersion(dependency.pluginId(), currentJar);
			if (dependencyVersion == null) {
				if (!dependency.optional()) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.DEPENDENCY_MISSING,
							"Dependência obrigatória '" + dependency.pluginId() + "' não encontrada."));
				}
				continue;
			}
			if (dependency.versionSupport() != null && !dependency.versionSupport().isBlank()
					&& !"*".equals(dependency.versionSupport())) {
				try {
					if (!pluginManager.getVersionManager().checkVersionConstraint(dependencyVersion,
							dependency.versionSupport())) {
						issues.add(new PluginInspection.Issue(PluginInstallErrorCode.DEPENDENCY_VERSION_MISMATCH,
								"Dependência '" + dependency.pluginId() + "' exige "
										+ dependency.versionSupport() + ", versão disponível " + dependencyVersion + "."));
					}
				} catch (RuntimeException e) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
							"Restrição de versão inválida para dependência '" + dependency.pluginId()
									+ "': " + dependency.versionSupport()));
				}
			}
		}
	}

	/**
	 * Descobre a versão disponível de uma dependência, preferindo o plugin já carregado no
	 * {@link PluginManager} e recorrendo aos JARs da pasta de plugins.
	 *
	 * <p>Primeiro consulta {@link PluginManager#getPlugin(String)}; se encontrado, devolve a
	 * versão do descritor em memória. Caso contrário, percorre os arquivos {@code .jar} da
	 * pasta de plugins do host, ignorando o próprio JAR em inspeção
	 * ({@code currentJar}), e retorna a versão do primeiro descritor cujo {@code plugin.id}
	 * coincida. Arquivos que não sejam JARs de plugin válidos são silenciosamente ignorados
	 * (registro em {@code TRACE}).</p>
	 *
	 * @param dependencyId identificador do plugin dependência
	 * @param currentJar   caminho do JAR em inspeção, que não deve ser considerado como
	 *                     satisfazendo a dependência
	 * @return a versão encontrada (string possivelmente vazia quando o descritor não a
	 *         informa) ou {@code null} se a dependência não estiver disponível
	 */
	public String findDependencyVersion(String dependencyId, Path currentJar) {
		PluginWrapper loaded = pluginManager.getPlugin(dependencyId);
		if (loaded != null) {
			return Objects.toString(loaded.getDescriptor().getVersion(), "");
		}
		File[] files = hostEnvironment.getPluginsDir().toFile()
				.listFiles((dir, name) -> name.endsWith(".jar"));
		if (files == null) {
			return null;
		}
		Path current = normalizePath(currentJar);
		for (File file : files) {
			Path candidate = file.toPath().toAbsolutePath().normalize();
			if (candidate.equals(current)) {
				continue;
			}
			try {
				Properties props = readPluginProperties(candidate);
				if (dependencyId.equals(trimToNull(props.getProperty("plugin.id")))) {
					return Objects.toString(trimToNull(props.getProperty("plugin.version")), "");
				}
			} catch (IOException e) {
				log.trace("Ignorando arquivo que não é plugin ao procurar dependência: {}", file.getName());
			}
		}
		return null;
	}
}
