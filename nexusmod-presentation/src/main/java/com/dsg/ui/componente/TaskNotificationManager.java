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


/**
 * Gerenciador de notificações flutuantes exibidas sobre a janela principal.
 *
 * <p>Cria cartões {@link TaskNotification} na camada {@code POPUP_LAYER} do
 * {@code JLayeredPane} da janela, posicionados no canto superior direito e
 * empilhados verticalmente. Cada cartão é removido automaticamente após um
 * tempo de exibição ou quando o usuário clica no botão de fechar; ao remover,
 * a fila é reposicionada. É utilizado pelo {@code AppController} ao consumir
 * eventos {@code NotificacaoEvent}.</p>
 *
 * <p>Todos os métodos devem ser chamados na EDT, pois manipulam componentes
 * Swing e o gerenciador não é sincronizado.</p>
 *
 * @see TaskNotification
 * @see com.dsg.ui.componente.NotificacaoEvent
 */
public class TaskNotificationManager {

    private final Queue<TaskNotification> notificationQueue = new LinkedList<>();
    private final JLayeredPane layeredPane;
    /**
     * Largura fixa de cada cartão de notificação em pixels.
     */
    static final int NOTIFICATION_WIDTH = 340;
    /**
     * Altura mínima de cada cartão de notificação em pixels.
     */
    static final int NOTIFICATION_HEIGHT = 96;
    /**
     * Margem (em pixels) entre as bordas da janela e entre notificações
     * empilhadas.
     */
    static final int MARGIN = 10;

    /**
     * Cria o gerenciador associado ao painel em camadas onde os cartões serão
     * desenhados.
     *
     * @param layeredPane painel em camadas da janela (normalmente o
     *        {@code layeredPane} do {@code JFrame})
     */
    public TaskNotificationManager(JLayeredPane layeredPane) {
        this.layeredPane = layeredPane;
    }

    /**
     * Cria e exibe uma notificação na camada {@code POPUP_LAYER} do painel em
     * camadas, empilhando-a abaixo das já existentes e agendando sua remoção
     * automática (fade-out) com reposicionamento das restantes.
     *
     * <p>Cria componentes Swing (o cartão {@link TaskNotification}) e portanto deve
     * ser executado na EDT — normalmente é chamado indiretamente pelo
     * {@code AppController} ao consumir um {@code NotificacaoEvent}.</p>
     *
     * @param message texto exibido na notificação
     * @param type tipo visual (define cor, ícone e título)
     */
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

    /**
     * Calcula a coordenada vertical para posicionar uma nova notificação abaixo
     * das atualmente enfileiradas.
     *
     * @return posição Y em pixels
     */
    private int nextNotificationY() {
        int y = MARGIN;
        for (TaskNotification panel : notificationQueue) {
            y += panel.getHeight() + MARGIN;
        }
        return y;
    }

    /**
     * Reposiciona todas as notificações da fila em coluna, da parte superior para
     * baixo, após uma remoção.
     */
    private void updateNotificationPositions() {
        int y = MARGIN;
        for (TaskNotification panel : notificationQueue) {
            panel.setLocation(layeredPane.getWidth() - NOTIFICATION_WIDTH - MARGIN, y);
            y += panel.getHeight() + MARGIN;
        }
    }
}

