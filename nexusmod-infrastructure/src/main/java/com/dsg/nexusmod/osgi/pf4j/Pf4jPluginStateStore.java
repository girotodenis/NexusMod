package com.dsg.nexusmod.osgi.pf4j;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

import com.dsg.nexusmod.osgi.PluginStateStore;
import com.dsg.nexusmod.ui.SettingsService;

/**
 * Persiste no {@link SettingsService} a lista de plugins desativados pelo usuário.
 *
 * <p>O estado é armazenado em uma única chave de texto ({@code plugins.disabled}) no
 * namespace {@code system}, contendo os identificadores de plugin separados por vírgula,
 * por exemplo {@code tema-escuro,relatorios}. A leitura converte esse texto em um
 * {@link LinkedHashSet}, preservando a ordem de gravação e descartando espaços e entradas
 * vazias; a escrita serializa o conjunto de volta para a mesma chave.</p>
 *
 * <p>Essa classe implementa o port {@link PluginStateStore} e é consumida pelo
 * {@link Pf4jLifecycleAdapter} (para impedir o início de plugins desativados e limpar o
 * estado ao remover o JAR) e pelo {@link PluginInstallCoordinator}, que consulta o estado
 * para decidir se o plugin deve ser iniciado após a instalação.</p>
 *
 * <p>É tolerante a instâncias sem {@link SettingsService} (por exemplo, em testes ou
 * composições mínimas): nesse caso as operações de leitura retornam um conjunto vazio e as
 * de escrita são ignoradas silenciosamente. A classe não realiza sincronização própria;
 * presume-se que {@link SettingsService} seja seguro para acesso concorrente ou que as
 * chamadas ocorram no fluxo de instalação, já serializado pelo
 * {@link PluginInstallCoordinator}.</p>
 */
public class Pf4jPluginStateStore implements PluginStateStore {

	/** Chave do {@link SettingsService} que armazena os IDs de plugins desativados. */
	static final String DISABLED_KEY = "plugins.disabled";

	/** Namespace do {@link SettingsService} no qual a chave de plugins desativados vive. */
	static final String SYSTEM_NS = "system";

	/** Serviço de persistência chave/valor; pode ser {@code null} em composições mínimas. */
	private final SettingsService settingsService;

	/**
	 * Cria o armazenador de estado apoiado no serviço de configurações informado.
	 *
	 * @param settingsService serviço de leitura/escrita de configurações; quando {@code null},
	 *                        o estado desativado não é persistido nem consultado
	 */
	public Pf4jPluginStateStore(SettingsService settingsService) {
		this.settingsService = settingsService;
	}

	/**
	 * Marca o plugin como desativado, gravando seu ID na chave {@code plugins.disabled}.
	 *
	 * <p>Entradas nulas ou em branco são ignoradas sem efeito colateral. A gravação é
	 * idempotente: adicionar um ID já presente reescreve o mesmo conjunto sem duplicá-lo.</p>
	 *
	 * @param pluginId identificador do plugin a desativar
	 */
	@Override
	public void disablePlugin(String pluginId) {
		if (pluginId == null || pluginId.isBlank()) {
			return;
		}
		Set<String> disabled = disabledIds();
		disabled.add(pluginId);
		persistDisabled(disabled);
	}

	/**
	 * Remove o plugin da lista de desativados, permitindo que volte a ser iniciado.
	 *
	 * <p>Entradas nulas ou em branco são ignoradas. Caso o ID não esteja presente, a chave
	 * é reescrita com o mesmo conteúdo (operação idempotente).</p>
	 *
	 * @param pluginId identificador do plugin a reativar
	 */
	@Override
	public void enablePlugin(String pluginId) {
		if (pluginId == null || pluginId.isBlank()) {
			return;
		}
		Set<String> disabled = disabledIds();
		disabled.remove(pluginId);
		persistDisabled(disabled);
	}

	/**
	 * Informa se o plugin está marcado como desativado nas configurações persistidas.
	 *
	 * @param pluginId identificador do plugin consultado; {@code null} resulta em {@code false}
	 * @return {@code true} se o ID constar na lista de desativados, {@code false} caso contrário
	 */
	@Override
	public boolean isPluginDisabled(String pluginId) {
		return pluginId != null && disabledIds().contains(pluginId);
	}

	/**
	 * Remove o plugin da lista de desativados apenas quando ele está presente, evitando
	 * gravações desnecessárias no {@link SettingsService}.
	 *
	 * <p>É utilizada, por exemplo, ao deletar o JAR de um plugin para que o estado
	 * persistido não acumule IDs de plugins que não existem mais.</p>
	 *
	 * @param pluginId identificador do plugin cuja marcação deve ser removida
	 */
	void removeDisabled(String pluginId) {
		Set<String> disabled = disabledIds();
		if (disabled.remove(pluginId)) {
			persistDisabled(disabled);
		}
	}

	/**
	 * Lê a chave {@code plugins.disabled} e devolve o conjunto de IDs desativados.
	 *
	 * <p>Quando não há valor persistido, o valor é nulo ou em branco, ou não existe
	 * {@link SettingsService}, retorna um conjunto vazio. Os tokens são separados por
	 * vírgula, aparados e filtrados para remover entradas vazias, mantendo a ordem original
	 * em um {@link LinkedHashSet}.</p>
	 *
	 * @return conjunto mutável e ordenado de IDs de plugins desativados, nunca {@code null}
	 */
	Set<String> disabledIds() {
		String raw = settingsService == null ? "" : settingsService.get(SYSTEM_NS, DISABLED_KEY, "");
		if (raw == null || raw.isBlank()) {
			return new LinkedHashSet<>();
		}
		return Arrays.stream(raw.split(","))
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.collect(Collectors.toCollection(LinkedHashSet::new));
	}

	/**
	 * Grava o conjunto informado na chave {@code plugins.disabled} como texto separado por
	 * vírgulas, ignorando a operação quando não há {@link SettingsService}.
	 *
	 * @param disabled conjunto de IDs a persistir
	 */
	private void persistDisabled(Set<String> disabled) {
		if (settingsService == null) {
			return;
		}
		settingsService.set(SYSTEM_NS, DISABLED_KEY, String.join(",", disabled));
	}
}
