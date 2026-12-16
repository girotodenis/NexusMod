package com.dsg.nexusmod.application;

import java.util.List;

import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginInstallService;

/**
 * Contrato de aplicação (use-case) para gerenciamento do ciclo de vida e da
 * visibilidade dos plugins na camada de apresentação.
 *
 * <p>Esta interface é o ponto de entrada usado pela UI (por exemplo, a seção
 * de configurações de plugins) para listar plugins carregados e disponíveis,
 * ativar/desativar um plugin, copiar um JAR para a pasta de plugins, remover
 * um bundle e acessar o serviço de instalação. Ela mantém a apresentação
 * desacoplada dos detalhes do runtime PF4J: a implementação delega aos ports
 * {@link com.dsg.nexusmod.osgi.PluginRepository},
 * {@link com.dsg.nexusmod.osgi.PluginStateStore} e
 * {@link PluginInstallService}.</p>
 *
 * <p>As implementações devem ser seguras para injeção pelo container de DI e
 * podem ser chamadas a partir da EDT ou de threads de fundo; operações que
 * alteram arquivos ou estado do runtime podem bloquear e devem respeitar as
 * regras de concorrência do runtime subjacente.</p>
 */
public interface PluginManagementUseCase {

	/**
	 * Lista os plugins atualmente carregados (bundles ativos ou registrados)
	 * no runtime.
	 *
	 * @return lista de plugins carregados; não deve ser {@code null}.
	 */
	List<Plugin> bundles();

	/**
	 * Lista todos os plugins disponíveis na pasta de plugins, incluindo os que
	 * estão desativados ou ainda não foram carregados.
	 *
	 * @return lista de plugins disponíveis; não deve ser {@code null}.
	 */
	List<Plugin> availablePlugins();

	/**
	 * Copia um JAR de plugin já existente no sistema de arquivos para a pasta
	 * de plugins monitorada pelo host.
	 *
	 * @param canonicalPath caminho canônico do arquivo JAR a copiar.
	 */
	void copyInstallBundle(String canonicalPath);

	/**
	 * Desativa um plugin: interrompe sua execução e persiste o estado
	 * desativado para que ele não seja iniciado nas próximas inicializações.
	 *
	 * @param pluginId identificador do plugin a ser desativado.
	 */
	void disablePlugin(String pluginId);

	/**
	 * Reativa um plugin anteriormente desativado, permitindo que ele volte a
	 * ser iniciado.
	 *
	 * @param pluginId identificador do plugin a ser reativado.
	 */
	void enablePlugin(String pluginId);

	/**
	 * Consulta se um plugin está marcado como desativado.
	 *
	 * @param pluginId identificador do plugin.
	 * @return {@code true} se o plugin estiver desativado; {@code false} caso
	 *         contrário.
	 */
	boolean isPluginDisabled(String pluginId);

	/**
	 * Remove o bundle do plugin identificado, desinstalando-o do runtime.
	 *
	 * @param pluginId identificador do plugin a ser removido.
	 */
	void deleteBundle(String pluginId);

	/**
	 * Explicita o serviço de instalação de plugins usado pelo host,
	 * normalmente decorado com retentativa e logging.
	 *
	 * @return instância de {@link PluginInstallService} usada pelo bootstrap.
	 */
	PluginInstallService installService();
}