/**
 * Cartão visual de notificação flutuante exibido temporariamente sobre a
 * janela.
 *
 * <p>Desenha um cartão arredondado com barra de acento colorida conforme o
 * {@link TaskNotificationType}, título com ícone, botão de fechar e mensagem
 * com quebra de linha. Ao ser exibido, agenda um {@link Timer} para iniciar o
 * fade-out após {@code DISPLAY_TIME_MS}; durante o fade-out, outro timer reduz
 * gradativamente a opacidade até remover o cartão. Deve ser criado e manipulado
 * na EDT.</p>
 */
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

    /**
     * Monta o cartão de notificação com título, botão de fechar e mensagem,
     * calculando a altura necessária para o texto quebrado em linhas.
     *
     * @param message texto da notificação
     * @param type tipo visual que determina cores, ícone e título
     */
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

    /**
     * Obtém a fonte base do Look &amp; Feel atual para o conteúdo da notificação.
     *
     * @return fonte do rótulo do tema, ou uma fonte sem serifa padrão
     */
    private static Font baseFont() {
        Font font = UIManager.getFont("Label.font");
        return font != null ? font : new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    }

    /**
     * Torna a notificação visível e inicia o temporizador de exibição, que dispara
     * o fade-out após o tempo configurado. Deve ser chamado na EDT.
     *
     * @param onDismiss callback executado ao final do descarte (após o fade ou
     *        fechamento manual)
     */
    public void showNotification(Runnable onDismiss) {
        this.onDismiss = onDismiss;
        setVisible(true);
        dismissTimer = new Timer(DISPLAY_TIME_MS, e -> fadeOut());
        dismissTimer.setRepeats(false);
        dismissTimer.start();
    }

    /**
     * Inicia o temporizador de fade-out, que reduz a opacidade do cartão em passos
     * até chamar {@link #finishDismiss()}. Ignora chamadas duplicadas ou já
     * descartadas.
     */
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

    /**
     * Fecha a notificação imediatamente: interrompe os temporizadores e conclui o
     * descarte.
     */
    private void closeNow() {
        stopTimers();
        finishDismiss();
    }

    /**
     * Finaliza o descarte uma única vez: marca a notificação como descartada,
     * interrompe os temporizadores e invoca o callback {@code onDismiss}.
     */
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

    /**
     * Interrompe os temporizadores de exibição e de fade-out, se existirem.
     */
    private void stopTimers() {
        if (dismissTimer != null) {
            dismissTimer.stop();
        }
        if (fadeTimer != null) {
            fadeTimer.stop();
        }
    }

    /**
     * Retorna a cor de fundo do cartão conforme o tipo de notificação.
     *
     * @param type tipo da notificação (pode ser {@code null})
     * @return cor do cartão
     */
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

    /**
     * Retorna a cor de destaque (barra lateral, título e ícone) conforme o tipo de
     * notificação.
     *
     * @param type tipo da notificação (pode ser {@code null})
     * @return cor de acento
     */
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

    /**
     * Retorna o título textual exibido no cartão conforme o tipo de notificação.
     *
     * @param type tipo da notificação (pode ser {@code null})
     * @return título em português, ou string vazia quando o tipo é nulo/desconhecido
     */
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

    /**
     * Retorna a opacidade atual do cartão (0.0 a 1.0).
     *
     * @return opacidade atual
     */
    public float getOpacity() {
        return opacity;
    }

    /**
     * Define a opacidade do cartão e solicita repintura. Deve ser chamado na EDT.
     *
     * @param opacity novo valor de opacidade
     */
    public void setOpacity(float opacity) {
        this.opacity = opacity;
        repaint();
    }

    /**
     * Desenha o fundo arredondado do cartão com sombra, barra de acento à
     * esquerda e contorno, respeitando a opacidade atual.
     *
     * @param g contexto gráfico
     */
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

    /**
     * Pinta os filhos aplicando a mesma opacidade do cartão e antialiasing de
     * texto, para que o fade-out afete também título, mensagem e botão.
     *
     * @param g contexto gráfico
     */
    @Override
    protected void paintChildren(Graphics g) {
        Graphics2D g2d = (Graphics2D) g.create();
        float alpha = Math.max(0.0f, Math.min(1.0f, opacity));
        g2d.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        super.paintChildren(g2d);
        g2d.dispose();
    }

    /**
     * Botão "X" do cartão de notificação, com realce circular no hover e ação de
     * fechar imediatamente o cartão.
     */
    private static class CloseButton extends JButton {

        private static final long serialVersionUID = -6481278751940318376L;

        /**
         * Cria o botão de fechamento vinculado a uma notificação.
         *
         * @param notification cartão que será fechado ao clicar
         */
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
                /**
                 * Destaca o ícone de fechar quando o mouse entra no botão.
                 *
                 * @param e evento de mouse
                 */
                @Override
                public void mouseEntered(MouseEvent e) {
                    setIcon(AppIcons.get(AppIcon.CLOSE, 12, Color.WHITE));
                }

                /**
                 * Restaura a cor padrão do ícone de fechar quando o mouse sai do botão.
                 *
                 * @param e evento de mouse
                 */
                @Override
                public void mouseExited(MouseEvent e) {
                    setIcon(AppIcons.get(AppIcon.CLOSE, 12, new Color(255, 255, 255, 175)));
                }
            });
        }

        /**
         * Desenha o realce circular de hover quando o mouse está sobre o botão
         * e delega a pintura ao botão.
         *
         * @param g contexto gráfico
         */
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
