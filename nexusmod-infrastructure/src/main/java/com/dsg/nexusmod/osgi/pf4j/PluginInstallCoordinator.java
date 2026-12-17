package com.dsg.nexusmod.osgi.pf4j;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.pf4j.PluginManager;
import org.pf4j.PluginRuntimeException;
import org.pf4j.PluginState;
import org.pf4j.PluginWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.HostEnvironment;
import com.dsg.nexusmod.osgi.PluginInstallErrorCode;
import com.dsg.nexusmod.osgi.PluginInstallOptions;
import com.dsg.nexusmod.osgi.PluginInstallResult;
import com.dsg.nexusmod.osgi.PluginInstallService;
import com.dsg.nexusmod.osgi.PluginInspection;
import com.dsg.nexusmod.osgi.PluginUninstallResult;

import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.describeFailure;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.isSamePath;
import static com.dsg.nexusmod.osgi.pf4j.PluginDescriptorReader.normalizePath;

/**
 * Coordena inspeção, instalação transacional, atualização, rollback e desinstalação de
 * plugins no runtime PF4J, implementando {@link PluginInstallService}.
 *
 * <p><strong>Responsabilidades.</strong> Esta classe é o ponto de entrada para operações que
 * alteram o estado dos plugins: valida o JAR pelo {@link PluginDescriptorReader}, compara a
 * versão instalada, cria backups temporários, remove a versão anterior (parando-a e
 * descarregando suas extensões via {@link Pf4jLifecycleAdapter}), carrega e inicia o novo
 * plugin no {@link PluginManager}, carrega suas extensões e, em caso de falha, executa
 * compensação: desfaz a instalação parcial e restaura a versão anterior quando solicitado e
 * possível. Também realiza a desinstalação completa.</p>
 *
 * <p><strong>Sincronização.</strong> As operações públicas {@link #inspect(Path)},
 * {@link #install(Path, PluginInstallOptions)} e {@link #uninstall(String)} (e, por
 * consequência, {@link #installBundle(String, boolean)}) adquirem o monitor do objeto
 * {@code installLock}, serializando inspeções e manipulações do estado do plugin manager e
 * dos backups internos. O lock é reentrante e de granularidade de instância; o bloqueio do
 * watcher/lote é feito externamente pelo {@code PluginOperationLock} do host.</p>
 *
 * <p><strong>Estado interno.</strong> O mapa {@code installedJars} associa o
 * {@code pluginId} ao {@link InstalledJar} (caminho, hash SHA-256 e caminho do backup
 * temporário), servindo de memória da instalação corrente para evitare instalações
 * redundantes e permitir rollback. Os backups são arquivos temporários criados com
 * {@link Files#createTempFile(String, String, java.nio.file.attribute.FileAttribute...)} e
 * removidos nos fluxos de sucesso (backup da versão antiga) e de limpeza de falha; o backup
 * do JAR instalado é mantido enquanto o plugin estiver instalado para suportar restauração.</p>
 *
 * <p><strong>Validações e resultados.</strong> Falhas previsíveis retornam
 * {@link PluginInstallResult} ou {@link PluginUninstallResult} com
 * {@link PluginInstallErrorCode} e mensagem, sem lançar exceções; exceções propagadas
 * ocorrem apenas nos contratos legados {@link #installBundle(String, boolean)} (via
 * {@link IllegalArgumentException} e {@link IllegalStateException}) e em falhas não
 * previstas dentro da execução interna, sempre capturadas e convertidas no fluxo de
 * {@link #doInstall(Path, PluginInstallOptions)}. O prazo opcional de
 * {@link PluginInstallOptions#timeout()} é verificado entre etapas por
 * {@link #checkDeadline(long, String)}, produzindo {@code TIMEOUT}.</p>
 *
 * <p><strong>Efeitos colaterais.</strong> Instalar e desinstalar alteram o
 * {@link PluginManager}, o estado do {@link Pf4jLifecycleAdapter} (extensões, observers,
 * serviços, eventos), o sistema de arquivos (backups temporários e remoção do JAR antigo
 * quando dentro da pasta de plugins) e podem publicar eventos via lifecycle.</p>
 */
public class PluginInstallCoordinator implements PluginInstallService {

	/** Logger para avisos e erros durante compensação, rollback e desinstalação. */
	private static final Logger log = LoggerFactory.getLogger(PluginInstallCoordinator.class);

	/**
	 * Registro do JAR atualmente instalado e de sua cópia de backup.
	 *
	 * @param path       caminho normalizado do JAR instalado
	 * @param sha256     hash SHA-256 do conteúdo instalado, usado para detectar
	 *                   reinstalações idênticas
	 * @param backupPath caminho do backup temporário, ou {@code null} se não foi possível
	 *                   criá-lo
	 */
	private record InstalledJar(Path path, String sha256, Path backupPath) {
	}

	/**
	 * Snapshot da versão anterior de um plugin capturado antes da substituição, necessário
	 * para restauração em caso de falha.
	 *
	 * @param pluginId   identificador do plugin substituído
	 * @param jarPath    caminho original do JAR (pode ser {@code null})
	 * @param version    versão da versão anterior
	 * @param started    se a versão anterior estava {@code STARTED}
	 * @param backupPath caminho do backup criado, ou {@code null} quando não aplicável
	 */
	private record OldPlugin(String pluginId, Path jarPath, String version, boolean started, Path backupPath) {
	}

