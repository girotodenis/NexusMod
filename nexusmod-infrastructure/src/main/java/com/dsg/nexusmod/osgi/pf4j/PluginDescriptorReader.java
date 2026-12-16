package com.dsg.nexusmod.osgi.pf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import org.pf4j.PluginDependency;
import org.pf4j.PluginManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInspection;

/**
 * Lê e valida o descritor {@code plugin.properties} contido em um JAR de plugin,
 * produzindo uma {@link PluginInspection} com metadados e problemas encontrados.
 *
 * <p>É o componente responsável por validar o “contrato de descritor” antes de qualquer
 * instalação: verifica existência, tipo e permissão de leitura do arquivo, campos
 * obrigatórios ({@code plugin.id}, {@code plugin.version}, {@code plugin.class}), formato de
 * versão semântica, compatibilidade do host via {@code plugin.requires}, sintaxe de
 * {@code plugin.dependencies} (delegando a resolução ao
 * {@link PluginDependencyResolver}) e a possibilidade de duplicidade de versão do mesmo
 * plugin em caminho distinto.</p>
 *
 * <p>Colabora com o {@link PluginManager} do PF4J para consultar versão do host, plugins já
 * carregados e o {@code VersionManager}, e com o {@link PluginDependencyResolver} para
 * validar dependências. É utilizado pelo {@link PluginInstallCoordinator} tanto na inspeção
 * direta ({@link PluginInstallCoordinator#inspect(Path)}) quanto no fluxo de instalação, e
 * pelo {@link Pf4jLifecycleAdapter} para ler o {@code plugin.homepage} de plugins
 * carregados.</p>
 *
 * <p>Todas as operações de inspeção são somente leitura e não modificam o estado do host;
 * os problemas são reportados como {@link PluginInspection.Issue} com códigos tipados em
 * {@link PluginInstallErrorCode} em vez de lançar exceções. Os métodos utilitários estáticos
 * ({@link #normalizePath(Path)}, {@link #trimToNull(String)}, {@link #isSamePath(Path, Path)}
 * e {@link #describeFailure(Throwable)}) são compartilhados com o
 * {@link PluginDependencyResolver} e o {@link PluginInstallCoordinator}.</p>
 */
public class PluginDescriptorReader {

	/** Logger usado para registrar, em nível {@code TRACE}, falhas ao ler {@code homepage}. */
	private static final Logger log = LoggerFactory.getLogger(PluginDescriptorReader.class);

	/** Gerenciador PF4J usado para consultar versão do host e plugins já carregados. */
	private final PluginManager pluginManager;

	/** Resolvedor de dependências; pode ser {@code null} para pular validação de dependências. */
	private final PluginDependencyResolver dependencyResolver;

	/**
	 * Cria o leitor de descritores.
	 *
	 * @param pluginManager      gerenciador PF4J do host, usado nas validações de versão e
	 *                           duplicidade
	 * @param dependencyResolver resolvedor de dependências aplicado após a leitura do
	 *                           descritor; quando {@code null}, a validação de dependências
	 *                           é omitida
	 */
	public PluginDescriptorReader(PluginManager pluginManager, PluginDependencyResolver dependencyResolver) {
		this.pluginManager = pluginManager;
		this.dependencyResolver = dependencyResolver;
	}

