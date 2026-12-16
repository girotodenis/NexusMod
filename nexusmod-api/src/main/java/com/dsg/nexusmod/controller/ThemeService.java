package com.dsg.nexusmod.controller;

/**
 * Segregação da aplicação do tema salvo.
 *
 * <p>Permite que plugins solicitem ao host a reaplicação do tema persistido,
 * sem conhecer detalhes de FlatLaf, UIManager ou da camada de apresentação.
 * Faz parte de {@link UiHost}.</p>
 */
public interface ThemeService {

	/**
	 * Aplica o tema atualmente salvo nas configurações da aplicação.
	 *
	 * <p>A implementação padrão não faz nada. Na implementação real, a troca de
	 * tema deve ocorrer na thread de interface (EDT), pois altera o UIManager e
	 * componentes Swing. Efeitos colaterais típicos incluem redesenho da janela
	 * e atualização de ícones/cores.</p>
	 */
	default void applySavedTheme() {
	}
}
