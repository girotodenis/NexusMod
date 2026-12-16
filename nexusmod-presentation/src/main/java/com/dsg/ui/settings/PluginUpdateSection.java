package com.dsg.ui.settings;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.TaskNotificationType;
import com.dsg.nexusmod.updates.DownloadProgress;
import com.dsg.nexusmod.updates.PluginUpdateException;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.ui.AppController;

/**
 * Contexto compartilhado de atualização e instalação de plugins usado pelas
 * seções da tela de configurações.
 *
 * <p>Atua como uma camada de apresentação/{@code use-case} leve entre a UI
 * ({@link CatalogSettingsSection}, {@link PluginsSettingsSection} e
 * {@link GlobalSettingsController}) e o {@code PluginUpdateService}, oferecendo:</p>
 * <ul>
 *   <li>registro/remoção idempotente de um listener de
 *       {@link PluginUpdateStatus} que agenda a atualização da UI na EDT;</li>
 *   <li>trava atômica do estado global das operações
 *       ({@link #checkingUpdates}, {@link #updatingPluginId},
 *       {@link #installingPluginId} e {@link #rollbackingPluginId}) para evitar
 *       operações concorrentes;</li>
 *   <li>notificações padronizadas na shell ({@link #notifyInfo} e variantes) e
 *       diálogos de erro;</li>
 *   <li>utilidades puras para desembrulhar/formatação de erros, progresso de
 *       download e resolução da versão instalada;</li>
 *   <li>disparo de verificação de catálogo e a notificação única de novas
 *       versões via {@link PluginUpdateNotificationTracker}.</li>
 * </ul>
 *
 * <p>Os métodos desta classe não bloqueiam a EDT: operações assíncronas são
 * delegadas ao {@link PluginUpdateService} e notificações/refresh são sempre
 * despachados com {@link SwingUtilities#invokeLater}. O serviço de atualização
 * pode ser {@code null}, caso em que os recursos dependentes ficam
 * desabilitados com segurança.</p>
 */
public class PluginUpdateSection {

	/** Logger para falhas não fatais de listener, leitura e formatação. */
	private static final Logger log = LoggerFactory.getLogger(PluginUpdateSection.class);

	/** Shell principal usada para notificações, diálogos e frame pai. */
	private final AppController root;
	/** Caso de uso de gerenciamento de plugins (listar, instalar/remover bundles). */
	private final PluginManagementUseCase osgiService;
	/** Serviço de configurações repassado ao rastreador de notificações. */
	private final SettingsService settingsService;
	/** Serviço de atualização de plugins; pode ser {@code null}. */
	private final PluginUpdateService pluginUpdateService;
	/** Rastreador que evita notificar a mesma versão mais de uma vez. */
	private final PluginUpdateNotificationTracker notificationTracker;
	/** Listener enviado ao serviço; encaminha status para a EDT com refresh. */
	private Consumer<PluginUpdateStatus> updateStatusListener;
	/** Callback da tela chamado na EDT quando o status muda. */
	private Runnable onStatusChanged = () -> {
	};
	/** Indica se o listener já foi registrado no serviço de atualização. */
	private boolean updateListenerRegistered;

	/** Trava atômica que indica verificação de atualizações em andamento. */
	final AtomicBoolean checkingUpdates = new AtomicBoolean(false);
	/** Identificador do plugin com atualização em andamento, ou {@code null}. */
	final AtomicReference<String> updatingPluginId = new AtomicReference<>();
	/** Identificador do plugin com instalação em andamento, ou {@code null}. */
	final AtomicReference<String> installingPluginId = new AtomicReference<>();
	/** Identificador do plugin com rollback em andamento, ou {@code null}. */
	final AtomicReference<String> rollbackingPluginId = new AtomicReference<>();

