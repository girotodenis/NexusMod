package com.dsg.ui.util;

import java.awt.Color;

/**
 * Utilitários estáticos para manipulação de cores na camada de apresentação
 * Swing.
 *
 * <p>Concentra operações simples e sem estado usadas para derivar variações de
 * cores do Look &amp; Feel atual (bordas, fundos e realces), mantendo a UI
 * coerente com o tema ativo.</p>
 */
public class UIUtils {

	/**
	 * Clona a cor informada somando um incremento fixo aos canais vermelho, verde e
	 * azul, com saturação em 255 (o limite inferior não é validado, portanto
	 * incremente valores negativos com cautela).
	 *
	 * <p>Usado, por exemplo, para escurecer o fundo padrão e criar bordas sutis no
	 * {@link com.dsg.ui.componente.ContentHost}.</p>
	 *
	 * @param color cor base (não nula)
	 * @param increment valor somado a cada canal RGB (pode ser negativo)
	 * @return nova {@link Color} resultante; a cor original não é modificada
	 * @throws NullPointerException se {@code color} for {@code null}
	 */
	public static Color ajustColor(Color color, int increment) {

        // Obtém os valores RGB
        int red = color.getRed();
        int green = color.getGreen();
        int blue = color.getBlue();

        // Soma o valor ao RGB, limitando entre 0 e 255
        red = Math.min(255, red + increment);
        green = Math.min(255, green + increment);
        blue = Math.min(255, blue + increment);

        // Cria uma nova cor com os novos valores RGB
        return new Color(red, green, blue);
    }
}
