package com.dsg.ui.settings;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.events.LoadMenuRequested;
import com.dsg.nexusmod.osgi.Plugin;
import com.dsg.nexusmod.osgi.PluginState;
import com.dsg.nexusmod.updates.PluginRelease;
import com.dsg.nexusmod.updates.PluginUpdateStatus;
import com.dsg.ui.AppController;
import com.dsg.ui.icons.AppLogo;

/**
 * Painel da seção <b>Plugins</b> das configurações globais: uma única lista
 * com os plugins instalados no topo (marcados como instalados) e, abaixo,
 * os plugins disponíveis no catálogo.
 *
 * <p>Lista os plugins conhecidos pelo {@link com.dsg.nexusmod.application.PluginManagementUseCase} (via
 * {@link PluginUpdateSection}) e oferece ações por linha: instalar a partir de
 * um arquivo {@code .jar} local, ativar/desativar
 * ({@code PluginState.STARTED}), remover do disco, atualizar para a nova versão
 * disponível e voltar (rollback) para versões anteriores. Também mostra a
 * uma badge de nova versão e mensagens de erro de atualização
 * derivadas de {@link com.dsg.nexusmod.updates.PluginUpdateStatus}.</p>
 *
 * <p>A renderização e todos os handlers rodam na EDT do Swing. Operações de
 * atualização e rollback são assíncronas: o serviço devolve
 * {@link CompletableFuture}s, o progresso chega por callback e o término é
 * agendado na EDT com {@link SwingUtilities#invokeLater}, atualizando diálogos
 * modais de progresso, notificações e o callback {@code refreshAll}. Travas
 * atômicas em {@link PluginUpdateSection} impedem operações concorrentes no
 * mesmo instante.</p>
 *
 * <p>Alterações de ativação/remoção disparam {@link LoadMenuRequested} na shell
 * e removem o menu do plugin via {@code root.removeMenuByPlugin(id)}, mantendo a
 * navegação coerente com os plugins carregados.</p>
 */
public class PluginsSettingsSection extends JPanel {

	/** Identificador de versão para serialização Swing. */
	private static final long serialVersionUID = 1L;
	/** Logger para falhas não fatais de instalação e abertura de página. */
	private static final Logger log = LoggerFactory.getLogger(PluginsSettingsSection.class);

	/** Shell principal usada para remover menus e disparar recarga de menu. */
	private final AppController root;
	/** Contexto compartilhado de atualização, estado de operações e notificações. */
	private final PluginUpdateSection updates;
	/** Callback para recarregar toda a tela de configurações após ações. */
	private final Runnable refreshAll;
	/** Container vertical com uma linha {@link PluginRow} por plugin. */
	private final JPanel listPanel;
	/** Campo de edição da URL do catálogo; {@code null} se não houver serviço. */
	private JTextField catalogUrlField;
	/** Botão de verificação manual de atualizações; {@code null} sem serviço. */
	private JButton checkUpdatesButton;

	/**
	 * Cria a seção de plugins na EDT.
	 *
	 * @param root shell principal; pode ser {@code null}, caso em que não há
	 *        remoção de menu nem disparo de recarga
	 * @param updates contexto compartilhado de atualização/instalação
	 * @param refreshAll callback acionado após qualquer operação; {@code null}
	 *        equivale a um callback vazio
	 */
	public PluginsSettingsSection(AppController root, PluginUpdateSection updates, Runnable refreshAll) {
		this.root = root;
		this.updates = updates;
		this.refreshAll = refreshAll != null ? refreshAll : () -> {
		};
		setLayout(new BorderLayout());

		JPanel top = new JPanel(new BorderLayout(0, 6));
		if (updates.hasService()) {
			JPanel catalogRow = new JPanel(new BorderLayout(6, 0));
			catalogRow.add(new JLabel("URL do catálogo:"), BorderLayout.WEST);
			catalogUrlField = new JTextField(currentCatalogUrl());
			catalogRow.add(catalogUrlField, BorderLayout.CENTER);
			JPanel catalogButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
			JButton saveUrlButton = new JButton("Salvar URL");
			saveUrlButton.addActionListener(e -> saveCatalogUrl(catalogUrlField.getText()));
			JButton restoreDefaultButton = new JButton("Restaurar padrão");
			restoreDefaultButton.addActionListener(e -> restoreDefaultCatalogUrl());
			catalogButtons.add(saveUrlButton);
			catalogButtons.add(restoreDefaultButton);
			catalogRow.add(catalogButtons, BorderLayout.EAST);
			top.add(catalogRow, BorderLayout.NORTH);
		}

		JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
		JButton installButton = new JButton("Instalar plugin...");
		installButton.addActionListener(e -> installPlugin());
		JButton refreshButton = new JButton("Atualizar");
		refreshButton.addActionListener(e -> refreshAll.run());
		actions.add(installButton);
		actions.add(refreshButton);
		if (updates.hasService()) {
			checkUpdatesButton = new JButton("Verificar atualizações");
			checkUpdatesButton.addActionListener(e -> checkForUpdates());
			actions.add(checkUpdatesButton);
		}
		top.add(actions, BorderLayout.CENTER);
		add(top, BorderLayout.NORTH);

		listPanel = new SettingsListPanel();
		JScrollPane scroll = new JScrollPane(listPanel);
		scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		add(scroll, BorderLayout.CENTER);
	}

