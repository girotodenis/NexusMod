package com.dsg.ui.contract;

import java.awt.Component;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;

/**
 * Conversores entre contratos descritivos da API de plugins e componentes Swing
 * concretos do host.
 *
 * <p>A camada {@code nexusmod-api} evita expor tipos Swing diretamente às
 * extensões; em vez disso, descreve ícones e telas com objetos simples
 * (chaves de ícone, {@link com.dsg.nexusmod.controller.ControllerContent},
 * componentes AWT/Swing). Esta classe utilitária traduz essas descrições em
 * instâncias válidas de {@link Icon} e {@link JComponent} para que o
 * {@code AppController}, o {@code JPanelApp} e o {@code FooterBar} possam
 * renderizá-las.</p>
 *
 * <p>Não possui estado nem construtor público e deve ser usada na EDT, pois
 * manipula componentes Swing.</p>
 *
 * @see com.dsg.ui.componente.ContentHost
 */
public final class UiAdapters {

	/**
	 * Construtor privado que impede a instanciação desta classe utilitária.
	 */
	private UiAdapters() {
	}

	/**
	 * Resolve um ícone Swing a partir de uma descrição textual declarada na API.
	 *
	 * <p>Descrições no formato {@code "app:NOME"} resolvem para o ícone vetorial
	 * correspondente em {@link AppIcon}. Caso contrário, tenta carregar o ícone
	 * pela chave {@code description} usando
	 * {@link javax.swing.UIManager#getIcon(String)}. Se a descrição for nula, vazia
	 * ou não corresponder a um ícone registrado, tenta a chave de fallback
	 * ({@code fallbackKey}). Como último recurso retorna o ícone padrão de arquivo
	 * ({@code "FileView.fileIcon"}). Qualquer {@link RuntimeException} lançada pela
	 * consulta ao {@code UIManager} é ignorada, garantindo que um ícone inválido
	 * nunca interrompa a construção de menus ou barras de ferramentas.</p>
	 *
	 * @param description chave descritiva do ícone desejado (pode ser {@code null} ou em branco)
	 * @param fallbackKey chave alternativa usada quando a principal não resolve (pode ser {@code null})
	 * @return uma instância de {@link Icon} nunca nula, pronta para uso na EDT
	 */
	public static Icon icon(String description, String fallbackKey) {
		if (description != null && !description.isBlank()) {
			if (description.startsWith("app:")) {
				try {
					return AppIcons.get(AppIcon.valueOf(description.substring("app:".length()).trim()));
				} catch (IllegalArgumentException ignored) {
					// nome de AppIcon desconhecido; segue para o fallback
				}
			}
			try {
				Icon icon = UIManager.getIcon(description);
				if (icon != null) {
					return icon;
				}
			} catch (RuntimeException ignored) {
				// descrição pode ser um nome de recurso desconhecido
			}
		}
		Icon fallback = fallbackKey == null ? null : UIManager.getIcon(fallbackKey);
		return fallback != null ? fallback : UIManager.getIcon("FileView.fileIcon");
	}

	/**
	 * Adapta um objeto retornado por uma definição de tela ou painel lateral em um
	 * {@link JComponent} exibível na área central da aplicação.
	 *
	 * <p>Regras de adaptação, avaliadas nesta ordem:</p>
	 * <ul>
	 *   <li>Se o objeto for um {@link ControllerContent}, extrai-se o painel via
	 *       {@code getPanel()} e o resultado é reavaliado;</li>
	 *   <li>Se for um {@link JComponent}, é devolvido diretamente;</li>
	 *   <li>Se for apenas um {@link Component} (AWT), é embrulhado em um
	 *       {@link JPanel} simples;</li>
	 *   <li>Caso contrário (inclusive {@code null}), cria-se um {@link JLabel} de
	 *       fallback com a representação textual do objeto.</li>
	 * </ul>
	 *
	 * <p>Este método deve ser chamado na EDT (Event Dispatch Thread), pois cria
	 * componentes Swing.</p>
	 *
	 * @param target objeto de tela/controller a ser exibido (pode ser {@code null})
	 * @return componente Swing que representa o alvo, nunca nulo
	 * @see com.dsg.nexusmod.controller.ControllerContent
	 */
	public static JComponent view(Object target) {
		Object candidate = target;
		if (candidate instanceof ControllerContent<?> content) {
			candidate = content.getPanel();
		}
		if (candidate instanceof JComponent component) {
			return component;
		}
		if (candidate instanceof Component component) {
			JPanel wrapper = new JPanel();
			wrapper.add(component);
			return wrapper;
		}
		return new JLabel(candidate == null ? "" : String.valueOf(candidate));
	}
}