	/**
	 * Inspeciona o JAR informado e devolve os metadados e todos os problemas detectados.
	 *
	 * <p>O fluxo de validação é: checagem do caminho e do arquivo (existência, tipo regular,
	 * permissão de leitura) com {@code INVALID_PATH}; leitura do {@code plugin.properties}
	 * (falhas de leitura ou ZIP inválido geram {@code INVALID_DESCRIPTOR}); validação dos
	 * campos obrigatórios, formato semântico de versão e compatibilidade do host
	 * ({@code plugin.requires}) com {@code HOST_INCOMPATIBLE}; interpretação de
	 * {@code plugin.dependencies}; resolução de dependências pelo
	 * {@link PluginDependencyResolver}; e detecção de versão duplicada instalada em outro
	 * caminho ({@code DUPLICATE_VERSION}).</p>
	 *
	 * <p>Quando o caminho é inválido, ainda assim retorna uma inspeção inválida com o
	 * caminho normalizado (ou {@code null}); após leitura bem-sucedida, todos os erros são
	 * acumulados em {@link PluginInspection#issues()}. Nenhuma exceção é lançada para
	 * problemas de entrada.</p>
	 *
	 * @param jarPath caminho do JAR (ou arquivo de plugin) a inspecionar
	 * @return a {@link PluginInspection} resultante, com {@code valid} falso quando houver
	 *         ao menos uma issue
	 */
	public PluginInspection inspect(Path jarPath) {
		Path normalized = normalizePath(jarPath);
		if (jarPath == null) {
			return PluginInspection.invalid(null,
					new PluginInspection.Issue(PluginInstallErrorCode.INVALID_PATH, "Caminho do plugin não informado."));
		}
		if (!Files.exists(jarPath)) {
			return PluginInspection.invalid(normalized, new PluginInspection.Issue(
					PluginInstallErrorCode.INVALID_PATH, "Arquivo do plugin não encontrado: " + jarPath));
		}
		if (!Files.isRegularFile(jarPath)) {
			return PluginInspection.invalid(normalized, new PluginInspection.Issue(
					PluginInstallErrorCode.INVALID_PATH, "Caminho do plugin não é um arquivo: " + jarPath));
		}
		if (!Files.isReadable(jarPath)) {
			return PluginInspection.invalid(normalized, new PluginInspection.Issue(
					PluginInstallErrorCode.INVALID_PATH, "Arquivo do plugin não pode ser lido: " + jarPath));
		}

		Properties props;
		try {
			props = readPluginProperties(normalized);
		} catch (IOException e) {
			return PluginInspection.invalid(normalized,
					new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR, e.getMessage()));
		}

		List<PluginInspection.Issue> issues = new ArrayList<>();
		String pluginId = trimToNull(props.getProperty("plugin.id"));
		String version = trimToNull(props.getProperty("plugin.version"));
		String pluginClass = trimToNull(props.getProperty("plugin.class"));
		String description = props.getProperty("plugin.description");
		String provider = props.getProperty("plugin.provider");
		String requires = trimToNull(props.getProperty("plugin.requires"));

