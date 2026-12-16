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
 *
 * <p>Converte os ícones do catálogo {@link AppIcon} em implementações de
 * {@link Icon} prontas para uso em componentes Swing, sempre redimensionadas
 * para um tamanho específico. A fábrica também mapeia tipos de notificação
 * ({@link TaskNotificationType}) para ícones apropriados, permitindo que
 * diálogos, toasts e o gerenciador de notificações usem uma representação
 * consistente.</p>
 *
 * <p>Os ícones são pintados de forma vetorial por
 * {@link AppIcon#paint(Graphics2D, float, Color)}; quando nenhuma cor é
 * informada, usa-se a cor de primeiro plano do Look &amp; Feel vigente
 * ({@code UIManager.getColor("Label.foreground")}), com fallback para
 * {@link Color#GRAY}. A criação dos ícones é leve, mas o {@code paintIcon}
 * deve sempre executar na EDT.</p>
 *
 * @see AppIcon
 * @see TaskNotificationType
 */
public final class AppIcons {

    /**
     * Construtor privado para impedir instanciação de classe utilitária.
     */
    private AppIcons() {
    }

    /**
     * Cria o ícone vetorial em tamanho padrão de 16 pixels, herdando a cor de
     * primeiro plano do tema.
     *
     * @param icon ícone lógico a renderizar
     * @return {@link Icon} pronto para uso em componentes Swing
     * @throws IllegalArgumentException se {@code icon} for {@code null}
     */
    public static Icon get(AppIcon icon) {
        return get(icon, 16);
    }

    /**
     * Cria o ícone vetorial no tamanho informado, herdando a cor de primeiro
     * plano do tema.
     *
     * @param icon ícone lógico a renderizar
     * @param size tamanho desejado em pixels (mínimo forçado para 1)
     * @return {@link Icon} pronto para uso
     * @throws IllegalArgumentException se {@code icon} for {@code null}
     */
    public static Icon get(AppIcon icon, int size) {
        return get(icon, size, null);
    }

    /**
     * Cria o ícone vetorial com tamanho e cor explícitos.
     *
     * @param icon ícone lógico a renderizar
     * @param size tamanho em pixels; valores menores que 1 são ajustados para 1
     * @param color cor de traço; se {@code null}, usa a cor do tema
     * @return {@link Icon} pronto para uso
     * @throws IllegalArgumentException se {@code icon} for {@code null}
     */
    public static Icon get(AppIcon icon, int size, Color color) {
        if (icon == null) {
            throw new IllegalArgumentException("icon não pode ser nulo");
        }
        return new ScaledAppIcon(icon, Math.max(1, size), color);
    }

    /**
     * Cria o ícone correspondente a um tipo de notificação de tarefa.
     *
     * @param type tipo da notificação (SUCCESS, INFO, QUESTION, WARN, ERROR)
     * @param size tamanho em pixels
     * @param color cor do traço; {@code null} herda a cor do tema
     * @return {@link Icon} correspondente ao tipo
     */
    public static Icon notification(TaskNotificationType type, int size, Color color) {
        return get(forNotification(type), size, color);
    }

    /**
     * Converte um tipo de notificação no ícone lógico correspondente.
     *
     * @param type tipo de notificação; {@code null} resulta em
     *             {@link AppIcon#INFO}
     * @return ícone lógico associado
     */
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

    /**
     * Implementação de {@link Icon} que delega a pintura ao ícone vetorial
     * {@link AppIcon}, aplicando tamanho fixo e cor opcional.
     */
    private static final class ScaledAppIcon implements Icon {

        /** Ícone lógico a ser desenhado. */
        private final AppIcon icon;
        /** Lado do ícone em pixels. */
        private final int size;
        /** Cor fixa do traço ou {@code null} para usar o tema. */
        private final Color color;

        /**
         * Cria o ícone escalado.
         *
         * @param icon ícone lógico
         * @param size tamanho em pixels
         * @param color cor do traço ou {@code null}
         */
        private ScaledAppIcon(AppIcon icon, int size, Color color) {
            this.icon = icon;
            this.size = size;
            this.color = color;
        }

        /**
         * Desenha o ícone vetorial no ponto informado, usando uma cópia do
         * contexto gráfico para não vazar transformações/estado.
         *
         * @param c componente que está pintando (pode ser {@code null})
         * @param g contexto gráfico fornecido pelo Swing
         * @param x coordenada horizontal inicial
         * @param y coordenada vertical inicial
         */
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

        /**
         * Retorna a largura do ícone.
         *
         * @return largura em pixels
         */
        @Override
        public int getIconWidth() {
            return size;
        }

        /**
         * Retorna a altura do ícone.
         *
         * @return altura em pixels
         */
        @Override
        public int getIconHeight() {
            return size;
        }
    }
}
