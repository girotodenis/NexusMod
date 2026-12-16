package com.dsg.nexusmod.osgi;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Resultado da inspeção de um jar de plugin, sem carregá-lo no
 * {@code PluginManager}.
 *
 * <p>Contém os metadados lidos do descritor ({@code plugin.properties} /
 * {@code MANIFEST.MF}) e a lista de problemas encontrados
 * ({@link Issue}). Quando {@link #isValid()} é {@code true}, o jar pode ser
 * instalado (sujeito a outras validações do serviço).</p>
 *
 * @param jarPath      caminho do jar inspecionado
 * @param pluginId     identificador declarado do plugin; pode ser {@code null}
 *                     quando o descritor é inválido
 * @param version      versão declarada do plugin; pode ser {@code null}
 * @param pluginClass  nome da classe principal do plugin; pode ser {@code null}
 * @param description  descrição declarada do plugin; pode ser {@code null}
 * @param provider     provedor/autor declarado do plugin; pode ser {@code null}
 * @param requires     requisito de versão do host declarado; pode ser
 *                     {@code null}
 * @param dependencies dependências declaradas por outros plugins; nunca
 *                     {@code null} (lista imutável, possivelmente vazia)
 * @param issues       problemas encontrados na inspeção; nunca {@code null}
 * @see PluginInstallService#inspect(java.nio.file.Path)
 */
public record PluginInspection(
		Path jarPath,
		String pluginId,
		String version,
		String pluginClass,
		String description,
		String provider,
		String requires,
		List<Dependency> dependencies,
		List<Issue> issues) {

	/**
	 * Normaliza as listas de dependências e problemas para listas imutáveis,
	 * substituindo {@code null} por listas vazias.
	 */
	public PluginInspection {
		dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
		issues = issues == null ? List.of() : List.copyOf(issues);
	}

	/**
	 * Indica se a inspeção não encontrou problemas.
	 *
	 * @return {@code true} se {@code issues} estiver vazia
	 */
	public boolean isValid() {
		return issues.isEmpty();
	}

	/**
	 * Cria uma inspeção inválida apenas com o caminho do jar e os problemas.
	 *
	 * @param jarPath caminho do jar inspecionado
	 * @param issues  problemas encontrados; se {@code null}, tratado como vazio
	 * @return inspeção inválida com metadados nulos
	 */
	public static PluginInspection invalid(Path jarPath, Issue... issues) {
		return new PluginInspection(jarPath, null, null, null, null, null, null, List.of(),
				issues == null ? List.of() : List.of(issues));
	}

	/**
	 * Dependência declarada por outro plugin.
	 *
	 * @param pluginId       identificador do plugin do qual se depende
	 * @param versionSupport faixa/expressão de versão suportada
	 * @param optional       {@code true} se a dependência é opcional
	 */
	public record Dependency(String pluginId, String versionSupport, boolean optional) {
	}

	/**
	 * Problema encontrado durante a inspeção.
	 *
	 * @param code    código de erro categorizado
	 * @param message mensagem descritiva do problema
	 */
	public record Issue(PluginInstallErrorCode code, String message) {

		/**
		 * Valida que código e mensagem não são nulos.
		 *
		 * @throws NullPointerException se {@code code} ou {@code message} for
		 *                              {@code null}
		 */
		public Issue {
			Objects.requireNonNull(code, "code");
			Objects.requireNonNull(message, "message");
		}
	}
}