	/**
	 * Exceção interna sinalizando que o prazo máximo da operação (baseado em
	 * {@link PluginInstallOptions#timeout()}) foi excedido.
	 *
	 * <p>É capturada em {@link #doInstall(Path, PluginInstallOptions)} e convertida em
	 * {@link PluginInstallErrorCode#TIMEOUT}.</p>
	 */
	private static final class DeadlineExceededException extends RuntimeException {
		/** Identificador de serialização da exceção. */
		private static final long serialVersionUID = 1L;

		/**
		 * Cria a exceção com a mensagem indicada.
		 *
		 * @param message descrição da etapa cujo prazo foi excedido
		 */
		DeadlineExceededException(String message) {
			super(message);
		}
	}

	/**
	 * Exceção interna que carrega o {@link PluginInstallErrorCode} específico de uma etapa
	 * falha (por exemplo, {@code START_FAILED}), preservando a causa original para compor o
	 * resultado de falha.
	 */
	private static final class InstallStepException extends RuntimeException {
		/** Identificador de serialização da exceção. */
		private static final long serialVersionUID = 1L;

		/** Código de erro a ser reportado no resultado da instalação. */
		private final PluginInstallErrorCode code;

		/**
		 * Cria a exceção de etapa com código, mensagem e causa.
		 *
		 * @param code    código de erro da etapa
		 * @param message mensagem descritiva
		 * @param cause   causa original, possivelmente {@code null}
		 */
		InstallStepException(PluginInstallErrorCode code, String message, Throwable cause) {
			super(message, cause);
			this.code = code;
		}
	}

	/** Gerenciador PF4J usado para inspecionar, carregar, iniciar, parar e remover plugins. */
	private final PluginManager pluginManager;

	/** Ambiente do host, usado para restringir a remoção do JAR antigo à pasta de plugins. */
	private final HostEnvironment hostEnvironment;

	/** Leitor de descritor responsável por validar o JAR antes da instalação. */
	private final PluginDescriptorReader descriptorReader;

	/** Adapter de ciclo de vida acionado para descarregar/recarregar extensões e eventos. */
	private final Pf4jLifecycleAdapter lifecycle;

	/** Mapa de JARs instalados por plugin, com hash e backup corrente. */
	private final Map<String, InstalledJar> installedJars = new HashMap<>();

	/** Monitor que serializa inspeções, instalações e desinstalações. */
	private final Object installLock = new Object();

	/**
	 * Cria o coordenador de instalação.
	 *
	 * @param pluginManager    gerenciador PF4J do host
	 * @param hostEnvironment  ambiente do host
	 * @param descriptorReader leitor de descritores para validação de JARs
	 * @param lifecycle        adapter de ciclo de vida para descarga/carga de extensões
	 */
	PluginInstallCoordinator(PluginManager pluginManager, HostEnvironment hostEnvironment,
			PluginDescriptorReader descriptorReader, Pf4jLifecycleAdapter lifecycle) {
		this.pluginManager = pluginManager;
		this.hostEnvironment = hostEnvironment;
		this.descriptorReader = descriptorReader;
		this.lifecycle = lifecycle;
	}

	/**
	 * Inspeciona um JAR sob o lock de instalação, delegando ao
	 * {@link PluginDescriptorReader#inspect(Path)}.
	 *
	 * @param jarPath caminho do JAR
	 * @return a inspeção resultante
	 */
	@Override
	public PluginInspection inspect(Path jarPath) {
		synchronized (installLock) {
			return descriptorReader.inspect(jarPath);
		}
	}

	/**
	 * Instala, atualiza ou garante a execução de um plugin sob o lock de instalação.
	 *
	 * <p>Quando {@code options} é {@code null}, utiliza
	 * {@link PluginInstallOptions#defaults()}. A partir de uma instalação idêntica (mesma
	 * versão, mesmo caminho e mesmo hash SHA-256) apenas garante o estado de execução, sem
	 * recarregar o plugin.</p>
	 *
	 * @param jarPath caminho do JAR
	 * @param options opções de instalação (início, timeout, substituição e rollback); pode ser
	 *                {@code null}
	 * @return resultado tipado da operação, com estado, código de erro e informações de rollback
	 */
	@Override
	public PluginInstallResult install(Path jarPath, PluginInstallOptions options) {
		PluginInstallOptions effective = options == null ? PluginInstallOptions.defaults() : options;
		synchronized (installLock) {
			return doInstall(jarPath, effective);
		}
	}

	/**
	 * Instala um plugin a partir de um caminho textual e lança exceção em caso de falha,
	 * mantendo o contrato legado de retorno do identificador do plugin.
	 *
	 * @param directoryPath caminho do JAR (ou arquivo de plugin)
	 * @param started       indica se o plugin deve ser iniciado após a instalação
	 * @return o identificador do plugin instalado
	 * @throws IllegalArgumentException se o caminho for nulo ou em branco
	 * @throws IllegalStateException    se a instalação falhar, agregando código de erro,
	 *                                  mensagem e causa
	 */
	public String installBundle(String directoryPath, boolean started) {
		if (directoryPath == null || directoryPath.isBlank()) {
			throw new IllegalArgumentException("Caminho do plugin não informado.");
		}
		PluginInstallResult result = install(Path.of(directoryPath),
				PluginInstallOptions.defaults().withStart(started));
		if (!result.success()) {
			throw new IllegalStateException("Falha ao instalar plugin " + directoryPath + " ["
					+ result.errorCode() + "]: " + result.message(), result.cause());
		}
		return result.pluginId();
	}

