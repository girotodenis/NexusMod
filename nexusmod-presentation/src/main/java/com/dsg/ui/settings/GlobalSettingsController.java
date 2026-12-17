package com.dsg.ui.settings;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.application.PluginManagementUseCase;
import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsService;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;
import com.dsg.nexusmod.updates.PluginUpdateService;
import com.dsg.ui.AppController;
import com.dsg.ui.theme.ThemeManager;

/**
 * Controller da tela de <b>Configurações globais</b>.
 *
 * <p>Implementa {@link ControllerContent} devolvendo um {@link JPanel} composto
 * por uma lista lateral de seções ({@link JList}) e um painel central com
 * {@link CardLayout}. As seções fixas são <b>Plugins</b> (que reúne
 * {@link CatalogSettingsSection} e {@link PluginsSettingsSection}) e
 * <b>Aparência</b> ({@link AppearanceSettingsSection}); depois são acrescentadas
 * dinamicamente as seções declaradas por cada
 * {@link com.dsg.nexusmod.ui.SettingsContributor} registrado no
 * {@link SettingsService}.</p>
 *
 * <p>O ciclo de vida é dirigido pelo host de UI por meio das anotações
 * {@code @OnInit}, {@code @OnChange}, {@code @OnHide} e {@code @OnDispose}: o
 * controller constrói a interface sob demanda e registra/remove o listener do
 * serviço de atualização ({@link PluginUpdateSection}). Todos os callbacks de UI
 * executam na EDT do Swing.</p>
 *
 * <p>As contribuições de plugins são renderizadas por
 * {@link #renderContribution(com.dsg.nexusmod.ui.SettingsContributor)} e
 * persistem cada campo no namespace igual a {@code contributor.id()} do
 * {@link SettingsService}, conforme
 * {@code com.dsg.nexusmod.ui.SettingsField}.</p>
 */
public class GlobalSettingsController implements ControllerContent<JPanel> {

	/** Logger para falhas ao registrar listeners de contribuintes. */
	private static final Logger log = LoggerFactory.getLogger(GlobalSettingsController.class);

	/** Shell principal usada pelas seções para aplicar mudanças e notificar. */
	private final AppController root;
	/** Serviço de configurações e registro de contribuições de seções. */
	private final SettingsService settingsService;
	/** Gerenciador de temas usado pela seção de aparência. */
	private final ThemeManager themeManager;
	/** Estado compartilhado de atualização/instalação de plugins entre as seções. */
	private final PluginUpdateSection updateSection;

	/** Painel raiz lazily criado por {@link #getPanel()}. */
	private JPanel panel;
	/** Layout de cartões que alterna a seção visível. */
	private CardLayout cardLayout;
	/** Container dos cartões de seção. */
	private JPanel cardPanel;
	/** Modelo da lista lateral com os títulos das seções. */
	private DefaultListModel<String> sectionModel;
	/** Lista lateral usada para selecionar a seção exibida. */
	private JList<String> sectionList;
	/** Mapa do título exibido na lista para a chave do cartão correspondente. */
	private final Map<String, String> titleToCardKey = new LinkedHashMap<>();
	/** Mapa da chave do cartão para o título correspondente. */
	private final Map<String, String> cardKeyToTitle = new LinkedHashMap<>();
	/** Mapa da chave do cartão para o componente da seção. */
	private final Map<String, JPanel> sectionPanels = new LinkedHashMap<>();
	/** Chaves das seções contribuídas por plugins atualmente exibidas. */
	private final List<String> contributedSectionKeys = new ArrayList<>();
	/** Callback registrado no serviço de configurações para atualizar contribuições. */
	private final Runnable contributorsListener = this::onContributorsChanged;
	/** Indica se o listener de contribuições está registrado no serviço. */
	private boolean contributorsListenerRegistered;

	/** Seção de plugins instalados (ativação, remoção, update, rollback). */
	private PluginsSettingsSection pluginsSection;
	/** Seção de catálogo (URL e plugins disponíveis). */
	private CatalogSettingsSection catalogSection;
	/** Seção de aparência (tema, cabeçalho, menu, janela). */
	private AppearanceSettingsSection appearanceSection;

	/**
	 * Cria o controller sem serviço de atualização de plugins.
	 *
	 * @param root shell principal
	 * @param osgiService caso de uso de gerenciamento de plugins
	 * @param settingsService serviço de configurações
	 * @param themeManager gerenciador de temas
	 * @see #GlobalSettingsController(AppController, PluginManagementUseCase,
	 *      SettingsService, ThemeManager, PluginUpdateService)
	 */
	public GlobalSettingsController(AppController root, PluginManagementUseCase osgiService, SettingsService settingsService,
			ThemeManager themeManager) {
		this(root, osgiService, settingsService, themeManager, null);
	}