		if (pluginId == null) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.id é obrigatório."));
		} else if (pluginId.chars().anyMatch(Character::isWhitespace)) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.id não pode conter espaços."));
		}
		if (version == null) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.version é obrigatório."));
		} else if (!isValidVersion(version)) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.version inválido ('" + version + "'); use versão semântica (ex.: 1.0.0)."));
		}
		if (pluginClass == null) {
			issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
					"plugin.class é obrigatório."));
		}

		if (requires != null) {
			String hostVersion = pluginManager.getSystemVersion();
			try {
				if (hostVersion == null || hostVersion.isBlank()) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.HOST_INCOMPATIBLE,
							"Não foi possível verificar plugin.requires '" + requires + "': versão do host desconhecida."));
				} else if (!pluginManager.getVersionManager().checkVersionConstraint(hostVersion, requires)) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.HOST_INCOMPATIBLE,
							"Plugin exige host " + requires + ", versão atual " + hostVersion + "."));
				}
			} catch (RuntimeException e) {
				issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
						"plugin.requires inválido ('" + requires + "'): " + describeFailure(e)));
			}
		}

		List<PluginInspection.Dependency> dependencies = new ArrayList<>();
		String rawDependencies = props.getProperty("plugin.dependencies");
		if (rawDependencies != null && !rawDependencies.isBlank()) {
			for (String token : rawDependencies.split(",")) {
				String raw = token.trim();
				if (raw.isEmpty()) {
					continue;
				}
				PluginDependency parsed;
				try {
					parsed = new PluginDependency(raw);
				} catch (RuntimeException e) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
							"Dependência inválida em plugin.dependencies: '" + raw + "'."));
					continue;
				}
				String dependencyId = trimToNull(parsed.getPluginId());
				if (dependencyId == null) {
					issues.add(new PluginInspection.Issue(PluginInstallErrorCode.INVALID_DESCRIPTOR,
							"Dependência sem plugin.id em plugin.dependencies: '" + raw + "'."));
					continue;
				}
				dependencies.add(new PluginInspection.Dependency(dependencyId,
						parsed.getPluginVersionSupport(), parsed.isOptional()));
			}
		}

		if (dependencyResolver != null) {
			dependencyResolver.resolveIssues(pluginId, normalized, dependencies, issues);
		}

		if (pluginId != null && version != null) {
			org.pf4j.PluginWrapper existing = pluginManager.getPlugin(pluginId);
			if (existing != null && java.util.Objects.equals(version, existing.getDescriptor().getVersion())
					&& !isSamePath(existing.getPluginPath(), normalized)) {
				issues.add(new PluginInspection.Issue(PluginInstallErrorCode.DUPLICATE_VERSION,
						"Plugin '" + pluginId + "' versão " + version + " já está instalado a partir de "
								+ existing.getPluginPath() + "; desinstale-o ou incremente plugin.version."));
			}
		}

		return new PluginInspection(normalized, pluginId, version, pluginClass, description, provider, requires,
				dependencies, issues);
	}

	/**
	 * Verifica se a versão informada é aceita pelo {@code VersionManager} do PF4J, usando a
	 * comparação contra {@code 0.0.0} como teste de formato semântico.
	 *
	 * @param version versão declarada em {@code plugin.version}
	 * @return {@code true} quando a versão é semanticamente válida; {@code false} quando
	 *         {@code compareVersions} lança exceção de runtime
	 */
	private boolean isValidVersion(String version) {
		try {
			pluginManager.getVersionManager().compareVersions(version, "0.0.0");
			return true;
		} catch (RuntimeException e) {
			return false;
		}
	}

	/**
	 * Lê a propriedade {@code plugin.homepage} de um plugin carregado, aceitando tanto um
	 * diretório de plugin (com {@code plugin.properties} no nível raiz) quanto um arquivo JAR.
	 *
	 * <p>Retorna {@code null} quando o caminho é nulo, o arquivo/descritor não existe ou a
	 * propriedade está ausente ou em branco. Qualquer falha de leitura é registrada em
	 * {@code TRACE} e tratada como ausência de homepage, pois é um dado opcional de
	 * apresentação.</p>
	 *
	 * @param pluginPath caminho do plugin (diretório ou JAR)
	 * @return a URL de homepage aparada, ou {@code null} se não disponível
	 */
	public String readHomepage(Path pluginPath) {
		if (pluginPath == null) {
			return null;
		}
		try {
			if (Files.isDirectory(pluginPath)) {
				Path descriptor = pluginPath.resolve("plugin.properties");
				if (!Files.isRegularFile(descriptor)) {
					return null;
				}
				try (InputStream in = Files.newInputStream(descriptor)) {
					Properties properties = new Properties();
					properties.load(in);
					return trimToNull(properties.getProperty("plugin.homepage"));
				}
			}
			return trimToNull(readPluginProperties(pluginPath).getProperty("plugin.homepage"));
		} catch (Exception e) {
			log.trace("Não foi possível ler plugin.homepage de {}", pluginPath, e);
			return null;
		}
	}

	/**
	 * Lê o arquivo {@code plugin.properties} presente na raiz de um JAR de plugin.
	 *
	 * <p>Abre o arquivo como {@link JarFile}, localiza a entrada {@code plugin.properties} e
	 * carrega suas propriedades. Caso o arquivo não seja um ZIP/JAR válido, converte a
	 * {@link java.util.zip.ZipException} em {@link IOException} com mensagem descritiva; se a
	 * entrada não existir, lança {@link IOException}.</p>
	 *
	 * @param jarPath caminho do JAR de plugin
	 * @return as propriedades lidas do descritor
	 * @throws IOException se o arquivo não puder ser aberto/lido, não for um JAR válido ou não
	 *                     contiver {@code plugin.properties}
	 */
	public static Properties readPluginProperties(Path jarPath) throws IOException {
		try (JarFile jarFile = new JarFile(jarPath.toFile())) {
			JarEntry entry = jarFile.getJarEntry("plugin.properties");
			if (entry == null) {
				throw new IOException("plugin.properties não encontrado no JAR: " + jarPath.getFileName());
			}
			try (InputStream inputStream = jarFile.getInputStream(entry)) {
				Properties properties = new Properties();
				properties.load(inputStream);
				return properties;
			}
		} catch (java.util.zip.ZipException e) {
			throw new IOException("Arquivo não é um JAR válido: " + jarPath.getFileName(), e);
		}
	}

	/**
	 * Obtém as propriedades do descritor convertendo qualquer falha de leitura em exceção de
	 * runtime, útil para chamadores que não tratam {@link IOException}.
	 *
	 * @param pluginPath caminho do JAR de plugin
	 * @return as propriedades do {@code plugin.properties}
	 * @throws RuntimeException se o arquivo não puder ser lido ou não for um JAR de plugin
	 *                          válido, envolvendo a causa original
	 * @see #readPluginProperties(Path)
	 */
	public static Properties getPluginProperties(Path pluginPath) {
		try {
			return readPluginProperties(pluginPath);
		} catch (Exception e) {
			throw new RuntimeException("não é um plugin", e);
		}
	}

	/**
	 * Normaliza um caminho para absoluto e sem segmentos redundantes, preservando {@code null}.
	 *
	 * @param path caminho de entrada, possivelmente relativo ou nulo
	 * @return o caminho absoluto normalizado, ou {@code null} se a entrada for {@code null}
	 */
	static Path normalizePath(Path path) {
		return path == null ? null : path.toAbsolutePath().normalize();
	}

	/**
	 * Apara espaços nas extremidades e converte resultados vazios em {@code null}.
	 *
	 * @param value texto de entrada, possivelmente nulo
	 * @return o texto aparado, ou {@code null} se a entrada for nula ou em branco
	 */
	static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	/**
	 * Compara dois caminhos considerando tanto a igualdade normalizada quanto a identidade
	 * real no sistema de arquivos (links simbólicos e caminhos relativos equivalentes).
	 *
	 * @param first  primeiro caminho
	 * @param second segundo caminho
	 * @return {@code true} se ambos representam o mesmo arquivo; {@code false} se algum for
	 *         nulo ou não existirem no disco
	 */
	static boolean isSamePath(Path first, Path second) {
		if (first == null || second == null) {
			return false;
		}
		Path a = normalizePath(first);
		Path b = normalizePath(second);
		if (a.equals(b)) {
			return true;
		}
		try {
			return Files.exists(a) && Files.exists(b) && Files.isSameFile(a, b);
		} catch (IOException e) {
			return false;
		}
	}

	/**
	 * Extrai uma mensagem legível de uma falha, usando a mensagem da causa quando a
	 * mensagem principal está ausente e, como último recurso, o nome simples da classe.
	 *
	 * @param t exceção inspecionada
	 * @return texto não vazio descrevendo a falha
	 */
	static String describeFailure(Throwable t) {
		String message = t.getMessage();
		if ((message == null || message.isBlank()) && t.getCause() != null) {
			message = t.getCause().getMessage();
		}
		if (message == null || message.isBlank()) {
			message = t.getClass().getSimpleName();
		}
		return message;
	}
}
