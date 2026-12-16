package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsField;

/**
 * Contribuidor de configurações de teste anotado com {@link Extension}, usado
 * para simular um plugin legado que fornece campos de configuração ao host.
 */
@Extension
public class SettingsContributorFixture implements SettingsContributor {

	/**
	 * Retorna o identificador fixo do contribuidor de configurações.
	 *
	 * @return identificador {@code legacy-settings}
	 */
	@Override
	public String id() {
		return "legacy-settings";
	}

	/**
	 * Retorna o título exibido para o contribuidor nas configurações.
	 *
	 * @return título {@code Legacy Settings}
	 */
	@Override
	public String title() {
		return "Legacy Settings";
	}

	/**
	 * Retorna os campos de configuração oferecidos pelo contribuidor.
	 *
	 * @return lista imutável com um único campo booleano {@code enabled} habilitado
	 * por padrão
	 */
	@Override
	public List<SettingsField> fields() {
		return List.of(SettingsField.bool("enabled", "Enabled", true));
	}
}