	/**
	 * Cria o contexto de atualização e prepara o listener de status.
	 *
	 * <p>O listener criado aqui deve rodar na EDT (o serviço notifica via
	 * {@code invokeLater}); ele é registrado apenas por
	 * {@link #attachUpdateListener()}, quando a tela está visível. A cada status
	 * recebido e enquanto o listener estiver ativo, tenta emitir a notificação
	 * única de atualização e invoca o callback {@code onStatusChanged}.</p>
	 *
	 * @param root shell principal; pode ser {@code null}
	 * @param osgiService caso de uso de gerenciamento de plugins
	 * @param settingsService serviço de configurações; pode ser {@code null}
	 * @param pluginUpdateService serviço de atualização; pode ser {@code null}
	 */
	PluginUpdateSection(AppController root, PluginManagementUseCase osgiService, SettingsService settingsService,
			PluginUpdateService pluginUpdateService) {
		this.root = root;
		this.osgiService = osgiService;
		this.settingsService = settingsService;
		this.pluginUpdateService = pluginUpdateService;
		this.notificationTracker = new PluginUpdateNotificationTracker(settingsService);
		this.updateStatusListener = status -> {
			try {
				SwingUtilities.invokeLater(() -> {
					try {
						if (!updateListenerRegistered) {
							return;
						}
						notifyAvailableUpdate(status);
						onStatusChanged.run();
					} catch (RuntimeException ex) {
						log.warn("Erro ao atualizar a lista de plugins após notificação", ex);
					}
				});
			} catch (RuntimeException ex) {
				log.warn("Erro ao agendar atualização da lista de plugins", ex);
			}
		};
	}

	/**
	 * Define o callback de atualização da tela, chamado na EDT quando o status muda.
	 *
	 * @param onStatusChanged callback desejado; {@code null} aplica um no-op
	 */
	void setOnStatusChanged(Runnable onStatusChanged) {
		this.onStatusChanged = onStatusChanged != null ? onStatusChanged : () -> {
		};
	}

	/**
	 * Devolve o serviço de atualização bruto.
	 *
	 * @return serviço configurado ou {@code null}
	 */
	PluginUpdateService service() {
		return pluginUpdateService;
	}

	/**
	 * Indica se existe um serviço de atualização disponível.
	 *
	 * @return {@code true} quando {@code pluginUpdateService != null}
	 */
	boolean hasService() {
		return pluginUpdateService != null;
	}

	/**
	 * Devolve o caso de uso de gerenciamento de plugins.
	 *
	 * @return caso de uso compartilhado (normalmente não nulo)
	 */
	PluginManagementUseCase osgiService() {
		return osgiService;
	}

	/**
	 * Devolve o serviço de configurações compartilhado.
	 *
	 * @return serviço de configurações, possivelmente {@code null}
	 */
	SettingsService settingsService() {
		return settingsService;
	}

	/**
	 * Devolve a shell principal associada às seções.
	 *
	 * @return controller principal, possivelmente {@code null}
	 */
	AppController root() {
		return root;
	}

	/**
	 * Ativa o contexto quando a tela é inicializada: registra o listener e
	 * solicita uma verificação não forçada do catálogo.
	 */
	void activate() {
		attachUpdateListener();
		requestCatalogCheck();
	}

	/**
	 * Registra o listener de status no serviço, de forma idempotente.
	 *
	 * <p>Falhas são registradas em log e não interrompem a abertura da tela.</p>
	 */
	void attachUpdateListener() {
		if (pluginUpdateService == null || updateListenerRegistered) {
			return;
		}
		try {
			pluginUpdateService.addListener(updateStatusListener);
			updateListenerRegistered = true;
		} catch (RuntimeException ex) {
			log.warn("Não foi possível registrar o listener de atualizações de plugins", ex);
		}
	}

	/**
	 * Desativa o contexto quando a tela é ocultada, removendo o listener.
	 */
	void deactivate() {
		detachUpdateListener();
	}

