package com.dsg.ui.icons;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;

import javax.swing.Icon;
import javax.swing.UIManager;

import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Fábrica de ícones vetoriais da base do aplicativo.
 */
public final class AppIcons {

    private AppIcons() {
    }

    public static Icon get(AppIcon icon) {
        return get(icon, 16);
    }

    public static Icon get(AppIcon icon, int size) {
        return get(icon, size, null);
    }

    public static Icon get(AppIcon icon, int size, Color color) {
        if (icon == null) {
            throw new IllegalArgumentException("icon não pode ser nulo");
        }
        return new ScaledAppIcon(icon, Math.max(1, size), color);
    }

    public static Icon notification(TaskNotificationType type, int size, Color color) {
        return get(forNotification(type), size, color);
    }

    public static AppIcon forNotification(TaskNotificationType type) {
        if (type == null) {
            return AppIcon.INFO;
        }
        return switch (type) {
            case SUCCESS -> AppIcon.SUCCESS;
            case INFO -> AppIcon.INFO;
            case QUESTION -> AppIcon.QUESTION;
            case WARN -> AppIcon.WARNING;
            case ERROR -> AppIcon.ERROR;
        };
    }

    private static final class ScaledAppIcon implements Icon {

        private final AppIcon icon;
        private final int size;
        private final Color color;

        private ScaledAppIcon(AppIcon icon, int size, Color color) {
            this.icon = icon;
            this.size = size;
            this.color = color;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Color paintColor = color != null ? color : UIManager.getColor("Label.foreground");
            if (paintColor == null) {
                paintColor = Color.GRAY;
            }
            Graphics2D g2d = (Graphics2D) g.create();
            g2d.translate(x, y);
            icon.paint(g2d, size, paintColor);
            g2d.dispose();
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }
    }
}