	/**
	 * Cria o controller completo, com acesso opcional ao serviço de atualização.
	 *
	 * <p>Instancia imediatamente o {@link PluginUpdateSection} compartilhado, mas
	 * apenas registra o listener quando a tela é inicializada/exibida.</p>
	 *
	 * @param root shell principal
	 * @param osgiService caso de uso de gerenciamento de plugins
	 * @param settingsService serviço de configurações
	 * @param themeManager gerenciador de temas
	 * @param pluginUpdateService serviço de verificação/instalação/atualização de
	 *        plugins; pode ser {@code null}, caso em que os controles de catálogo
	 *        e atualização ficam indisponíveis
	 */
	public GlobalSettingsController(AppController root, PluginManagementUseCase osgiService, SettingsService settingsService,
			ThemeManager themeManager, PluginUpdateService pluginUpdateService) {
		this.root = root;
		this.settingsService = settingsService;
		this.themeManager = themeManager;
		this.updateSection = new PluginUpdateSection(root, osgiService, settingsService, pluginUpdateService);
	}

	/**
	 * Expõe o serviço de atualização de plugins usado pela tela.
	 *
	 * @return o {@link PluginUpdateService} configurado, ou {@code null} quando
	 *         ausente
	 */
	public PluginUpdateService getPluginUpdateService() {
		return updateSection.service();
	}

	/**
	 * Devolve o painel da tela de configurações, construindo-o sob demanda.
	 *
	 * <p>Deve ser chamado na EDT do Swing (o host invoca na thread correta).</p>
	 *
	 * @return painel raiz com lista lateral e área de seções
	 */
	@Override
	public JPanel getPanel() {
		if (panel == null) {
			build();
		}
		return panel;
	}

