package com.dsg.ui.componente;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.SwingConstants;

/**
 * Rótulo de ícone que desenha um contador (badge) vermelho arredondado no canto
 * superior direito, utilizado nos itens do {@link CustomSideMenu} para indicar
 * notificações não lidas.
 *
 * <p>O ícone é forçado a um tamanho fixo via {@link ResizableIcon}; o badge é
 * pintado sobre o componente somente quando {@code badgeNumber &gt; 0}, com
 * valores acima de 99 truncados visualmente para {@code "99+"}. Os contadores
 * são atualizados por eventos {@code MenuItemBadgeChanged} na EDT. O componente
 * não é opaco, permitindo que o fundo de destaque do item de menu apareça por
 * trás.</p>
 */
public class LabelWithBadge extends JLabel {

    private static final long serialVersionUID = 466826492835743808L;
    private static final int BADGE_SIZE = 13;
    private static final int BADGE_OVERFLOW = 6;

    /** Largura em pixels reservada para o ícone. */
    private final int iconWidth;
    /** Altura em pixels reservada para o ícone. */
    private final int iconHeight;
    /** Número exibido na badge; zero oculta o indicador. */
    private int badgeNumber;

    /**
     * Cria um rótulo com ícone redimensionado e contador inicial.
     *
     * @param icon ícone exibido à esquerda (pode ser {@code null}; o
     *        {@link ResizableIcon} aplica o ícone padrão de arquivo)
     * @param badgeNumber valor inicial do badge; valores menores ou iguais a zero
     *        ocultam o badge
     * @param width largura do ícone em pixels (mínimo 1)
     * @param height altura do ícone em pixels (mínimo 1)
     */
    public LabelWithBadge(Icon icon, int badgeNumber, int width, int height) {
        super(new ResizableIcon(icon, width, height));
        this.iconWidth = Math.max(1, width);
        this.iconHeight = Math.max(1, height);
        this.badgeNumber = badgeNumber;
        setIconTextGap(0);
        setHorizontalAlignment(SwingConstants.LEFT);
        setVerticalAlignment(SwingConstants.CENTER);
        setOpaque(false);
    }

    /**
     * Atualiza o número exibido no badge e repinta o componente. Deve ser chamado
     * na EDT.
     *
     * @param badgeNumber novo valor do badge; valores {@code <= 0} ocultam o badge
     */
    public void setBadgeNumber(int badgeNumber) {
        this.badgeNumber = badgeNumber;
        repaint();
    }

    /**
     * Retorna o tamanho preferido do rótulo, reservando espaço adicional à direita
     * para o badge não ser cortado e garantindo ao menos a altura do badge.
     *
     * @return dimensão preferida calculada a partir do ícone e do badge
     */
    @Override
    public Dimension getPreferredSize() {
        return new Dimension(iconWidth + BADGE_OVERFLOW, Math.max(iconHeight, BADGE_SIZE));
    }

    /**
     * Retorna o tamanho mínimo, igual ao tamanho preferido.
     *
     * @return dimensão mínima do rótulo
     */
    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    /**
     * Retorna o tamanho máximo, igual ao tamanho preferido, impedindo que o
     * {@link javax.swing.BoxLayout} estique horizontalmente o ícone no menu lateral.
     *
     * @return dimensão máxima do rótulo
     */
    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    /**
     * Pinta o ícone (via superclasse) e, quando houver badge ativo, desenha o
     * badge arredondado com o número centralizado no canto superior direito do
     * ícone.
     *
     * @param g contexto gráfico fornecido pelo Swing
     */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);

        if (badgeNumber <= 0) {
            return;
        }

        Graphics2D g2d = (Graphics2D) g.create();
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        String numberString = badgeNumber > 99 ? "99+" : String.valueOf(badgeNumber);
        int badgeWidth = Math.min(getWidth(), Math.max(BADGE_SIZE, 9 + numberString.length() * 5));
        int iconX = iconX();
        int badgeX = Math.max(0, iconX + iconWidth + BADGE_OVERFLOW - badgeWidth);
        int badgeY = 0;

        g2d.setColor(new Color(0xD92D20));
        g2d.fillRoundRect(badgeX, badgeY, badgeWidth, BADGE_SIZE, BADGE_SIZE, BADGE_SIZE);

        g2d.setColor(Color.WHITE);
        Font font = getFont() != null ? getFont() : new Font(Font.SANS_SERIF, Font.BOLD, 8);
        g2d.setFont(font.deriveFont(Font.BOLD, 8f));
        FontMetrics fm = g2d.getFontMetrics();
        int textX = badgeX + (badgeWidth - fm.stringWidth(numberString)) / 2;
        int textY = badgeY + ((BADGE_SIZE - fm.getHeight()) / 2) + fm.getAscent();
        g2d.drawString(numberString, textX, textY);
        g2d.dispose();
    }

    /**
     * Calcula a coordenada horizontal em que o ícone é desenhado, considerando o
     * alinhamento horizontal configurado ({@code LEFT}, {@code CENTER} ou
     * {@code RIGHT}) e as margens do rótulo.
     *
     * @return posição X do ícone em pixels
     */
    private int iconX() {
        int available = getWidth() - getInsets().left - getInsets().right;
        int alignment = getHorizontalAlignment();
        if (alignment == SwingConstants.CENTER) {
            return getInsets().left + Math.max(0, (available - iconWidth) / 2);
        }
        if (alignment == SwingConstants.RIGHT) {
            return Math.max(0, getWidth() - getInsets().right - iconWidth);
        }
        return getInsets().left;
    }
}