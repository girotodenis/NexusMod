package com.dsg.nexusmod.osgi.pf4j;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.dsg.nexusmod.ui.FooterActionProvider;

/**
 * Contribuidor de fixture que fornece uma ação de rodapé à UI do host, usada para validar o
 * registro e a remoção de ações de rodapé no ciclo de vida do plugin.
 */
@Extension
public class LifecycleFooterActionProvider implements FooterActionProvider {

	/**
	 * Retorna a lista com uma única ação de rodapé de fixture.
	 *
	 * @return lista contendo a ação {@code lifecycle-footer}
	 */
	@Override
	public List<FooterActionDefinition> footerActions() {
		return List.of(FooterActionDefinition.builder()
				.id("lifecycle-footer")
				.tooltip("Lifecycle")
				.iconDescription("FileChooser.detailsViewIcon")
				.build());
	}
}