	/**
	 * Monta a interface completa na EDT.
	 *
	 * <p>Cria a lista lateral, o {@link CardLayout}, as seções fixas e as
	 * contribuições de plugins, registra o listener de seleção da lista e
	 * seleciona a primeira seção (<b>Plugins</b>) por padrão. Também liga o
	 * callback {@link #refresh()} ao {@link PluginUpdateSection} para que mudanças
	 * de status atualizem as listas.</p>
	 */
	private void build() {
		panel = new JPanel(new BorderLayout(10, 0));
		panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		sectionModel = new DefaultListModel<>();
		sectionList = new JList<>(sectionModel);
		sectionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		sectionList.setFixedCellHeight(36);
		sectionList.setFont(new Font("Arial", Font.PLAIN, 14));

		JScrollPane listScroll = new JScrollPane(sectionList);
		listScroll.setPreferredSize(new Dimension(200, 0));

		cardLayout = new CardLayout();
		cardPanel = new JPanel(cardLayout);

		updateSection.setOnStatusChanged(this::refresh);
		JPanel pluginsPage = new JPanel(new BorderLayout(0, 8));
		catalogSection = new CatalogSettingsSection(updateSection, this::refresh);
		pluginsSection = new PluginsSettingsSection(root, updateSection, this::refresh);
		pluginsPage.add(catalogSection, BorderLayout.NORTH);
		pluginsPage.add(pluginsSection, BorderLayout.CENTER);
		addSection("plugins", "Plugins", pluginsPage);

		appearanceSection = new AppearanceSettingsSection(root, settingsService, themeManager);
		addSection("appearance", "Aparência", appearanceSection);

		refreshContributionSections();

		sectionList.addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				String title = sectionList.getSelectedValue();
				String key = titleToCardKey.get(title);
				if (key != null) {
					cardLayout.show(cardPanel, key);
				}
			}
		});

		sectionList.setSelectedIndex(0);
		String initialKey = titleToCardKey.get(sectionList.getSelectedValue());
		if (initialKey != null) {
			cardLayout.show(cardPanel, initialKey);
		}

		panel.add(listScroll, BorderLayout.WEST);
		panel.add(cardPanel, BorderLayout.CENTER);
	}

	/**
	 * Gera o painel de uma seção contribuída por um plugin.
	 *
	 * <p>Para cada {@link com.dsg.nexusmod.ui.SettingsField}, lê o valor atual em
	 * {@code settingsService.get(contributor.id(), field.key(), defaultValue)} e
	 * cria um {@code JCheckBox} para campos booleanos ou um {@code JTextField}
	 * para texto. As alterações são persistidas imediatamente no namespace
	 * {@code contributor.id()} (checkbox ao alternar; texto ao pressionar Enter
	 * ou ao perder o foco).</p>
	 *
	 * @param contributor contribuição que fornece id, título e campos
	 * @return painel Swing com os campos da contribuição
	 */
	private JPanel renderContribution(SettingsContributor contributor) {
		JPanel content = new JPanel(new java.awt.GridBagLayout());
		content.setBorder(javax.swing.BorderFactory.createEmptyBorder(16, 16, 16, 16));
		java.awt.GridBagConstraints gbc = new java.awt.GridBagConstraints();
		gbc.gridx = 0;
		gbc.gridy = 0;
		gbc.anchor = java.awt.GridBagConstraints.WEST;
		gbc.insets = new java.awt.Insets(4, 0, 8, 0);
		int columnLabel = 0;
		int columnControl = 1;
		for (com.dsg.nexusmod.ui.SettingsField field : contributor.fields()) {
			gbc.gridx = columnLabel;
			content.add(new javax.swing.JLabel(field.label() == null ? field.key() : field.label()), gbc);
			gbc.gridx = columnControl;
			String current = settingsService.get(contributor.id(), field.key(), field.defaultValue());
			if (field.type() == com.dsg.nexusmod.ui.SettingsField.Type.BOOLEAN) {
				javax.swing.JCheckBox check = new javax.swing.JCheckBox();
				check.setSelected(Boolean.parseBoolean(current));
				check.addActionListener(e -> settingsService.set(contributor.id(), field.key(),
						String.valueOf(check.isSelected())));
				content.add(check, gbc);
			} else {
				javax.swing.JTextField text = new javax.swing.JTextField(current == null ? "" : current, 24);
				text.addActionListener(e -> settingsService.set(contributor.id(), field.key(), text.getText()));
				text.addFocusListener(new java.awt.event.FocusAdapter() {
					/**
					 * Persiste o texto do campo no namespace do contribuidor quando
					 * ele perde o foco na EDT.
					 *
					 * @param e evento de perda de foco
					 */
					@Override
					public void focusLost(java.awt.event.FocusEvent e) {
						settingsService.set(contributor.id(), field.key(), text.getText());
					}
				});
				content.add(text, gbc);
			}
			gbc.gridy++;
		}
		if (contributor.fields().isEmpty()) {
			content.add(new javax.swing.JLabel("Nenhuma configuração disponível."), gbc);
		}
		return content;
	}

	/**
	 * Registra uma seção na lista lateral e no {@link CardLayout}.
	 *
	 * @param key chave única do cartão no {@link CardLayout}
	 * @param title título exibido na lista lateral
	 * @param content painel da seção
	 */
	private void addSection(String key, String title, JPanel content) {
		sectionModel.addElement(title);
		titleToCardKey.put(title, key);
		cardKeyToTitle.put(key, title);
		sectionPanels.put(key, content);
		cardPanel.add(content, key);
	}

	/**
	 * Remove uma seção da lista lateral e do {@link CardLayout}.
	 *
	 * @param key chave do cartão a remover
	 */
	private void removeSection(String key) {
		String title = cardKeyToTitle.remove(key);
		if (title != null) {
			titleToCardKey.remove(title);
			sectionModel.removeElement(title);
		}
		JPanel content = sectionPanels.remove(key);
		if (content != null) {
			cardPanel.remove(content);
		}
	}

	/**
	 * Ressincroniza as seções contribuídas por plugins com o
	 * {@link SettingsService}, preservando a seção selecionada quando possível.
	 *
	 * <p>Deve executar na EDT. Remove os cartões de contribuições anteriores e
	 * recria um cartão para cada contribuidor atual, permitindo que plugins
	 * instalados ou descarregados com a tela aberta atualizem a lista sem exigir
	 * sair e reabrir as configurações.</p>
	 */
	private void refreshContributionSections() {
		if (cardPanel == null || sectionList == null || sectionModel == null) {
			return;
		}
		String selectedTitle = sectionList.getSelectedValue();
		for (String key : new ArrayList<>(contributedSectionKeys)) {
			removeSection(key);
		}
		contributedSectionKeys.clear();
		if (settingsService != null) {
			int collisionIndex = 0;
			for (SettingsContributor contributor : settingsService.getContributors()) {
				if (contributor == null) {
					continue;
				}
				String baseKey = "contrib-" + contributor.id();
				String key = baseKey;
				while (cardKeyToTitle.containsKey(key)) {
					key = baseKey + "-" + (++collisionIndex);
				}
				addSection(key, contributor.title(), renderContribution(contributor));
				contributedSectionKeys.add(key);
			}
		}
		if (!sectionModel.isEmpty()) {
			int restoreIndex = selectedTitle == null ? 0 : sectionModel.indexOf(selectedTitle);
			if (restoreIndex < 0) {
				restoreIndex = 0;
			}
			if (sectionList.getSelectedIndex() != restoreIndex) {
				sectionList.setSelectedIndex(restoreIndex);
			} else {
				String key = titleToCardKey.get(sectionList.getSelectedValue());
				if (key != null) {
					cardLayout.show(cardPanel, key);
				}
			}
		}
		cardPanel.revalidate();
		cardPanel.repaint();
	}

	/**
	 * Reage a alterações na lista de contribuidores do {@link SettingsService},
	 * agendando a reconstrução das seções na EDT.
	 */
	private void onContributorsChanged() {
		if (!contributorsListenerRegistered) {
			return;
		}
		Runnable refreshTask = () -> {
			if (contributorsListenerRegistered) {
				refreshContributionSections();
			}
		};
		if (SwingUtilities.isEventDispatchThread()) {
			refreshTask.run();
		} else {
			try {
				SwingUtilities.invokeLater(refreshTask);
			} catch (RuntimeException ex) {
				log.warn("Erro ao agendar atualização das seções contribuídas", ex);
			}
		}
	}

	/**
	 * Registra de forma idempotente o listener de contribuições no serviço de
	 * configurações.
	 */
	private void attachContributorsListener() {
		if (settingsService == null || contributorsListenerRegistered) {
			return;
		}
		try {
			settingsService.addContributorsListener(contributorsListener);
			contributorsListenerRegistered = true;
		} catch (RuntimeException ex) {
			log.warn("Não foi possível registrar o listener de contribuições de configuração", ex);
		}
	}

	/**
	 * Remove o listener de contribuições, se estiver registrado.
	 */
	private void detachContributorsListener() {
		if (settingsService == null || !contributorsListenerRegistered) {
			return;
		}
		try {
			settingsService.removeContributorsListener(contributorsListener);
		} catch (RuntimeException ex) {
			log.warn("Não foi possível remover o listener de contribuições de configuração", ex);
		} finally {
			contributorsListenerRegistered = false;
		}
	}

	/**
	 * Atualiza as seções dependentes de dados assíncronos (plugins e catálogo).
	 *
	 * <p>Executa na EDT; é usado como callback de {@link PluginUpdateSection} e
	 * das próprias seções.</p>
	 */
	private void refresh() {
		if (pluginsSection != null) {
			pluginsSection.refresh();
		}
		if (catalogSection != null) {
			catalogSection.syncCatalogUrlField();
			catalogSection.refresh();
		}
	}

	/**
	 * Hook de inicialização do controller pelo host, executado na EDT.
	 *
	 * <p>Garante a construção do painel, ativa o {@link PluginUpdateSection}
	 * (registra listener e solicita verificação do catálogo) e atualiza as
	 * listas.</p>
	 *
	 * @param contextApp host da UI injetado pelo dispatcher de ciclo de vida
	 */
	@OnInit
	public void onInit(UiHost contextApp) {
		getPanel();
		updateSection.activate();
		attachContributorsListener();
		refresh();
	}

	/**
	 * Hook de exibição/alteração chamado quando a tela passa a ser exibida.
	 *
	 * <p>Os nomes dos métodos seguem o contrato de lifecycle do host. Aqui o
	 * controller garante o painel, reanexa o listener de atualizações (idempotente)
	 * e recarrega as listas.</p>
	 *
	 * @param contextApp host da UI injetado pelo dispatcher de ciclo de vida
	 */
	@OnChange
	public void onChage(UiHost contextApp) {
		getPanel();
		updateSection.attachUpdateListener();
		attachContributorsListener();
		refreshContributionSections();
		refresh();
	}

	/**
	 * Hook de ocultação chamado quando o usuário sai da tela de configurações.
	 *
	 * <p>Remove o listener de atualizações para evitar callbacks fora de tela.</p>
	 */
	@OnHide
	public void onHide() {
		updateSection.deactivate();
		detachContributorsListener();
	}

	/**
	 * Hook de descarte chamado quando a tela é destruída pelo host.
	 *
	 * <p>Reaproveita {@link #onHide()} para garantir a liberação de listeners e
	 * timers.</p>
	 */
	@OnDispose
	public void onDispose() {
		onHide();
	}

	/**
	 * Verifica se o listener de atualizações está registrado no serviço.
	 *
	 * @return {@code true} se o listener do {@link PluginUpdateSection} está ativo
	 */
	boolean isUpdateListenerRegistered() {
		return updateSection.isUpdateListenerRegistered();
	}
}
