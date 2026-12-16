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

public class LabelWithBadge extends JLabel {

    private static final long serialVersionUID = 466826492835743808L;
    private static final int BADGE_SIZE = 13;
    private static final int BADGE_OVERFLOW = 6;

    private final int iconWidth;
    private final int iconHeight;
    private int badgeNumber;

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

    public void setBadgeNumber(int badgeNumber) {
        this.badgeNumber = badgeNumber;
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(iconWidth + BADGE_OVERFLOW, Math.max(iconHeight, BADGE_SIZE));
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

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