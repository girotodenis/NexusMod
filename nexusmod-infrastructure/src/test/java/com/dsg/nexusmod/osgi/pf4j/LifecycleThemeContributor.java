package com.dsg.nexusmod.osgi.pf4j;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.ThemeContributor;

/**
 * Contribuidor de tema de fixture que registra um {@code LookAndFeel} alternativo, usado para
 * validar o registro e a remoção de temas no {@code DefaultThemeRegistry} durante o ciclo de vida
 * do plugin.
 */
@Extension
public class LifecycleThemeContributor implements ThemeContributor {

	/**
	 * Retorna o identificador do tema.
	 *
	 * @return identificador {@code lifecycle-theme}
	 */
	@Override
	public String id() {
		return "lifecycle-theme";
	}

	/**
	 * Retorna o nome legível do tema.
	 *
	 * @return nome {@code Lifecycle Theme}
	 */
	@Override
	public String name() {
		return "Lifecycle Theme";
	}

	/**
	 * Retorna o nome completo da classe do {@code LookAndFeel} do tema.
	 *
	 * @return nome da classe {@code javax.swing.plaf.metal.MetalLookAndFeel}
	 */
	@Override
	public String lookAndFeelClassName() {
		return "javax.swing.plaf.metal.MetalLookAndFeel";
	}
}