	/**
	 * Pede ao usuário um arquivo {@code .jar} e copia-o para a pasta de plugins.
	 *
	 * <p>Usa {@link JFileChooser} filtrado por extensão JAR; em seguida chama
	 * {@code PluginManagementUseCase.copyInstallBundle(String)} e notifica que a
	 * instalação ocorrerá automaticamente pelo watcher. Exceções são registradas
	 * e exibidas em um diálogo de erro na EDT.</p>
	 */
	private void installPlugin() {
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Selecione um plugin (.jar)");
		chooser.setFileFilter(new FileNameExtensionFilter("Arquivos JAR (*.jar)", "jar"));
		if (chooser.showOpenDialog(updates.parentFrame()) == JFileChooser.APPROVE_OPTION) {
			File selected = chooser.getSelectedFile();
			try {
				updates.osgiService().copyInstallBundle(selected.getCanonicalPath());
				updates.notifyInfo("Plugin copiado. A instalação ocorrerá automaticamente.");
			} catch (Exception e2) {
				log.error("Erro ao instalar o plugin selecionado", e2);
				JOptionPane.showMessageDialog(updates.parentFrame(),
						"Erro ao instalar o plugin: " + e2.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
			}
		}
	}

	/**
	 * Reconstrói a lista única de plugins na EDT.
	 *
	 * <p>Os plugins instalados aparecem primeiro, marcados como instalados; na
	 * sequência vêm os plugins disponíveis apenas no catálogo. Um plugin
	 * instalado manualmente que também exista no catálogo aparece uma única vez,
	 * como instalado.</p>
	 */
	public void refresh() {
		listPanel.removeAll();
		Set<String> installedIds = new HashSet<>();
		List<Plugin> installed = new ArrayList<>();
		List<Plugin> plugins = updates.osgiService().availablePlugins();
		if (plugins != null) {
			for (Plugin plugin : plugins) {
				if (plugin == null) {
					continue;
				}
				installed.add(plugin);
				if (plugin.getPluginId() != null) {
					installedIds.add(plugin.getPluginId());
				}
			}
		}
		installed.sort(Comparator.comparing(plugin -> plugin.getPluginId() == null ? "" : plugin.getPluginId()));

		List<PluginUpdateStatus> catalogItems = new ArrayList<>();
		if (updates.hasService()) {
			try {
				Map<String, PluginUpdateStatus> statuses = updates.service().statuses();
				if (statuses != null) {
					for (PluginUpdateStatus status : statuses.values()) {
						if (status != null && status.release() != null
								&& !installedIds.contains(status.pluginId())) {
							catalogItems.add(status);
						}
					}
				}
			} catch (RuntimeException ex) {
				log.warn("Não foi possível listar os plugins disponíveis no catálogo", ex);
			}
			catalogItems.sort(Comparator.comparing(PluginUpdateStatus::pluginId,
					Comparator.nullsLast(String::compareTo)));
		}

		for (Plugin plugin : installed) {
			listPanel.add(new PluginRow(plugin));
		}
		for (PluginUpdateStatus status : catalogItems) {
			listPanel.add(new CatalogRow(status.release()));
		}
		listPanel.revalidate();
		listPanel.repaint();
	}

	/**
	 * Ressincroniza o campo de URL com o valor atual do serviço.
	 *
	 * <p>Deve ser chamado na EDT; é usado após salvar/rejeitar a URL para
	 * descartar texto digitado que não foi persistido.</p>
	 */
	void syncCatalogUrlField() {
		if (catalogUrlField != null && updates.hasService()) {
			catalogUrlField.setText(currentCatalogUrl());
		}
	}

	/**
	 * Lê a URL do catálogo do serviço de atualização.
	 *
	 * @return URL configurada, string vazia quando não definida ou nula, ou
	 *         string vazia quando a leitura lança {@link RuntimeException}
	 */
	private String currentCatalogUrl() {
		if (!updates.hasService()) {
			return "";
		}
		try {
			String url = updates.service().getCatalogUrl();
			return url == null ? "" : url;
		} catch (RuntimeException ex) {
			log.warn("Não foi possível ler a URL do catálogo", ex);
			return "";
		}
	}

	/**
	 * Persiste a URL do catálogo fora da EDT e reporta o resultado.
	 *
	 * <p>A gravação é feita por um {@link SwingWorker} porque pode acionar
	 * validação e verificação do catálogo. No término ({@code done}, executado na
	 * EDT), restaura o campo, exibe diálogo de erro em caso de
	 * {@link IllegalArgumentException} ou outras exceções e, em caso de sucesso,
	 * notifica e invoca {@code refreshAll}.</p>
	 *
	 * @param url URL digitada pelo usuário
	 */
	private void saveCatalogUrl(String url) {
		if (!updates.hasService()) {
			return;
		}
		SwingWorker<Void, Void> worker = new SwingWorker<>() {
			/**
			 * Executa a persistência da URL na thread de trabalho do
			 * {@link SwingWorker}.
			 *
			 * @return {@code null} sempre; exceções propagam pelo {@code get()}
			 *         em {@code done()}
			 */
			@Override
			protected Void doInBackground() {
				updates.service().setCatalogUrl(url);
				return null;
			}

			/**
			 * Conclui o salvamento na EDT, tratando interrupção, validação inválida
			 * e erros inesperados, ou notificando sucesso e atualizando a tela.
			 */
			@Override
			protected void done() {
				try {
					get();
				} catch (InterruptedException ex) {
					Thread.currentThread().interrupt();
					syncCatalogUrlField();
					updates.notifyError("Salvamento da URL do catálogo interrompido.");
					return;
				} catch (ExecutionException ex) {
					syncCatalogUrlField();
					Throwable cause = PluginUpdateSection.unwrap(ex);
					if (cause instanceof IllegalArgumentException) {
						String message = cause.getMessage();
						updates.showErrorDialog("URL do catálogo inválida",
								message == null || message.isBlank() ? "Informe uma URL HTTPS válida." : message);
					} else {
						updates.showErrorDialog("Erro ao salvar URL do catálogo",
								PluginUpdateSection.formatErrorMessage(cause));
					}
					return;
				}
				syncCatalogUrlField();
				updates.notifySuccess("URL do catálogo salva. Verificando atualizações...");
				refreshAll.run();
			}
		};
		worker.execute();
	}

	/**
	 * Obtém a URL padrão do catálogo e delega o salvamento a
	 * {@link #saveCatalogUrl(String)}.
	 *
	 * <p>Se a consulta ao padrão falhar, exibe um diálogo de erro na EDT e não
	 * altera a configuração.</p>
	 */
	private void restoreDefaultCatalogUrl() {
		if (!updates.hasService()) {
			return;
		}
		String defaultUrl;
		try {
			defaultUrl = updates.service().defaultCatalogUrl();
		} catch (RuntimeException ex) {
			updates.showErrorDialog("Erro ao restaurar URL padrão",
					PluginUpdateSection.formatErrorMessage(ex));
			return;
		}
		saveCatalogUrl(defaultUrl);
	}

	/**
	 * Dispara uma verificação manual (forçada) de atualizações do catálogo.
	 *
	 * <p>Usa {@code updates.checkingUpdates} como trava atômica para evitar
	 * verificações simultâneas, desabilita o botão, delega ao serviço e agenda
	 * {@link #finishCheck(Throwable)} na EDT quando o {@link CompletableFuture}
	 * termina. Exceções síncronas e retorno nulo do serviço são tratados como
	 * término imediato.</p>
	 */
	private void checkForUpdates() {
		if (!updates.hasService() || !updates.checkingUpdates.compareAndSet(false, true)) {
			return;
		}
		setCheckButtonState(true);
		refreshAll.run();
		CompletableFuture<Void> future;
		try {
			future = updates.service().checkForUpdates(true);
		} catch (RuntimeException ex) {
			finishCheck(ex);
			return;
		}
		if (future == null) {
			finishCheck(null);
			return;
		}
		future.whenComplete((ignored, error) -> {
			try {
				SwingUtilities.invokeLater(() -> finishCheck(error));
			} catch (RuntimeException ex) {
				log.warn("Erro ao agendar o término da verificação de atualizações", ex);
			}
		});
	}

	/**
	 * Finaliza a verificação de atualizações na EDT.
	 *
	 * <p>Libera a trava, restaura o botão, apresenta diálogo/notificação de erro
	 * ou informa quantas atualizações foram encontradas, e recarrega as seções
	 * via {@code refreshAll}.</p>
	 *
	 * @param error exceção ocorrida durante a verificação, ou {@code null} se
	 *        concluída com sucesso
	 */
	private void finishCheck(Throwable error) {
		updates.checkingUpdates.set(false);
		setCheckButtonState(false);
		if (error != null) {
			String message = PluginUpdateSection.formatErrorMessage(error);
			updates.showErrorDialog("Erro ao verificar atualizações", message);
			updates.notifyError("Erro ao verificar atualizações: " + message);
		} else {
			int count = countAvailableUpdates();
			if (count == 0) {
				updates.notifyInfo("Nenhuma atualização encontrada.");
			} else {
				updates.notifyInfo("Verificação concluída: " + count + " atualização(ões) encontrada(s).");
			}
		}
		refreshAll.run();
	}

	/**
	 * Ajusta texto e habilitação do botão de verificação na EDT.
	 *
	 * @param checking {@code true} durante uma verificação em andamento
	 */
	private void setCheckButtonState(boolean checking) {
		if (checkUpdatesButton == null) {
			return;
		}
		checkUpdatesButton.setEnabled(!checking);
		checkUpdatesButton.setText(checking ? "Verificando..." : "Verificar atualizações");
	}

	/**
	 * Conta os plugins com atualização disponível segundo o serviço.
	 *
	 * @return quantidade de status com {@code updateAvailable()}, ou {@code 0}
	 *         quando não há serviço, o mapa é nulo ou ocorre
	 *         {@link RuntimeException}
	 */
	private int countAvailableUpdates() {
		if (!updates.hasService()) {
			return 0;
		}
		try {
			Map<String, PluginUpdateStatus> statuses = updates.service().statuses();
			if (statuses == null) {
				return 0;
			}
			return (int) statuses.values().stream()
					.filter(status -> status != null && status.updateAvailable())
					.count();
		} catch (RuntimeException ex) {
			log.warn("Não foi possível contar as atualizações disponíveis", ex);
			return 0;
		}
	}

	/**
	 * Publica na shell um pedido de recarga do menu lateral.
	 *
	 * <p>Faz nada se {@code root} for {@code null}.</p>
	 */
	private void reloadMenus() {
		if (root != null) {
			root.fireEvent(new LoadMenuRequested());
		}
	}

	/**
	 * Linha visual de um plugin instalado.
	 *
	 * <p>Deriva o estado dos botões a partir de {@link PluginUpdateUiModel}
	 * (badge, erro, update, rollback) e do estado global de operações em
	 * {@link PluginUpdateSection}. Os handlers executam na EDT e disparam
	 * operações assíncronas com confirmação prévia do usuário.</p>
	 */
	private class PluginRow extends JPanel {

		/** Identificador de versão para serialização Swing. */
		private static final long serialVersionUID = 1L;
		/** Entidade do plugin exibida na linha. */
		private final Plugin plugin;
		/** Status de atualização atual, possivelmente {@code null}. */
		private final PluginUpdateStatus status;
		/** Modelo puro de UI derivado do status e do estado de operações. */
		private final PluginUpdateUiModel model;
		/** Botão de ativar/desativar o plugin. */
		private final JToggleButton toggleButton;
		/** Botão de remover o plugin do disco. */
		private final JButton deleteButton;
		/** Botão de atualizar o plugin; {@code null} sem serviço de updates. */
		private final JButton updateButton;
		/** Seletor de versões de rollback; {@code null} se não aplicável. */
		private final JComboBox<String> rollbackCombo;
		/** Botão de rollback; {@code null} se não aplicável. */
		private final JButton rollbackButton;

		/**
		 * Cria a linha para um plugin instalado.
		 *
		 * <p>Lê o status de atualização, calcula o {@link PluginUpdateUiModel} com
		 * as travas de operação atuais e monta os componentes Swing na EDT.</p>
		 *
		 * @param plugin plugin instalado a exibir
		 */
		PluginRow(Plugin plugin) {
			this.plugin = plugin;
			this.status = updates.readStatus(plugin.getPluginId());
			String pluginId = plugin.getPluginId();
			boolean updating = pluginId != null && pluginId.equals(updates.updatingPluginId.get());
			boolean rollbacking = pluginId != null && pluginId.equals(updates.rollbackingPluginId.get());
			boolean anyOperation = updates.anyOperationInProgress();
			this.model = new PluginUpdateUiModel(status, updates.checkingUpdates.get(), updating, rollbacking,
					anyOperation);

			setLayout(new GridBagLayout());
			setBorder(BorderFactory.createTitledBorder(plugin.getPluginId()));
			setAlignmentX(LEFT_ALIGNMENT);

			GridBagConstraints gbc = new GridBagConstraints();
			gbc.insets = new Insets(4, 6, 4, 6);
			gbc.gridx = 0;
			gbc.weightx = 1.0;
			gbc.anchor = GridBagConstraints.WEST;
			gbc.fill = GridBagConstraints.HORIZONTAL;

			JLabel versionLabel = new JLabel(
					String.format("Versão %s | Estado: %s | Instalado", plugin.version(), plugin.state()));
			if (status != null) {
				versionLabel.setToolTipText(model.versionSummaryText());
			}
			gbc.gridy = 0;
			add(versionLabel, gbc);

			WrappingDescriptionLabel descriptionLabel = new WrappingDescriptionLabel(plugin.getDescription());
			gbc.gridy = 1;
			add(descriptionLabel, gbc);
			addComponentListener(new ComponentAdapter() {
				/**
				 * Recalcula a largura de quebra da descrição conforme o card é
				 * redimensionado.
				 *
				 * @param e evento de redimensionamento
				 */
				@Override
				public void componentResized(ComponentEvent e) {
					descriptionLabel.setAvailableWidth(getWidth() - getInsets().left - getInsets().right - 24);
				}
			});

			JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
			JComboBox<String> rollbackBox = null;
			JButton rollbackBtn = null;
			if (updates.hasService() && model.hasRollbackCandidates()) {
				if (model.isVersionSelectorVisible()) {
					rollbackBox = new JComboBox<>(model.rollbackVersions().toArray(new String[0]));
					rollbackBox.setSelectedIndex(0);
					rollbackBox.setEnabled(model.isRollbackButtonEnabled());
					buttons.add(rollbackBox);
				}
				final JComboBox<String> comboRef = rollbackBox;
				String initialSelection = comboRef == null ? model.singleRollbackVersion()
						: (String) comboRef.getSelectedItem();
				final JButton rollbackBtnRef = new JButton(model.rollbackButtonText(initialSelection));
				rollbackBtnRef.setEnabled(model.isRollbackButtonEnabled());
				rollbackBtnRef.addActionListener(e -> rollbackPlugin(comboRef));
				if (comboRef != null) {
					comboRef.addActionListener(e -> rollbackBtnRef
							.setText(model.rollbackButtonText((String) comboRef.getSelectedItem())));
				}
				rollbackBtn = rollbackBtnRef;
				buttons.add(rollbackBtnRef);
			}
			rollbackCombo = rollbackBox;
			rollbackButton = rollbackBtn;

			JButton updateBtn = null;
			if (updates.hasService()) {
				updateBtn = new JButton(model.updateButtonText());
				updateBtn.setEnabled(model.isUpdateButtonEnabled());
				updateBtn.addActionListener(e -> updatePlugin());
				buttons.add(updateBtn);
			}
			updateButton = updateBtn;

			toggleButton = new JToggleButton(isActive() ? "Desativar" : "Ativar", isActive());
			toggleButton.addActionListener(e -> toggle());
			deleteButton = new JButton("Remover");
			deleteButton.addActionListener(e -> delete());
			buttons.add(toggleButton);
			buttons.add(deleteButton);

			int actionRow = 2;
			if (model.hasBadge() || model.hasError()) {
				JPanel statusPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
				if (model.hasBadge()) {
					JLabel badge = new JLabel(model.badgeText());
					badge.setForeground(new Color(0, 140, 70));
					badge.setFont(badge.getFont().deriveFont(Font.BOLD));
					statusPanel.add(badge);
				}
				if (model.hasError()) {
					JLabel error = new JLabel("Erro: " + model.errorText());
					error.setForeground(new Color(180, 40, 40));
					statusPanel.add(error);
				}
				gbc.gridy = actionRow++;
				add(statusPanel, gbc);
			}
			gbc.gridy = actionRow;
			add(buttons, gbc);
		}

		/**
		 * Limita a altura máxima do card à altura preferida, impedindo que ele
		 * estique verticalmente quando há poucos plugins na lista.
		 *
		 * @return dimensão máxima do card
		 */
		@Override
		public Dimension getMaximumSize() {
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		/**
		 * Habilita ou desabilita os botões de ação da linha.
		 *
		 * <p>Update e rollback respeitam também o modelo
		 * ({@link PluginUpdateUiModel}), permanecendo desabilitados quando não há
		 * atualização/candidatos ou há operação em andamento.</p>
		 *
		 * @param enabled {@code true} para permitir ações na linha
		 */
		private void setRowActionsEnabled(boolean enabled) {
			toggleButton.setEnabled(enabled);
			deleteButton.setEnabled(enabled);
			if (updateButton != null) {
				updateButton.setEnabled(enabled && model.isUpdateButtonEnabled());
			}
			if (rollbackButton != null) {
				rollbackButton.setEnabled(enabled && model.isRollbackButtonEnabled());
			}
			if (rollbackCombo != null) {
				rollbackCombo.setEnabled(enabled && model.isRollbackButtonEnabled());
			}
		}

		/**
		 * Confirma e executa o rollback do plugin para a versão escolhida.
		 *
		 * <p>Determina a versão alvo pelo combo (quando presente) ou pela versão
		 * única do modelo, pede confirmação, reserva
		 * {@code updates.rollbackingPluginId}, desabilita a linha, abre um diálogo
		 * modal indeterminado e chama {@code service().rollback(pluginId, alvo)}.
		 * O término do {@link CompletableFuture} é agendado na EDT para
		 * {@link #finishRollback}.</p>
		 *
		 * @param combo seletor de versão exibido na linha, ou {@code null} quando há
		 *        apenas uma versão candidata
		 */
		private void rollbackPlugin(JComboBox<String> combo) {
			if (!updates.hasService() || !model.canRollback()) {
				return;
			}
			String pluginId = plugin.getPluginId();
			String targetVersion = combo != null && combo.getSelectedItem() != null
					? String.valueOf(combo.getSelectedItem()).trim()
					: model.singleRollbackVersion();
			if (targetVersion == null || targetVersion.isBlank()) {
				return;
			}
			String originVersion = model.currentVersion() != null ? model.currentVersion() : plugin.version();
			int confirm = JOptionPane.showConfirmDialog(updates.parentFrame(),
					"Voltar o plugin '" + pluginId + "' da versão " + originVersion
							+ " para a versão " + targetVersion + "?\n"
							+ "O plugin será recarregado e o estado ativo/desativado será preservado.",
					"Voltar plugin", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			if (updates.updatingPluginId.get() != null
					|| !updates.rollbackingPluginId.compareAndSet(null, pluginId)) {
				updates.notifyWarning("Já existe uma operação em andamento.");
				return;
			}
			setRowActionsEnabled(false);
			if (rollbackButton != null) {
				rollbackButton.setText(PluginUpdateUiModel.ROLLBACKING_BUTTON_TEXT);
			}

			JProgressBar progressBar = new JProgressBar();
			progressBar.setIndeterminate(true);
			progressBar.setStringPainted(true);
			progressBar.setString("Restaurando...");
			JDialog dialog = createRollbackProgressDialog(pluginId, targetVersion, progressBar);

			CompletableFuture<Void> future;
			try {
				future = updates.service().rollback(pluginId, targetVersion);
			} catch (RuntimeException ex) {
				finishRollback(pluginId, dialog, targetVersion, ex);
				return;
			}
			if (future == null) {
				finishRollback(pluginId, dialog, targetVersion, null);
				return;
			}
			future.whenComplete((ignored, error) -> {
				try {
					SwingUtilities.invokeLater(() -> finishRollback(pluginId, dialog, targetVersion, error));
				} catch (RuntimeException ex) {
					log.warn("Erro ao agendar o término do rollback do plugin {}", pluginId, ex);
				}
			});
			dialog.setVisible(true);
		}

		/**
		 * Cria o diálogo modal de progresso do rollback.
		 *
		 * @param pluginId identificador do plugin
		 * @param targetVersion versão alvo do rollback
		 * @param progressBar barra de progresso exibida
		 * @return diálogo modal sem fechamento pelo usuário
		 */
		private JDialog createRollbackProgressDialog(String pluginId, String targetVersion,
				JProgressBar progressBar) {
			JDialog dialog = new JDialog(updates.parentFrame(), "Voltando plugin", true);
			AppLogo.applyTo(dialog);
			dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			JPanel content = new JPanel(new BorderLayout(0, 10));
			content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
			content.add(new JLabel("Restaurando o plugin '" + pluginId + "' para a versão "
					+ targetVersion + "..."), BorderLayout.NORTH);
			content.add(progressBar, BorderLayout.CENTER);
			dialog.setContentPane(content);
			dialog.setSize(380, 120);
			dialog.setLocationRelativeTo(updates.parentFrame());
			return dialog;
		}

		/**
		 * Finaliza o rollback na EDT: descarta o diálogo, libera a trava,
		 * notifica sucesso/erro e recarrega a tela.
		 *
		 * @param pluginId identificador do plugin
		 * @param dialog diálogo de progresso, possivelmente {@code null}
		 * @param targetVersion versão alvo do rollback
		 * @param error exceção da operação, ou {@code null} em caso de sucesso
		 */
		private void finishRollback(String pluginId, JDialog dialog, String targetVersion, Throwable error) {
			if (dialog != null) {
				dialog.dispose();
			}
			updates.rollbackingPluginId.compareAndSet(pluginId, null);
			if (error != null) {
				String message = PluginUpdateSection.formatErrorMessage(error);
				updates.showErrorDialog("Erro ao voltar plugin",
						"Falha ao voltar o plugin '" + pluginId + "' para a versão " + targetVersion
								+ ": " + message + "\nA versão atual foi mantida.");
				updates.notifyError("Erro ao voltar o plugin '" + pluginId + "' para " + targetVersion + ": " + message);
			} else {
				String restoredVersion = updates.resolveInstalledVersion(pluginId, targetVersion);
				updates.notifySuccess("Plugin restaurado para " + restoredVersion + ".");
			}
			refreshAll.run();
		}

		/**
		 * Confirma e inicia a atualização assíncrona do plugin.
		 *
		 * <p>Reserva {@code updates.updatingPluginId}, desabilita a linha, abre
		 * diálogo modal indeterminado, chama {@code service().update(pluginId,
		 * callbackDeProgresso)} (o callback agenda
		 * {@link PluginUpdateSection#applyProgress} na EDT) e agenda
		 * {@link #finishUpdate} quando a {@link CompletableFuture} terminar.</p>
		 */
		private void updatePlugin() {
			if (!updates.hasService() || !model.isUpdateButtonEnabled()) {
				return;
			}
			String pluginId = plugin.getPluginId();
			int confirm = JOptionPane.showConfirmDialog(updates.parentFrame(),
					"Atualizar o plugin '" + pluginId + "' para a versão " + model.latestVersionText() + "?\n"
							+ "O plugin será parado, atualizado e recarregado.",
					"Atualizar plugin", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			if (!updates.updatingPluginId.compareAndSet(null, pluginId)) {
				updates.notifyWarning("Já existe uma atualização em andamento.");
				return;
			}
			setRowActionsEnabled(false);
			if (updateButton != null) {
				updateButton.setText(PluginUpdateUiModel.UPDATING_BUTTON_TEXT);
			}

			JProgressBar progressBar = new JProgressBar(0, 100);
			progressBar.setIndeterminate(true);
			progressBar.setStringPainted(true);
			progressBar.setString("Preparando...");
			JDialog dialog = createProgressDialog(pluginId, progressBar);
			String targetVersion = model.latestVersionText();

			CompletableFuture<Void> future;
			try {
				future = updates.service().update(pluginId, progress -> {
					try {
						SwingUtilities.invokeLater(() -> updates.applyProgress(progressBar, progress));
					} catch (RuntimeException ex) {
						log.warn("Erro ao agendar progresso da atualização do plugin {}", pluginId, ex);
					}
				});
			} catch (RuntimeException ex) {
				finishUpdate(pluginId, dialog, targetVersion, ex);
				return;
			}
			if (future == null) {
				finishUpdate(pluginId, dialog, targetVersion, null);
				return;
			}
			future.whenComplete((ignored, error) -> {
				try {
					SwingUtilities.invokeLater(() -> finishUpdate(pluginId, dialog, targetVersion, error));
				} catch (RuntimeException ex) {
					log.warn("Erro ao agendar o término da atualização do plugin {}", pluginId, ex);
				}
			});
			dialog.setVisible(true);
		}

		/**
		 * Cria o diálogo modal de progresso da atualização do plugin.
		 *
		 * @param pluginId identificador exibido no texto do diálogo
		 * @param progressBar barra de progresso atualizada na EDT
		 * @return diálogo modal sem fechamento pelo usuário
		 */
		private JDialog createProgressDialog(String pluginId, JProgressBar progressBar) {
			JDialog dialog = new JDialog(updates.parentFrame(), "Atualizando plugin", true);
			AppLogo.applyTo(dialog);
			dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			JPanel content = new JPanel(new BorderLayout(0, 10));
			content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
			content.add(new JLabel("Atualizando o plugin '" + pluginId + "'..."), BorderLayout.NORTH);
			content.add(progressBar, BorderLayout.CENTER);
			dialog.setContentPane(content);
			dialog.setSize(360, 120);
			dialog.setLocationRelativeTo(updates.parentFrame());
			return dialog;
		}

		/**
		 * Finaliza a atualização na EDT: descarta o diálogo, libera a trava,
		 * notifica sucesso/erro e recarrega a tela.
		 *
		 * @param pluginId identificador do plugin atualizado
		 * @param dialog diálogo de progresso, possivelmente {@code null}
		 * @param targetVersion versão alvo usada como fallback na mensagem de sucesso
		 * @param error exceção da operação, ou {@code null} em caso de sucesso
		 */
		private void finishUpdate(String pluginId, JDialog dialog, String targetVersion, Throwable error) {
			if (dialog != null) {
				dialog.dispose();
			}
			updates.updatingPluginId.compareAndSet(pluginId, null);
			if (error != null) {
				String message = PluginUpdateSection.formatErrorMessage(error);
				updates.showErrorDialog("Erro ao atualizar o plugin",
						"Falha ao atualizar o plugin '" + pluginId + "': " + message
								+ "\nA versão anterior foi mantida.");
				updates.notifyError("Erro ao atualizar o plugin '" + pluginId + "': " + message);
			} else {
				String newVersion = updates.resolveInstalledVersion(pluginId, targetVersion);
				updates.notifySuccess("Plugin '" + pluginId + "' atualizado para " + newVersion + ".");
			}
			refreshAll.run();
		}

		/**
		 * Indica se o plugin está iniciado no runtime.
		 *
		 * @return {@code true} quando {@code plugin.state() == PluginState.STARTED}
		 */
		private boolean isActive() {
			return plugin.state() == PluginState.STARTED;
		}

		/**
		 * Alterna o plugin entre ativo e desativado.
		 *
		 * <p>Se ativo, chama {@code disablePlugin(id)}, remove o menu do plugin da
		 * shell e recarrega os menus; se inativo, chama {@code enablePlugin(id)}.
		 * Em ambos os casos dispara {@code refreshAll}.</p>
		 */
		private void toggle() {
			String id = plugin.getPluginId();
			if (isActive()) {
				updates.osgiService().disablePlugin(id);
				if (root != null) {
					root.removeMenuByPlugin(id);
				}
			} else {
				updates.osgiService().enablePlugin(id);
			}
			reloadMenus();
			refreshAll.run();
		}

		/**
		 * Confirma e desinstala o plugin, removendo-o do runtime e do disco.
		 *
		 * <p>Após confirmação, chama {@code deleteBundle(id)} (que descarrega o
		 * plugin e apaga o JAR), remove o menu do plugin da shell, recarrega os menus
		 * e atualiza a tela. Falhas são registradas e exibidas ao usuário.</p>
		 */
		private void delete() {
			String id = plugin.getPluginId();
			int confirm = JOptionPane.showConfirmDialog(updates.parentFrame(),
					"Remover o plugin '" + id + "' do disco?", "Remover plugin", JOptionPane.YES_NO_OPTION);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			try {
				updates.osgiService().deleteBundle(id);
			} catch (RuntimeException ex) {
				log.warn("Erro ao remover o plugin {}", id, ex);
				String message = PluginUpdateSection.formatErrorMessage(ex);
				updates.showErrorDialog("Erro ao remover plugin",
						"Falha ao remover o plugin '" + id + "': " + message);
				updates.notifyError("Erro ao remover o plugin '" + id + "': " + message);
				return;
			}
			if (root != null) {
				root.removeMenuByPlugin(id);
			}
			reloadMenus();
			refreshAll.run();
		}
	}

	/**
	 * Linha visual de um plugin disponível no catálogo (ainda não instalado).
	 *
	 * <p>Exibe identificador, nome/versão, descrição e o botão
	 * <b>Instalar</b>, habilitado conforme haja ou não operação em andamento
	 * ({@link PluginUpdateSection#anyOperationInProgress()}); o clique de
	 * instalação abre confirmação, diálogo modal de progresso e acompanha a
	 * operação assíncrona na EDT.</p>
	 */
	private class CatalogRow extends JPanel {

		/** Identificador de versão para serialização Swing. */
		private static final long serialVersionUID = 1L;
		/** Metadados da versão publicada do plugin no catálogo. */
		private final PluginRelease release;
		/** Botão que inicia a instalação do plugin na versão do release. */
		private final JButton installButton;

		/**
		 * Cria a linha de catálogo para um release específico.
		 *
		 * <p>Monta os rótulos e botões na EDT. O botão <b>Instalar</b> já nasce
		 * desabilitado quando há qualquer operação em andamento.</p>
		 *
		 * @param release metadados da versão publicada no catálogo
		 */
		CatalogRow(PluginRelease release) {
			this.release = release;
			setLayout(new GridBagLayout());
			setBorder(BorderFactory.createTitledBorder(release.pluginId()));
			setAlignmentX(LEFT_ALIGNMENT);

			GridBagConstraints gbc = new GridBagConstraints();
			gbc.insets = new Insets(4, 6, 4, 6);
			gbc.gridx = 0;
			gbc.weightx = 1.0;
			gbc.anchor = GridBagConstraints.WEST;
			gbc.fill = GridBagConstraints.HORIZONTAL;

			String displayName = release.name() == null || release.name().isBlank()
					|| release.name().equals(release.pluginId())
							? null
							: release.name();
			String versionText = displayName == null
					? String.format("Versão %s | Não instalado", release.version())
					: String.format("%s | Versão %s | Não instalado", displayName, release.version());
			JLabel versionLabel = new JLabel(versionText);
			gbc.gridy = 0;
			add(versionLabel, gbc);

			String descriptionText = release.description() == null || release.description().isBlank()
					? (release.notes() == null ? "" : release.notes())
					: release.description();
			WrappingDescriptionLabel descriptionLabel = new WrappingDescriptionLabel(descriptionText);
			gbc.gridy = 1;
			add(descriptionLabel, gbc);
			addComponentListener(new ComponentAdapter() {
				/**
				 * Recalcula a largura de quebra da descrição conforme o card é
				 * redimensionado.
				 *
				 * @param e evento de redimensionamento
				 */
				@Override
				public void componentResized(ComponentEvent e) {
					descriptionLabel.setAvailableWidth(getWidth() - getInsets().left - getInsets().right - 24);
				}
			});

			JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
			installButton = new JButton("Instalar");
			installButton.setEnabled(!updates.anyOperationInProgress());
			installButton.addActionListener(e -> install());
			buttons.add(installButton);
			gbc.gridy = 2;
			add(buttons, gbc);
		}

		/**
		 * Limita a altura máxima do card à altura preferida, impedindo que ele
		 * estique verticalmente quando há poucos itens na lista.
		 *
		 * @return dimensão máxima do card
		 */
		@Override
		public Dimension getMaximumSize() {
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}

		/**
		 * Confirma com o usuário e inicia a instalação assíncrona deste plugin.
		 *
		 * <p>Reserva {@code updates.installingPluginId} com
		 * {@code compareAndSet(null, pluginId)} para impedir operações
		 * concorrentes, desabilita o botão, abre um diálogo modal indeterminado e
		 * chama {@code service().install(...)} fornecendo um callback de progresso
		 * que agenda {@link PluginUpdateSection#applyProgress} na EDT. O término da
		 * {@link CompletableFuture} agenda {@link #finishInstall} na EDT.</p>
		 */
		private void install() {
			if (!updates.hasService()) {
				return;
			}
			String pluginId = release.pluginId();
			String version = release.version();
			int confirm = JOptionPane.showConfirmDialog(updates.parentFrame(),
					"Instalar o plugin '" + pluginId + "' na versão " + version + "?",
					"Instalar plugin", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
			if (confirm != JOptionPane.YES_OPTION) {
				return;
			}
			if (!updates.installingPluginId.compareAndSet(null, pluginId)) {
				updates.notifyWarning("Já existe uma operação em andamento.");
				return;
			}
			installButton.setEnabled(false);
			installButton.setText("Instalando...");

			JProgressBar progressBar = new JProgressBar(0, 100);
			progressBar.setIndeterminate(true);
			progressBar.setStringPainted(true);
			progressBar.setString("Preparando...");
			JDialog dialog = createInstallProgressDialog(pluginId, version, progressBar);

			CompletableFuture<Void> future;
			try {
				future = updates.service().install(pluginId, progress -> {
					try {
						SwingUtilities.invokeLater(() -> updates.applyProgress(progressBar, progress));
					} catch (RuntimeException ex) {
						log.warn("Erro ao agendar progresso da instalação do plugin {}", pluginId, ex);
					}
				});
			} catch (RuntimeException ex) {
				finishInstall(pluginId, version, dialog, ex);
				return;
			}
			if (future == null) {
				finishInstall(pluginId, version, dialog, null);
				return;
			}
			future.whenComplete((ignored, error) -> {
				try {
					SwingUtilities.invokeLater(() -> finishInstall(pluginId, version, dialog, error));
				} catch (RuntimeException ex) {
					log.warn("Erro ao agendar o término da instalação do plugin {}", pluginId, ex);
				}
			});
			dialog.setVisible(true);
		}

		/**
		 * Cria o diálogo modal de progresso da instalação.
		 *
		 * <p>O fechamento pelo usuário é bloqueado
		 * ({@link WindowConstants#DO_NOTHING_ON_CLOSE}); o diálogo é descartado por
		 * {@link #finishInstall}.</p>
		 *
		 * @param pluginId identificador do plugin sendo instalado
		 * @param version versão alvo da instalação
		 * @param progressBar barra de progresso que receberá atualizações na EDT
		 * @return diálogo modal posicionado sobre a janela principal
		 */
		private JDialog createInstallProgressDialog(String pluginId, String version, JProgressBar progressBar) {
			JDialog dialog = new JDialog(updates.parentFrame(), "Instalando plugin", true);
			AppLogo.applyTo(dialog);
			dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			JPanel content = new JPanel(new BorderLayout(0, 10));
			content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
			content.add(new JLabel("Instalando o plugin '" + pluginId + "' na versão " + version + "..."),
					BorderLayout.NORTH);
			content.add(progressBar, BorderLayout.CENTER);
			dialog.setContentPane(content);
			dialog.setSize(380, 120);
			dialog.setLocationRelativeTo(updates.parentFrame());
			return dialog;
		}

		/**
		 * Finaliza a instalação na EDT: fecha o diálogo, libera a trava, notifica
		 * sucesso/erro e recarrega a tela.
		 *
		 * @param pluginId identificador do plugin instalado
		 * @param targetVersion versão alvo usada nas mensagens de sucesso
		 * @param dialog diálogo de progresso a descartar; pode ser {@code null}
		 * @param error exceção retornada pela operação, ou {@code null} em caso de
		 *        sucesso
		 */
		private void finishInstall(String pluginId, String targetVersion, JDialog dialog, Throwable error) {
			if (dialog != null) {
				dialog.dispose();
			}
			updates.installingPluginId.compareAndSet(pluginId, null);
			if (error != null) {
				String message = PluginUpdateSection.formatErrorMessage(error);
				updates.showErrorDialog("Erro ao instalar plugin",
						"Falha ao instalar o plugin '" + pluginId + "': " + message);
				updates.notifyError("Erro ao instalar o plugin '" + pluginId + "': " + message);
			} else {
				updates.notifySuccess("Plugin '" + pluginId + "' instalado na versão " + targetVersion + ".");
			}
			refreshAll.run();
		}
	}
}