	/**
	 * Remove o listener de status do serviço, se estiver registrado.
	 *
	 * <p>Marca o listener como não registrado no bloco {@code finally}, mesmo se
	 * a remoção lançar exceção.</p>
	 */
	private void detachUpdateListener() {
		if (pluginUpdateService == null || !updateListenerRegistered) {
			return;
		}
		try {
			pluginUpdateService.removeListener(updateStatusListener);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível remover o listener de atualizações de plugins", ex);
		} finally {
			updateListenerRegistered = false;
		}
	}

	/**
	 * Informa se o listener de status está registrado.
	 *
	 * @return {@code true} após registro bem-sucedido e antes de remoção
	 */
	boolean isUpdateListenerRegistered() {
		return updateListenerRegistered;
	}

	/**
	 * Solicita ao serviço uma verificação de atualizações não forçada.
	 *
	 * <p>Equivale a checar o catálogo respeitando cache HTTP; exceções síncronas
	 * são apenas registradas.</p>
	 */
	void requestCatalogCheck() {
		if (pluginUpdateService == null) {
			return;
		}
		try {
			pluginUpdateService.checkForUpdates(false);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível solicitar a atualização do catálogo de plugins", ex);
		}
	}

	/**
	 * Indica se existe alguma operação de atualização, instalação, rollback ou
	 * verificação em andamento.
	 *
	 * @return {@code true} quando alguma das travas atômicas está ocupada
	 */
	boolean anyOperationInProgress() {
		return checkingUpdates.get() || updatingPluginId.get() != null || installingPluginId.get() != null
				|| rollbackingPluginId.get() != null;
	}

	/**
	 * Atualiza uma barra de progresso Swing com base no progresso de download.
	 *
	 * <p>Deve ser invocado na EDT. Valores fora de {@code [0, 100]} ou NaN são
	 * normalizados; o modo indeterminado é desligado e o percentual é exibido
	 * como texto. {@code progress} nulo não altera a barra.</p>
	 *
	 * @param progressBar barra a atualizar
	 * @param progress progresso recebido do serviço, ou {@code null}
	 */
	void applyProgress(JProgressBar progressBar, DownloadProgress progress) {
		if (progress == null) {
			return;
		}
		double percent = progress.percent();
		if (Double.isNaN(percent) || percent < 0) {
			percent = 0;
		}
		if (percent > 100) {
			percent = 100;
		}
		int value = (int) Math.round(percent);
		progressBar.setIndeterminate(false);
		progressBar.setValue(value);
		progressBar.setString(value + "%");
	}

	/**
	 * Consulta o status de atualização de um plugin de forma tolerante.
	 *
	 * @param pluginId identificador do plugin
	 * @return status corrente, ou {@code null} se não houver serviço/id ou em
	 *         caso de {@link RuntimeException}
	 */
	PluginUpdateStatus readStatus(String pluginId) {
		if (pluginUpdateService == null || pluginId == null) {
			return null;
		}
		try {
			return pluginUpdateService.statusOf(pluginId);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível ler o status de atualização do plugin {}", pluginId, ex);
			return null;
		}
	}

