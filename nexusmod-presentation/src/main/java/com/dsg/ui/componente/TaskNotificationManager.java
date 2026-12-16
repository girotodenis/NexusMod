package com.dsg.ui.componente;


import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.LinkedList;
import java.util.Queue;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.UIManager;

import com.dsg.nexusmod.ui.TaskNotificationType;
import com.dsg.ui.icons.AppIcon;
import com.dsg.ui.icons.AppIcons;


// Gerenciador de notificações
public class TaskNotificationManager {

    private final Queue<TaskNotification> notificationQueue = new LinkedList<>();
    private final JLayeredPane layeredPane;
    static final int NOTIFICATION_WIDTH = 340;
    static final int NOTIFICATION_HEIGHT = 96;
    static final int MARGIN = 10;

    public TaskNotificationManager(JLayeredPane layeredPane) {
        this.layeredPane = layeredPane;
    }

    public void addNotification(String message, TaskNotificationType type) {
        TaskNotification notification = new TaskNotification(message, type);
        notification.setLocation(
                layeredPane.getWidth() - NOTIFICATION_WIDTH - MARGIN,
                nextNotificationY()
        );

        // Adicionar ao painel e à fila
        layeredPane.add(notification, JLayeredPane.POPUP_LAYER);
        notificationQueue.add(notification);

        // Mostrar notificação e configurar para desaparecer
        notification.showNotification(() -> {
            layeredPane.remove(notification);
            notificationQueue.remove(notification);
            updateNotificationPositions();
            layeredPane.revalidate();
            layeredPane.repaint();
        });
    }

    private int nextNotificationY() {
        int y = MARGIN;
        for (TaskNotification panel : notificationQueue) {
            y += panel.getHeight() + MARGIN;
        }
        return y;
    }

    private void updateNotificationPositions() {
        int y = MARGIN;
        for (TaskNotification panel : notificationQueue) {
            panel.setLocation(layeredPane.getWidth() - NOTIFICATION_WIDTH - MARGIN, y);
            y += panel.getHeight() + MARGIN;
        }
    }
}

class TaskNotification extends JPanel {

    private static final long serialVersionUID = 8029345727070346688L;
    private static final int CORNER_RADIUS = 18;
    private static final int DISPLAY_TIME_MS = 7000;
    private static final int FADE_STEP_MS = 30;
    private static final float FADE_STEP = 0.06f;

    private final Color accentColor;
    private final Color cardColor;
    private Timer dismissTimer;
    private Timer fadeTimer;
    private Runnable onDismiss;
    private boolean dismissed;
    private float opacity = 1.0f;

