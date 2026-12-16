package com.dsg.nexusmod.osgi;

import com.dsg.nexusmod.chat.ChatProvider;
import com.dsg.nexusmod.chat.ChatToolRegistry;
import com.dsg.nexusmod.chat.ToolApprovalHandler;
import com.dsg.nexusmod.security.AuditService;
import com.dsg.nexusmod.security.SecretStore;
import com.dsg.nexusmod.security.SecurityLimits;
import com.dsg.nexusmod.security.ToolPermissionPolicy;
import com.dsg.nexusmod.ui.SettingsService;

public class CoreResourses {
	
	private Session session;
	private OSGiFramework osgiService;
	private Plugin plugin;
	private SettingsService settingsService;
	private PluginInstallService pluginInstallService;
	private HostEnvironment hostEnvironment;
	private PluginWorkspaceService pluginWorkspaceService;
	private ChatToolRegistry chatToolRegistry;
	private ChatProvider chatProvider;
	private ToolApprovalHandler toolApprovalHandler;
	private PluginManagementService pluginManagementService;
	private PluginTestService pluginTestService;
	private SecretStore secretStore;
	private AuditService auditService;
	private ToolPermissionPolicy toolPermissionPolicy;
	private SecurityLimits securityLimits;
	
	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin) {
		this(session, osgiService, plugin, null, null, null, null, null, null, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService) {
		this(session, osgiService, plugin, settingsService, null, null, null, null, null, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment) {
		this(session, osgiService, plugin, settingsService, pluginInstallService, hostEnvironment, null, null, null,
				null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment,
			PluginWorkspaceService pluginWorkspaceService) {
		this(session, osgiService, plugin, settingsService, pluginInstallService, hostEnvironment,
				pluginWorkspaceService, null, null, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment,
			PluginWorkspaceService pluginWorkspaceService, ChatToolRegistry chatToolRegistry) {
		this(session, osgiService, plugin, settingsService, pluginInstallService, hostEnvironment,
				pluginWorkspaceService, chatToolRegistry, null, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment,
			PluginWorkspaceService pluginWorkspaceService, ChatToolRegistry chatToolRegistry,
			ChatProvider chatProvider, ToolApprovalHandler toolApprovalHandler) {
		this(session, osgiService, plugin, settingsService, pluginInstallService, hostEnvironment,
				pluginWorkspaceService, chatToolRegistry, chatProvider, toolApprovalHandler, null, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment,
			PluginWorkspaceService pluginWorkspaceService, ChatToolRegistry chatToolRegistry,
			ChatProvider chatProvider, ToolApprovalHandler toolApprovalHandler,
			PluginManagementService pluginManagementService, PluginTestService pluginTestService) {
		this(session, osgiService, plugin, settingsService, pluginInstallService, hostEnvironment,
				pluginWorkspaceService, chatToolRegistry, chatProvider, toolApprovalHandler,
				pluginManagementService, pluginTestService, null, null, null, null);
	}

	public CoreResourses(Session session, OSGiFramework osgiService, Plugin plugin, SettingsService settingsService,
			PluginInstallService pluginInstallService, HostEnvironment hostEnvironment,
			PluginWorkspaceService pluginWorkspaceService, ChatToolRegistry chatToolRegistry,
			ChatProvider chatProvider, ToolApprovalHandler toolApprovalHandler,
			PluginManagementService pluginManagementService, PluginTestService pluginTestService,
			SecretStore secretStore, AuditService auditService,
			ToolPermissionPolicy toolPermissionPolicy, SecurityLimits securityLimits) {
		super();
		this.session = session;
		this.osgiService = osgiService;
		this.plugin = plugin;
		this.settingsService = settingsService;
		this.pluginInstallService = pluginInstallService;
		this.hostEnvironment = hostEnvironment;
		this.pluginWorkspaceService = pluginWorkspaceService;
		this.chatToolRegistry = chatToolRegistry;
		this.chatProvider = chatProvider;
		this.toolApprovalHandler = toolApprovalHandler;
		this.pluginManagementService = pluginManagementService;
		this.pluginTestService = pluginTestService;
		this.secretStore = secretStore;
		this.auditService = auditService;
		this.toolPermissionPolicy = toolPermissionPolicy;
		this.securityLimits = securityLimits;
	}

	public Session getSession() {
		return session;
	}

	public OSGiFramework getOsgiService() {
		return osgiService;
	}

	public Plugin getPlugin() {
		return plugin;
	}

	/**
	 * Serviço de configurações globais (pode ser {@code null} em contextos onde
	 * o serviço ainda não foi inicializado).
	 */
	public SettingsService getSettingsService() {
		return settingsService;
	}

	/**
	 * Serviço de inspeção/instalação/desinstalação de plugins (pode ser
	 * {@code null} em contextos onde o serviço ainda não foi inicializado).
	 */
	public PluginInstallService getPluginInstallService() {
		return pluginInstallService;
	}

	/**
	 * Caminhos do ambiente do host (pode ser {@code null} em contextos onde o
	 * ambiente ainda não foi inicializado).
	 */
	public HostEnvironment getHostEnvironment() {
		return hostEnvironment;
	}

	/**
	 * Serviço de workspace/build de plugins (pode ser {@code null} em contextos
	 * onde o serviço ainda não foi inicializado).
	 */
	public PluginWorkspaceService getPluginWorkspaceService() {
		return pluginWorkspaceService;
	}

	/**
	 * Registro de ferramentas de chat (pode ser {@code null} em contextos onde
	 * o serviço ainda não foi inicializado).
	 */
	public ChatToolRegistry getChatToolRegistry() {
		return chatToolRegistry;
	}

	/**
	 * Provedor de chat configurado (pode ser {@code null} quando não houver
	 * provedor disponível).
	 */
	public ChatProvider getChatProvider() {
		return chatProvider;
	}

	/**
	 * Manipulador de aprovação de ferramentas sensíveis (pode ser {@code null}
	 * quando não houver fluxo de aprovação configurado).
	 */
	public ToolApprovalHandler getToolApprovalHandler() {
		return toolApprovalHandler;
	}

	/**
	 * Serviço de gerenciamento coordenado de plugins (pode ser {@code null} em
	 * contextos onde o serviço ainda não foi inicializado).
	 */
	public PluginManagementService getPluginManagementService() {
		return pluginManagementService;
	}

	/**
	 * Harness de teste de plugins (pode ser {@code null} em contextos onde o
	 * serviço ainda não foi inicializado).
	 */
	public PluginTestService getPluginTestService() {
		return pluginTestService;
	}

	/**
	 * Armazenamento de segredos (pode ser {@code null} em contextos onde o
	 * serviço ainda não foi inicializado).
	 */
	public SecretStore getSecretStore() {
		return secretStore;
	}

	/**
	 * Serviço de auditoria estruturada (pode ser {@code null} em contextos onde
	 * o serviço ainda não foi inicializado).
	 */
	public AuditService getAuditService() {
		return auditService;
	}

	/**
	 * Política de permissões das ferramentas de IA (pode ser {@code null} em
	 * contextos onde o serviço ainda não foi inicializado).
	 */
	public ToolPermissionPolicy getToolPermissionPolicy() {
		return toolPermissionPolicy;
	}

	/**
	 * Limites configuráveis do fluxo de IA (pode ser {@code null}, usando
	 * padrões).
	 */
	public SecurityLimits getSecurityLimits() {
		return securityLimits;
	}
	
}