	/**
	 * Exibe uma notificação informativa na shell.
	 *
	 * @param message texto da notificação
	 */
	void notifyInfo(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.INFO);
		}
	}

	/**
	 * Exibe uma notificação de sucesso na shell.
	 *
	 * @param message texto da notificação
	 */
	void notifySuccess(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.SUCCESS);
		}
	}

	/**
	 * Exibe uma notificação de alerta na shell.
	 *
	 * @param message texto da notificação
	 */
	void notifyWarning(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.WARN);
		}
	}

	/**
	 * Exibe uma notificação de erro na shell.
	 *
	 * @param message texto da notificação
	 */
	void notifyError(String message) {
		if (root != null) {
			root.addNotification(message, TaskNotificationType.ERROR);
		}
	}

	/**
	 * Emite, uma única vez por versão, o aviso de atualização disponível.
	 *
	 * <p>Ignora status sem atualização ou versões em branco. Consulta
	 * {@link PluginUpdateNotificationTracker#shouldNotify}; quando deve avisar,
	 * marca a versão como notificada e publica notificação informativa.</p>
	 *
	 * @param status status do plugin a avaliar; pode ser {@code null}
	 */
	private void notifyAvailableUpdate(PluginUpdateStatus status) {
		if (status == null || !status.updateAvailable()) {
			return;
		}
		String pluginId = status.pluginId();
		String latestVersion = status.latestVersion();
		if (pluginId == null || pluginId.isBlank() || latestVersion == null || latestVersion.isBlank()) {
			return;
		}
		String version = latestVersion.trim();
		try {
			if (!notificationTracker.shouldNotify(pluginId, version)) {
				return;
			}
		} catch (RuntimeException ex) {
			log.warn("Não foi possível verificar a notificação da versão {} do plugin {}", version, pluginId, ex);
			return;
		}
		notificationTracker.markNotified(pluginId, version);
		notifyInfo("Nova versão " + version + " do plugin " + pluginId + " disponível");
	}

	/**
	 * Devolve o {@link JFrame} principal usado como pai de diálogos.
	 *
	 * @return frame da shell ou {@code null} quando indisponível
	 */
	JFrame parentFrame() {
		return root == null ? null : root.getFrame();
	}

	/**
	 * Exibe um diálogo modal de erro.
	 *
	 * <p>Deve ser chamado na EDT do Swing.</p>
	 *
	 * @param title título da janela do diálogo
	 * @param message mensagem de erro
	 */
	void showErrorDialog(String title, String message) {
		JOptionPane.showMessageDialog(parentFrame(), message, title, JOptionPane.ERROR_MESSAGE);
	}

	/**
	 * Desembrulha exceções de conclusão assíncrona até a causa real.
	 *
	 * <p>Percorre causas enquanto forem {@link CompletionException} ou
	 * {@link ExecutionException} com causa distinta de si.</p>
	 *
	 * @param error exceção original, possivelmente nula
	 * @return a causa mais interna encontrada (ou a própria entrada)
	 */
	static Throwable unwrap(Throwable error) {
		Throwable current = error;
		while ((current instanceof CompletionException || current instanceof ExecutionException)
				&& current.getCause() != null && current.getCause() != current) {
			current = current.getCause();
		}
		return current;
	}

	/**
	 * Produz uma mensagem legível para uma falha de atualização/instalação.
	 *
	 * <p>Desembrulha a exceção e, para {@link PluginUpdateException}, usa a
	 * mensagem e/ou o nome do código de erro; para as demais, usa
	 * {@code getMessage()} ou {@code toString()}.</p>
	 *
	 * @param error exceção a formatar, possivelmente nula
	 * @return mensagem legível em português ou {@code "Erro desconhecido"}
	 */
	static String formatErrorMessage(Throwable error) {
		Throwable cause = unwrap(error);
		if (cause == null) {
			return "Erro desconhecido";
		}
		String message = cause.getMessage();
		if (cause instanceof PluginUpdateException updateException) {
			String code = updateException.getErrorCode() == null ? null : updateException.getErrorCode().name();
			if (message == null || message.isBlank()) {
				message = code == null ? "Erro ao atualizar plugin" : code;
			} else if (code != null && !message.contains(code)) {
				message = message + " (" + code + ")";
			}
			return message;
		}
		if (message == null || message.isBlank()) {
			return cause.toString();
		}
		return message;
	}

	/**
	 * Resolve o texto da versão instalada após uma operação.
	 *
	 * @param pluginId identificador do plugin
	 * @param fallback versão conhecida usada quando o status não está disponível
	 * @return versão instalada reportada pelo status; senão {@code fallback}
	 *         normalizado ou {@code "versão atual"}
	 */
	String resolveInstalledVersion(String pluginId, String fallback) {
		PluginUpdateStatus current = readStatus(pluginId);
		if (current != null && current.installedVersion() != null && !current.installedVersion().isBlank()) {
			return current.installedVersion();
		}
		return fallback == null || fallback.isBlank() || "—".equals(fallback) ? "versão atual" : fallback;
	}
}
