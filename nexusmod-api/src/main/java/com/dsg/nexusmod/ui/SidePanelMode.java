package com.dsg.nexusmod.ui;

/**
 * Modo de exibição de um painel lateral contribuído por plugin.
 *
 * <p>Usado em {@link SidePanelDefinition} para indicar como o painel se
 * comporta em relação à área central da aplicação.</p>
 *
 * @see SidePanelDefinition
 */
public enum SidePanelMode {

	/**
	 * Painel ao lado do conteúdo central, encolhendo/redimensionando a área
	 * central.
	 */
	DOCKED,

	/**
	 * Painel ancorado à direita, flutuando por cima do conteúdo central sem
	 * redimensioná-lo.
	 */
	OVERLAY
}
