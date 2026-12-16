package com.dsg.ui.componente;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.Icon;

import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;

/**
 * Decorador de {@link Icon} que desenha o ícone original redimensionado para
 * largura e altura fixas.
 *
 * <p>Útil para uniformizar ícones de origens diversas (recursos do tema,
 * imagens de plugins e ícones vetoriais internos) em componentes como o
 * {@link LabelWithBadge} e menus laterais. Se o ícone original for nulo ou
 * possuir dimensões inválidas, é substituído pelo ícone padrão de arquivo de
 * {@link AppIcons}. O redimensionamento ocorre somente na pintura, sem
 * alterar o ícone original.</p>
 *
 * @see AppIcons
 * @see AppIcon
 */
public class ResizableIcon implements Icon {
    private final Icon originalIcon;
    private final int width;
    private final int height;

    /**
     * Cria um ícone redimensionável.
     *
     * <p>As dimensões são forçadas para no mínimo 1 pixel. Caso {@code originalIcon}
     * seja nulo ou tenha largura/altura não positivas, utiliza-se o ícone
     * {@link AppIcon#FILE} do conjunto interno como substituto.</p>
     *
     * @param originalIcon ícone base a ser escalado (pode ser {@code null})
     * @param width largura final desejada em pixels (mínimo 1)
     * @param height altura final desejada em pixels (mínimo 1)
     */
    public ResizableIcon(Icon originalIcon, int width, int height) {
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        if (originalIcon == null || originalIcon.getIconWidth() <= 0 || originalIcon.getIconHeight() <= 0) {
            this.originalIcon = AppIcons.get(AppIcon.FILE, Math.max(this.width, this.height));
        } else {
            this.originalIcon = originalIcon;
        }
    }

    /**
     * Desenha o ícone original escalado para as dimensões configuradas.
     *
     * <p>Cria uma cópia do contexto gráfico com interpolação bilinear e
     * antialiasing, translada para {@code (x, y)} e aplica escala proporcional às
     * dimensões do ícone original antes de delegar a pintura. A cópia é sempre
     * descartada, preservando o estado gráfico do chamador. Executado na EDT
     * durante a pintura do componente.</p>
     *
     * @param c componente que está sendo pintado (pode ser {@code null})
     * @param g contexto gráfico corrente
     * @param x coordenada horizontal de destino
     * @param y coordenada vertical de destino
     */
    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        // Redimensiona o ícone ao desenhá-lo
        Graphics2D g2d = (Graphics2D) g.create();
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Desenha o ícone redimensionado
        g2d.translate(x, y);
        g2d.scale((double) width / originalIcon.getIconWidth(), (double) height / originalIcon.getIconHeight());
        originalIcon.paintIcon(c, g2d, 0, 0);
        g2d.dispose();
    }

    /**
     * Retorna a largura fixa configurada para o ícone.
     *
     * @return largura em pixels (mínimo 1)
     */
    @Override
    public int getIconWidth() {
        return width;
    }

    /**
     * Retorna a altura fixa configurada para o ícone.
     *
     * @return altura em pixels (mínimo 1)
     */
    @Override
    public int getIconHeight() {
        return height;
    }


}