    public TaskNotification(String message, TaskNotificationType type) {
        accentColor = getAccentColor(type);
        cardColor = getCardColor(type);
        setOpaque(false);
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 19, 14, 10));

        JLabel titleLabel = new JLabel(getTitulo(type),
                AppIcons.notification(type, 24, accentColor), SwingConstants.LEFT);
        titleLabel.setFont(baseFont().deriveFont(Font.BOLD, 14f));
        titleLabel.setIconTextGap(8);
        titleLabel.setForeground(accentColor);

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(titleLabel, BorderLayout.CENTER);
        header.add(new CloseButton(this), BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JTextArea messageText = new JTextArea(message);
        messageText.setFont(baseFont().deriveFont(Font.PLAIN, 14f));
        messageText.setEditable(false);
        messageText.setWrapStyleWord(true);
        messageText.setLineWrap(true);
        messageText.setOpaque(false);
        messageText.setFocusable(false);
        messageText.setForeground(new Color(242, 244, 247));
        messageText.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
        add(messageText, BorderLayout.CENTER);

        int textWidth = TaskNotificationManager.NOTIFICATION_WIDTH - 19 - 10 - 4;
        messageText.setSize(new Dimension(textWidth, Short.MAX_VALUE));
        int textHeight = messageText.getPreferredSize().height;
        int headerHeight = header.getPreferredSize().height;
        int notificationHeight = Math.max(
                TaskNotificationManager.NOTIFICATION_HEIGHT,
                12 + headerHeight + 8 + textHeight + 14
        );
        setPreferredSize(new Dimension(TaskNotificationManager.NOTIFICATION_WIDTH, notificationHeight));
        setSize(TaskNotificationManager.NOTIFICATION_WIDTH, notificationHeight);
    }

    private static Font baseFont() {
        Font font = UIManager.getFont("Label.font");
        return font != null ? font : new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    }

    public void showNotification(Runnable onDismiss) {
        this.onDismiss = onDismiss;
        setVisible(true);
        dismissTimer = new Timer(DISPLAY_TIME_MS, e -> fadeOut());
        dismissTimer.setRepeats(false);
        dismissTimer.start();
    }

    private void fadeOut() {
        if (dismissed || fadeTimer != null) {
            return;
        }
        fadeTimer = new Timer(FADE_STEP_MS, e -> {
            float opacity = getOpacity();
            if (opacity > FADE_STEP) {
                setOpacity(opacity - FADE_STEP);
            } else {
                finishDismiss();
            }
        });
        fadeTimer.start();
    }

    private void closeNow() {
        stopTimers();
        finishDismiss();
    }

    private void finishDismiss() {
        if (dismissed) {
            return;
        }
        dismissed = true;
        stopTimers();
        if (onDismiss != null) {
            onDismiss.run();
        }
    }

    private void stopTimers() {
        if (dismissTimer != null) {
            dismissTimer.stop();
        }
        if (fadeTimer != null) {
            fadeTimer.stop();
        }
    }

    private Color getCardColor(TaskNotificationType type) {
        if (type == null) {
            return new Color(48, 52, 60, 215);
        }
        switch (type) {
            case SUCCESS:
                return new Color(24, 84, 58, 215);
            case INFO:
                return new Color(28, 68, 104, 215);
            case QUESTION:
                return new Color(60, 52, 112, 215);
            case WARN:
                return new Color(88, 66, 24, 215);
            case ERROR:
                return new Color(98, 38, 38, 215);
            default:
                return new Color(48, 52, 60, 215);
        }
    }

    private Color getAccentColor(TaskNotificationType type) {
        if (type == null) {
            return new Color(200, 205, 215);
        }
        switch (type) {
            case SUCCESS:
                return new Color(96, 220, 150);
            case INFO:
                return new Color(98, 176, 245);
            case QUESTION:
                return new Color(168, 156, 245);
            case WARN:
                return new Color(250, 198, 82);
            case ERROR:
                return new Color(255, 118, 118);
            default:
                return new Color(200, 205, 215);
        }
    }

    private String getTitulo(TaskNotificationType type) {
        if (type == null) {
            return "";
        }
        switch (type) {
            case SUCCESS:
                return "Sucesso";
            case INFO:
                return "Informação";
            case QUESTION:
                return "Pergunta";
            case WARN:
                return "Alerta";
            case ERROR:
                return "Erro";
            default:
                return "";
        }
    }

    public float getOpacity() {
        return opacity;
    }

    public void setOpacity(float opacity) {
        this.opacity = opacity;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2d = (Graphics2D) g.create();
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        float alpha = Math.max(0.0f, Math.min(1.0f, opacity));
        g2d.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

        float width = getWidth() - 1f;
        float height = getHeight() - 4f;
        Shape card = new RoundRectangle2D.Float(0, 1, width, height, CORNER_RADIUS, CORNER_RADIUS);

        g2d.setColor(new Color(0, 0, 0, 60));
        g2d.fill(new RoundRectangle2D.Float(0, 4, width, height, CORNER_RADIUS, CORNER_RADIUS));

        g2d.setColor(cardColor);
        g2d.fill(card);

        Shape previousClip = g2d.getClip();
        g2d.clip(card);
        g2d.setColor(accentColor);
        g2d.fillRect(0, 0, 5, getHeight());
        g2d.setClip(previousClip);

        g2d.setStroke(new BasicStroke(1f));
        g2d.setColor(new Color(accentColor.getRed(), accentColor.getGreen(), accentColor.getBlue(), 120));
        g2d.draw(card);

        g2d.dispose();
    }

    @Override
    protected void paintChildren(Graphics g) {
        Graphics2D g2d = (Graphics2D) g.create();
        float alpha = Math.max(0.0f, Math.min(1.0f, opacity));
        g2d.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        super.paintChildren(g2d);
        g2d.dispose();
    }

    private static class CloseButton extends JButton {

        private static final long serialVersionUID = -6481278751940318376L;

        CloseButton(TaskNotification notification) {
            super();
            setIcon(AppIcons.get(AppIcon.CLOSE, 12, new Color(255, 255, 255, 175)));
            setToolTipText("Fechar");
            getAccessibleContext().setAccessibleName("Fechar notificação");
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFocusable(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(24, 24));
            setMargin(new Insets(0, 0, 0, 0));
            addActionListener(e -> notification.closeNow());
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    setIcon(AppIcons.get(AppIcon.CLOSE, 12, Color.WHITE));
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    setIcon(AppIcons.get(AppIcon.CLOSE, 12, new Color(255, 255, 255, 175)));
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (getModel().isRollover()) {
                Graphics2D g2d = (Graphics2D) g.create();
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2d.setColor(new Color(255, 255, 255, 45));
                g2d.fillOval(1, 1, getWidth() - 2, getHeight() - 2);
                g2d.dispose();
            }
            super.paintComponent(g);
        }
    }
}