	/**
	 * Desinstala um plugin sob o lock de instalação, delegando a
	 * {@link #doUninstall(String)}.
	 *
	 * @param pluginId identificador do plugin
	 * @return resultado tipado da desinstalação
	 */
	@Override
	public PluginUninstallResult uninstall(String pluginId) {
		synchronized (installLock) {
			return doUninstall(pluginId);
		}
	}

	/**
	 * Executa o fluxo transacional de instalação/substituição de um plugin. Deve ser chamado
	 * com o monitor {@code installLock} adquirido.
	 *
	 * <p>Etapas:</p>
	 * <ol>
	 *   <li>normaliza o caminho e inspeciona o JAR; se inválido, retorna falha com o código
	 *       da primeira issue e as mensagens combinadas;</li>
	 *   <li>calcula o SHA-256 do JAR; falhas de leitura retornam {@code IO_ERROR};</li>
	 *   <li>verifica plugin já instalado: se mesma versão, mesmo caminho e conteúdo idêntico,
	 *       apenas garante a execução ({@link #ensureRunning}); se houver plugin existente e
	 *       {@code replaceExisting} for falso, retorna {@code PLUGIN_ALREADY_INSTALLED};</li>
	 *   <li>verifica o prazo ({@code TIMEOUT});</li>
	 *   <li>se existir versão anterior, faz backup e a remove com
	 *       {@link #backupAndRemove}; falha aqui retorna {@code UNLOAD_FAILED};</li>
	 *   <li>carrega o plugin ({@code LOAD_FAILED}), valida o ID retornado e o estado do
	 *       wrapper, decide iniciar ou apenas carregar conforme {@code options.start()} e o
	 *       estado desativado ({@code START_FAILED} em falha de início) e carrega extensões
	 *       via {@link Pf4jLifecycleAdapter#loadPluginExtensions};</li>
	 *   <li>em sucesso, registra o JAR instalado ({@link #rememberInstalled}), limpa o
	 *       backup antigo e remove o JAR substituído da pasta de plugins;</li>
	 *   <li>em qualquer falha, executa {@link #cleanupFailedPlugin}, tenta
	 *       {@link #restoreOldPlugin} quando havia versão anterior e
	 *       {@code rollbackOnFailure} está ativo, limpa backups não aproveitados e retorna
	 *       falha com código apropriado e indicador de rollback.</li>
	 * </ol>
	 *
	 * <p>O prazo é verificado por {@link #checkDeadline} em pontos-chave. O resultado de
	 * falha sempre preserva a exceção original como causa.</p>
	 *
	 * @param jarPath caminho do JAR a instalar
	 * @param options opções efetivas de instalação (nunca {@code null})
	 * @return resultado tipado da instalação, sucesso ou falha
	 */
	private PluginInstallResult doInstall(Path jarPath, PluginInstallOptions options) {
		Path normalizedPath = normalizePath(jarPath);
		PluginInspection inspection = descriptorReader.inspect(jarPath);
		if (!inspection.isValid()) {
			return failureFromInspection(normalizedPath, inspection);
		}

		String pluginId = inspection.pluginId();
		String version = inspection.version();
		long deadline = System.nanoTime() + options.timeout().toNanos();

		String newHash;
		try {
			newHash = sha256(normalizedPath);
		} catch (IOException e) {
			return PluginInstallResult.failure(normalizedPath, pluginId, version, null,
					PluginInstallErrorCode.IO_ERROR, "Não foi possível ler o arquivo do plugin: " + e.getMessage(), e);
		}

		PluginWrapper existing = pluginManager.getPlugin(pluginId);
		if (existing != null) {
			boolean sameVersion = Objects.equals(version, existing.getDescriptor().getVersion());
			boolean samePath = isSamePath(existing.getPluginPath(), normalizedPath);
			if (sameVersion && samePath && isSameContent(existing, newHash)) {
				return ensureRunning(existing, options, normalizedPath, version, newHash, deadline);
			}
			if (!options.replaceExisting()) {
				return PluginInstallResult.failure(normalizedPath, pluginId, version,
						existing.getPluginState().name(), PluginInstallErrorCode.PLUGIN_ALREADY_INSTALLED,
						"Plugin '" + pluginId + "' já está instalado (versão "
								+ existing.getDescriptor().getVersion() + ") em " + existing.getPluginPath(), null);
			}
		}

		try {
			checkDeadline(deadline, "iniciar a instalação de " + pluginId);
		} catch (DeadlineExceededException e) {
			return PluginInstallResult.failure(normalizedPath, pluginId, version,
					existing != null ? existing.getPluginState().name() : null,
					PluginInstallErrorCode.TIMEOUT, e.getMessage(), null);
		}

		OldPlugin old = null;
		if (existing != null) {
			try {
				old = backupAndRemove(existing, options.rollbackOnFailure(), normalizedPath);
			} catch (Throwable t) {
				return PluginInstallResult.failure(normalizedPath, pluginId, version,
						existing.getPluginState() != null ? existing.getPluginState().name() : null,
						PluginInstallErrorCode.UNLOAD_FAILED,
						"Não foi possível remover a versão anterior do plugin '" + pluginId + "': " + describeFailure(t),
						t);
			}
		}

		PluginInstallErrorCode failureCode = PluginInstallErrorCode.LOAD_FAILED;
		try {
			checkDeadline(deadline, "carregar o plugin " + pluginId);
			String loadedId = pluginManager.loadPlugin(normalizedPath);
			if (loadedId == null) {
				throw new PluginRuntimeException("PluginManager não retornou o id do plugin carregado.");
			}
			PluginWrapper wrapper = pluginManager.getPlugin(loadedId);
			if (wrapper == null) {
				throw new PluginRuntimeException("Plugin '%s' carregado mas ausente do PluginManager.", loadedId);
			}
			if (wrapper.getPluginState() == PluginState.FAILED) {
				throw new PluginRuntimeException(wrapper.getFailedException(),
						"Falha ao carregar o plugin '%s'.", pluginId);
			}
			if (!pluginId.equals(loadedId)) {
				throw new PluginRuntimeException("Id do plugin carregado ('%s') difere do descritor ('%s').",
						loadedId, pluginId);
			}

			boolean shouldStart = options.start() && !lifecycle.isPluginDisabled(pluginId);
			if (shouldStart) {
				failureCode = PluginInstallErrorCode.START_FAILED;
				checkDeadline(deadline, "iniciar o plugin " + pluginId);
				PluginState state = pluginManager.startPlugin(pluginId);
				PluginWrapper startedWrapper = pluginManager.getPlugin(pluginId);
				if (state != PluginState.STARTED || startedWrapper == null) {
					Throwable failed = startedWrapper != null ? startedWrapper.getFailedException() : null;
					throw new InstallStepException(PluginInstallErrorCode.START_FAILED,
							"Plugin '" + pluginId + "' não iniciou (estado " + state + ")", failed);
				}
				wrapper = startedWrapper;
				lifecycle.loadPluginExtensions(pluginId, wrapper, true);
			} else {
				failureCode = PluginInstallErrorCode.LOAD_FAILED;
				lifecycle.loadPluginExtensions(pluginId, wrapper, false);
			}

			checkDeadline(deadline, "finalizar a instalação do plugin " + pluginId);
			rememberInstalled(pluginId, normalizedPath, newHash);
			cleanupBackup(old);
			deleteReplacedJar(old, normalizedPath);
			return PluginInstallResult.success(pluginId, version, wrapper.getPluginState().name(), normalizedPath);
		} catch (Throwable t) {
			if (t instanceof DeadlineExceededException) {
				failureCode = PluginInstallErrorCode.TIMEOUT;
			} else if (t instanceof InstallStepException step) {
				failureCode = step.code;
			}
			cleanupFailedPlugin(pluginId);
			boolean rollbackAttempted = old != null && options.rollbackOnFailure();
			boolean rollbackSucceeded = false;
			if (rollbackAttempted) {
				rollbackSucceeded = restoreOldPlugin(old);
			}
			if (!(rollbackAttempted && rollbackSucceeded)) {
				cleanupBackup(old);
			}
			String message = describeFailure(t);
			if (rollbackAttempted) {
				message += rollbackSucceeded
						? " (versão anterior restaurada)"
						: " (falha ao restaurar a versão anterior)";
			}
			return PluginInstallResult.failure(normalizedPath, pluginId, version, null, failureCode, message, t)
					.withRollback(rollbackAttempted, rollbackSucceeded);
		}
	}

