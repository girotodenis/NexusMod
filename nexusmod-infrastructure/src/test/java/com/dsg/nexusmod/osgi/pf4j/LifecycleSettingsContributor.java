package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsField;

/**
 * Contribuidor de configurações de fixture com um campo booleano, usado para validar o registro e
 * o cancelamento de contribuidores no {@code SettingsService}.
 */
@Extension
public class LifecycleSettingsContributor implements SettingsContributor {

	/**
	 * Retorna o identificador do contribuidor de configurações.
	 *
	 * @return identificador {@code lifecycle-settings}
	 */
	@Override
	public String id() {
		return "lifecycle-settings";
	}

	/**
	 * Retorna o título exibido para o contribuidor de configurações.
	 *
	 * @return título {@code Lifecycle Settings}
	 */
	@Override
	public String title() {
		return "Lifecycle Settings";
	}

	/**
	 * Retorna os campos de configuração expostos pelo contribuidor.
	 *
	 * @return lista com um único campo booleano {@code enabled}
	 */
	@Override
	public List<SettingsField> fields() {
		return List.of(SettingsField.bool("enabled", "Enabled", true));
	}
}