	/**
	 * Trata o caso em que o JAR informado já corresponde ao plugin instalado (mesma versão,
	 * mesmo caminho e mesmo conteúdo), garantindo que ele esteja em execução quando pedido.
	 *
	 * <p>Se o plugin não deve ser iniciado, está desativado ou já está {@code STARTED},
	 * apenas registra o JAR instalado e retorna sucesso com o estado atual. Caso contrário,
	 * inicia o plugin via {@link PluginManager#startPlugin(String)}, valida o estado
	 * {@code STARTED} e carrega as extensões pelo lifecycle. Falhas de início, timeout ou
	 * outras exceções são convertidas em
	 * {@link PluginInstallResult#failure(Path, String, String, String, PluginInstallErrorCode, String, Throwable)}
	 * com o código {@code START_FAILED} ou {@code TIMEOUT} apropriado.</p>
	 *
	 * @param existing wrapper do plugin já instalado
	 * @param options  opções efetivas da solicitação
	 * @param jarPath  caminho normalizado do JAR
	 * @param version  versão do plugin
	 * @param hash     hash SHA-256 do JAR
	 * @param deadline instante limite em {@link System#nanoTime()}
	 * @return resultado da tentativa de garantizar a execução
	 */
	private PluginInstallResult ensureRunning(PluginWrapper existing, PluginInstallOptions options, Path jarPath,
			String version, String hash, long deadline) {
		String pluginId = existing.getPluginId();
		if (!options.start() || lifecycle.isPluginDisabled(pluginId)
				|| existing.getPluginState() == PluginState.STARTED) {
			rememberInstalled(pluginId, jarPath, hash);
			return PluginInstallResult.success(pluginId, version, existing.getPluginState().name(), jarPath);
		}
		try {
			checkDeadline(deadline, "iniciar o plugin " + pluginId);
			PluginState state = pluginManager.startPlugin(pluginId);
			PluginWrapper wrapper = pluginManager.getPlugin(pluginId);
			if (state != PluginState.STARTED || wrapper == null) {
				Throwable failed = wrapper != null ? wrapper.getFailedException() : null;
				throw new InstallStepException(PluginInstallErrorCode.START_FAILED,
						"Plugin '" + pluginId + "' não iniciou (estado " + state + ")", failed);
			}
			lifecycle.loadPluginExtensions(pluginId, wrapper, true);
			rememberInstalled(pluginId, jarPath, hash);
			return PluginInstallResult.success(pluginId, version, wrapper.getPluginState().name(), jarPath);
		} catch (Throwable t) {
			PluginInstallErrorCode code = t instanceof InstallStepException step
					? step.code
					: t instanceof DeadlineExceededException
							? PluginInstallErrorCode.TIMEOUT
							: PluginInstallErrorCode.START_FAILED;
			return PluginInstallResult.failure(jarPath, pluginId, version,
					existing.getPluginState() != null ? existing.getPluginState().name() : null,
					code, describeFailure(t), t);
		}
	}

	/**
	 * Executa a desinstalação completa de um plugin. Deve ser chamado com o monitor
	 * {@code installLock} adquirido.
	 *
	 * <p>Validações iniciais: ID nulo/branco retorna falha com
	 * {@link PluginInstallErrorCode#NOT_INSTALLED}. Para um plugin carregado, interrompe-o se
	 * estiver {@code STARTED} (falhas de stop são apenas registradas como aviso),
	 * dispara stop/dispose, descarrega extensões com notificação, remove o plugin do
	 * {@link PluginManager} com {@code deletePlugin} e, se necessário, {@code unloadPlugin},
	 * apaga o backup associado e remove a entrada de {@code installedJars}. Para um JAR ainda
	 * não carregado presente na pasta de plugins, apaga o arquivo e o backup associado. Se o
	 * plugin ainda permanecer carregado após essas tentativas, retorna
	 * {@link PluginInstallErrorCode#UNINSTALL_FAILED}. Qualquer exceção inesperada é
	 * registrada em nível de erro e convertida em falha {@code UNINSTALL_FAILED}.</p>
	 *
	 * @param pluginId identificador do plugin a desinstalar
	 * @return resultado da desinstalação, sucesso ou falha tipada
	 */
	private PluginUninstallResult doUninstall(String pluginId) {
		if (pluginId == null || pluginId.isBlank()) {
			return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.NOT_INSTALLED,
					"Id do plugin não informado.", null);
		}
		PluginWrapper existing = pluginManager.getPlugin(pluginId);
		if (existing == null) {
			return uninstallDiscoveredJar(pluginId);
		}
		try {
			if (existing.getPluginState() == PluginState.STARTED) {
				try {
					pluginManager.stopPlugin(pluginId);
				} catch (Throwable e) {
					log.warn("Falha ao parar o plugin {} durante desinstalação", pluginId, e);
				}
				lifecycle.fireStop(pluginId);
			}
			lifecycle.fireDispose(pluginId);
			lifecycle.unloadExtensions(pluginId, true);
			pluginManager.deletePlugin(pluginId);
			if (pluginManager.getPlugin(pluginId) != null) {
				pluginManager.unloadPlugin(pluginId);
			}
			deleteBackup(installedJars.remove(pluginId));
			if (pluginManager.getPlugin(pluginId) != null) {
				return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.UNINSTALL_FAILED,
						"Plugin '" + pluginId + "' continua carregado após a desinstalação.", null);
			}
			return PluginUninstallResult.success(pluginId);
		} catch (Throwable t) {
			log.error("Falha ao desinstalar o plugin {}", pluginId, t);
			return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.UNINSTALL_FAILED,
					describeFailure(t), t);
		}
	}

	/**
	 * Remove um plugin presente na pasta de plugins que ainda não foi carregado
	 * no {@link PluginManager} (por exemplo, um JAR desativado ou aguardando o
	 * watcher).
	 *
	 * @param pluginId identificador do plugin
	 * @return resultado da remoção do JAR, ou {@code NOT_INSTALLED} quando nenhum
	 *         arquivo correspondente existe
	 */
	private PluginUninstallResult uninstallDiscoveredJar(String pluginId) {
		String jar = lifecycle.findJarByPluginId(pluginId);
		if (jar == null) {
			return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.NOT_INSTALLED,
					"Plugin '" + pluginId + "' não está instalado.", null);
		}
		try {
			Files.deleteIfExists(Path.of(jar));
			deleteBackup(installedJars.remove(pluginId));
			return PluginUninstallResult.success(pluginId);
		} catch (IOException e) {
			log.error("Falha ao remover o JAR do plugin {}", pluginId, e);
			return PluginUninstallResult.failure(pluginId, PluginInstallErrorCode.UNINSTALL_FAILED,
					describeFailure(e), e);
		}
	}

	/**
	 * Constrói um resultado de falha a partir de uma inspeção inválida.
	 *
	 * <p>Usa o código da primeira issue como código principal e concatena as mensagens de
	 * todas as issues, separadas por espaço, para compor a mensagem final. Preserva o
	 * {@code pluginId} e a {@code version} identificados na inspeção, quando disponíveis.</p>
	 *
	 * @param jarPath    caminho normalizado do JAR
	 * @param inspection inspeção inválida (deve conter ao menos uma issue)
	 * @return resultado de falha com o código da issue primária
	 */
	private PluginInstallResult failureFromInspection(Path jarPath, PluginInspection inspection) {
		PluginInspection.Issue primary = inspection.issues().get(0);
		String message = inspection.issues().stream()
				.map(PluginInspection.Issue::message)
				.collect(Collectors.joining(" "));
		return PluginInstallResult.failure(jarPath, inspection.pluginId(), inspection.version(), null,
				primary.code(), message, null);
	}

	/**
	 * Captura o estado da versão anterior, cria backup opcional do JAR e remove o plugin
	 * antigo do runtime e do {@link PluginManager}.
	 *
	 * <p>Passos: obtém o backup existente em {@code installedJars} (ou cria um novo quando
	 * {@code backup} é verdadeiro); quando {@code backup} é falso, descarta o backup
	 * anterior. Se o plugin estava {@code STARTED}, interrompe-o e chama
	 * {@link Pf4jLifecycleAdapter#fireStop(String)}; sempre chama
	 * {@link Pf4jLifecycleAdapter#fireDispose(String)} e
	 * {@link Pf4jLifecycleAdapter#unloadExtensions(String, boolean)}. Remove o plugin do
	 * {@link PluginManager} quando o JAR antigo difere do novo caminho, recorrendo a
	 * {@code unloadPlugin} se necessário e lançando {@link IllegalStateException} caso o
	 * gerenciador não consiga descarregá-lo. Ao final remove a entrada de
	 * {@code installedJars} e retorna o snapshot {@link OldPlugin}.</p>
	 *
	 * @param existing plugin atualmente instalado
	 * @param backup   se {@code true}, garante um backup do JAR antigo para possível rollback
	 * @param newPath  caminho normalizado do novo JAR, usado para decidir se o antigo precisa
	 *                 ser removido do gerenciador
	 * @return snapshot da versão anterior, usado em rollback
	 * @throws IOException se a criação do backup falhar
	 */
	private OldPlugin backupAndRemove(PluginWrapper existing, boolean backup, Path newPath) throws IOException {
		String pluginId = existing.getPluginId();
		Path jarPath = existing.getPluginPath();
		String version = existing.getDescriptor().getVersion();
		boolean started = existing.getPluginState() == PluginState.STARTED;
		InstalledJar installed = installedJars.get(pluginId);
		Path backupPath = installed != null ? installed.backupPath() : null;
		if (backup) {
			if (backupPath == null || !Files.exists(backupPath)) {
				backupPath = jarPath != null && Files.exists(jarPath) ? createBackup(jarPath) : null;
			}
		} else {
			deleteBackup(installed);
			backupPath = null;
		}
		if (started) {
			try {
				pluginManager.stopPlugin(pluginId);
			} catch (Throwable e) {
				log.warn("Falha ao parar o plugin {} antes da substituição", pluginId, e);
			}
			lifecycle.fireStop(pluginId);
		}
		lifecycle.fireDispose(pluginId);
		lifecycle.unloadExtensions(pluginId, true);
		boolean deleteFromManager = jarPath != null && !isSamePath(jarPath, newPath);
		if (deleteFromManager) {
			try {
				pluginManager.deletePlugin(pluginId);
			} catch (Throwable e) {
				log.warn("Falha ao remover o plugin {} do PluginManager", pluginId, e);
			}
		}
		if (pluginManager.getPlugin(pluginId) != null) {
			boolean unloaded = pluginManager.unloadPlugin(pluginId);
			if (!unloaded && pluginManager.getPlugin(pluginId) != null) {
				throw new IllegalStateException("PluginManager não conseguiu descarregar o plugin " + pluginId);
			}
		}
		installedJars.remove(pluginId);
		return new OldPlugin(pluginId, jarPath, version, started, backupPath);
	}

	/**
	 * Tenta restaurar a versão anterior de um plugin após uma falha de instalação.
	 *
	 * <p>Se {@code old} for nulo ou não tiver caminho, retorna {@code false}. Caso haja
	 * backup, copia-o de volta para o caminho original, recriando o diretório pai se preciso;
	 * sem backup, exige que o JAR original ainda exista. Em seguida carrega o plugin no
	 * {@link PluginManager} e, conforme {@code old.started}, inicia-o e carrega as extensões
	 * (ou apenas as carrega). Registra o restaurado em {@code installedJars} com o hash do
	 * backup/caminho e mantém um backup válido para rollbacks futuros. Qualquer falha é
	 * registrada em nível de erro e faz o método retornar {@code false}, sem lançar exceção,
	 * pois é chamado no fluxo de compensação.</p>
	 *
	 * @param old snapshot da versão anterior a restaurar
	 * @return {@code true} se a restauração foi concluída; {@code false} caso contrário
	 */
	private boolean restoreOldPlugin(OldPlugin old) {
		if (old == null || old.jarPath == null) {
			return false;
		}
		Path oldPath = normalizePath(old.jarPath);
		try {
			if (old.backupPath != null) {
				if (oldPath.getParent() != null) {
					Files.createDirectories(oldPath.getParent());
				}
				Files.copy(old.backupPath, oldPath, StandardCopyOption.REPLACE_EXISTING);
			} else if (!Files.exists(oldPath)) {
				return false;
			}
			String loadedId = pluginManager.loadPlugin(oldPath);
			if (loadedId == null) {
				return false;
			}
			PluginWrapper wrapper = pluginManager.getPlugin(loadedId);
			if (wrapper == null) {
				return false;
			}
			if (old.started) {
				PluginState state = pluginManager.startPlugin(loadedId);
				wrapper = pluginManager.getPlugin(loadedId);
				if (state != PluginState.STARTED || wrapper == null) {
					return false;
				}
				lifecycle.loadPluginExtensions(loadedId, wrapper, true);
			} else {
				lifecycle.loadPluginExtensions(loadedId, wrapper, false);
			}
			String hash = sha256(old.backupPath != null ? old.backupPath : oldPath);
			Path keepBackup = old.backupPath != null ? old.backupPath : createBackup(oldPath);
			installedJars.put(loadedId, new InstalledJar(oldPath, hash, keepBackup));
			return true;
		} catch (Throwable t) {
			log.error("Falha ao restaurar o plugin {} a partir de {}", old.pluginId, oldPath, t);
			return false;
		}
	}

	/**
	 * Limpa o estado parcialmente instalado de um plugin após falha no fluxo de instalação.
	 *
	 * <p>Se o plugin estiver {@code STARTED}, tenta pará-lo. Quando havia extensões
	 * carregadas, dispara stop/dispose e descarrega extensões com notificação; caso
	 * contrário, apenas descarrega sem notificar. Se o plugin ainda estiver presente no
	 * {@link PluginManager}, tenta {@code unloadPlugin}; falhas em cada etapa são registradas
	 * como aviso, sem interromper o restante. No {@code finally}, remove a entrada de
	 * {@code installedJars} e apaga seu backup temporário.</p>
	 *
	 * @param pluginId identificador do plugin a limpar; {@code null} não faz nada
	 */
	private void cleanupFailedPlugin(String pluginId) {
		if (pluginId == null) {
			return;
		}
		try {
			PluginWrapper wrapper = pluginManager.getPlugin(pluginId);
			boolean hadExtensions = lifecycle.hasLoadedExtensions(pluginId);
			if (wrapper != null && wrapper.getPluginState() == PluginState.STARTED) {
				try {
					pluginManager.stopPlugin(pluginId);
				} catch (Throwable e) {
					log.warn("Falha ao parar o plugin {} durante rollback", pluginId, e);
				}
			}
			if (hadExtensions) {
				lifecycle.fireStop(pluginId);
				lifecycle.fireDispose(pluginId);
				lifecycle.unloadExtensions(pluginId, true);
			} else {
				lifecycle.unloadExtensions(pluginId, false);
			}
			if (wrapper != null && pluginManager.getPlugin(pluginId) != null) {
				try {
					pluginManager.unloadPlugin(pluginId);
				} catch (Throwable e) {
					log.warn("Falha ao descarregar o plugin {} durante rollback", pluginId, e);
				}
			}
		} finally {
			deleteBackup(installedJars.remove(pluginId));
		}
	}

	/**
	 * Remove o arquivo de backup associado a um snapshot da versão anterior, se existir.
	 *
	 * @param old snapshot da versão anterior; pode ser {@code null}
	 */
	private void cleanupBackup(OldPlugin old) {
		if (old == null || old.backupPath == null) {
			return;
		}
		deleteBackupFile(old.backupPath);
	}

	/**
	 * Registra o JAR instalado em {@code installedJars}, criando um backup temporário do
	 * arquivo para suportar rollback futuro.
	 *
	 * <p>Se já existir registro idêntico (mesmo hash e mesmo caminho), evita criar um novo
	 * backup. Caso contrário, cria o backup e, ao substituir o registro, apaga o backup
	 * anterior. Se a criação do backup falhar por I/O, registra aviso e armazena o registro
	 * sem backup ({@code null}), garantindo que a instalação não falhe apenas por isso.</p>
	 *
	 * @param pluginId identificador do plugin
	 * @param jarPath  caminho normalizado do JAR instalado
	 * @param hash     hash SHA-256 do JAR
	 */
	private void rememberInstalled(String pluginId, Path jarPath, String hash) {
		InstalledJar current = installedJars.get(pluginId);
		if (current != null && hash.equals(current.sha256()) && isSamePath(current.path(), jarPath)) {
			return;
		}
		try {
			Path backup = createBackup(jarPath);
			InstalledJar previous = installedJars.put(pluginId, new InstalledJar(jarPath, hash, backup));
			deleteBackup(previous);
		} catch (IOException e) {
			log.warn("Não foi possível criar backup do plugin instalado {}", pluginId, e);
			installedJars.put(pluginId, new InstalledJar(jarPath, hash, null));
		}
	}

	/**
	 * Cria um arquivo temporário no sistema e copia para ele o JAR informado.
	 *
	 * @param jarPath caminho do JAR a copiar
	 * @return caminho do arquivo de backup temporário
	 * @throws IOException se a criação do temporário ou a cópia falhar
	 */
	private static Path createBackup(Path jarPath) throws IOException {
		Path backup = Files.createTempFile("nexusmod-plugin-backup-", ".jar");
		Files.copy(jarPath, backup, StandardCopyOption.REPLACE_EXISTING);
		return backup;
	}

	/**
	 * Apaga o backup temporário de um registro instalado, quando presente.
	 *
	 * @param installed registro instalado; pode ser {@code null}
	 */
	private void deleteBackup(InstalledJar installed) {
		if (installed != null && installed.backupPath() != null) {
			deleteBackupFile(installed.backupPath());
		}
	}

	/**
	 * Exclui um arquivo de backup ignorando ausências e registrando falhas de I/O em nível
	 * {@code DEBUG}.
	 *
	 * @param backupPath caminho do arquivo de backup
	 */
	private void deleteBackupFile(Path backupPath) {
		try {
			Files.deleteIfExists(backupPath);
		} catch (IOException e) {
			log.debug("Não foi possível remover o backup temporário {}", backupPath, e);
		}
	}

	/**
	 * Remove o JAR da versão anterior após uma substituição bem-sucedida.
	 *
	 * <p>Nada é feito se não houver versão anterior, se o caminho antigo coincidir com o novo
	 * ou se o JAR antigo não estiver dentro da pasta de plugins do host (proteção contra
	 * remoção de arquivos fora da área gerenciada). Falhas de exclusão são registradas como
	 * aviso.</p>
	 *
	 * @param old     snapshot da versão anterior; pode ser {@code null}
	 * @param newPath caminho normalizado do novo JAR
	 */
	private void deleteReplacedJar(OldPlugin old, Path newPath) {
		if (old == null || old.jarPath == null) {
			return;
		}
		Path oldPath = normalizePath(old.jarPath);
		if (oldPath.equals(newPath)) {
			return;
		}
		if (!oldPath.startsWith(hostEnvironment.getPluginsDir())) {
			return;
		}
		try {
			Files.deleteIfExists(oldPath);
		} catch (IOException e) {
			log.warn("Não foi possível remover o jar da versão anterior {}", oldPath, e);
		}
	}

	/**
	 * Verifica se o prazo da operação foi excedido e lança {@link DeadlineExceededException}
	 * com a ação informada quando {@code System.nanoTime()} ultrapassar o limite.
	 *
	 * @param deadlineNanos instante limite em nanossegundos
	 * @param action        descrição da etapa que estava prestes a ser executada
	 * @throws DeadlineExceededException se o prazo tiver sido excedido
	 */
	private void checkDeadline(long deadlineNanos, String action) {
		if (System.nanoTime() > deadlineNanos) {
			throw new DeadlineExceededException("Tempo limite excedido ao " + action + ".");
		}
	}

	/**
	 * Determina se o conteúdo do JAR informado é idêntico ao conteúdo do plugin atualmente
	 * instalado, comparando hashes SHA-256.
	 *
	 * <p>Se houver registro em {@code installedJars}, compara com o hash armazenado; caso
	 * contrário, calcula o hash do arquivo do wrapper quando ele existir em disco. Falhas de
	 * leitura ou ausência do arquivo resultam em {@code false}.</p>
	 *
	 * @param existing wrapper do plugin instalado
	 * @param newHash  hash SHA-256 do JAR candidato
	 * @return {@code true} se os conteúdos forem iguais; {@code false} caso contrário
	 */
	private boolean isSameContent(PluginWrapper existing, String newHash) {
		InstalledJar installed = installedJars.get(existing.getPluginId());
		if (installed != null) {
			return newHash.equals(installed.sha256());
		}
		Path path = existing.getPluginPath();
		if (path == null || !Files.exists(path)) {
			return false;
		}
		try {
			return newHash.equals(sha256(normalizePath(path)));
		} catch (IOException e) {
			return false;
		}
	}

	/**
	 * Calcula o hash SHA-256 do arquivo informado, lendo em blocos de 8 KiB.
	 *
	 * @param path caminho do arquivo
	 * @return hash hexadecimal em minúsculas (64 caracteres)
	 * @throws IOException              se o arquivo não puder ser aberto ou lido
	 * @throws IllegalStateException    se o algoritmo SHA-256 não estiver disponível na JVM
	 */
	private static String sha256(Path path) throws IOException {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			try (InputStream in = Files.newInputStream(path)) {
				byte[] buffer = new byte[8192];
				int read;
				while ((read = in.read(buffer)) > 0) {
					digest.update(buffer, 0, read);
				}
			}
			return HexFormat.of().formatHex(digest.digest());
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 não disponível", e);
		}
	}
}
