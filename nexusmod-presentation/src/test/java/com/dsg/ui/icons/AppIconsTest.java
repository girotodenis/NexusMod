package com.dsg.ui.icons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.swing.Icon;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.ui.TaskNotificationType;

/**
 * Testes de unidade da fábrica de ícones {@link AppIcons}.
 * <p>
 * Garante que todos os ícones da enumeração {@link AppIcon} são renderizados no
 * tamanho solicitado com pixels visíveis, e que os tipos de notificação são
 * mapeados corretamente para ícones.
 */
class AppIconsTest {


    /**
     * Verifica que todos os ícones são pintados no tamanho pedido.
     * <p>
     * Para cada constante de {@link AppIcon}, obtém o ícone renderizado com
     * 24 pixels e cor branca, confere as dimensões e pinta o ícone em uma imagem
     * com transparência. Resultado esperado: largura e altura iguais a 24 e ao
     * menos um pixel com canal alfa não nulo para cada ícone.
     */
    @Test
    void everyAppIconPaintsAtRequestedSize() {
        for (AppIcon icon : AppIcon.values()) {
            Icon rendered = AppIcons.get(icon, 24, Color.WHITE);
            assertEquals(24, rendered.getIconWidth(), icon.name());
            assertEquals(24, rendered.getIconHeight(), icon.name());

            BufferedImage image = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            rendered.paintIcon(null, g, 0, 0);
            g.dispose();

            assertTrue(hasVisiblePixels(image), "Ícone não desenhou nada: " + icon.name());
        }
    }

    /**
     * Verifica o mapeamento de tipos de notificação para ícones.
     * <p>
     * Para cada valor de {@link TaskNotificationType}, obtém o {@link AppIcon}
     * correspondente e renderiza o ícone de notificação com 20 pixels. Resultado
     * esperado: o ícone não é nulo, as dimensões são 20x20 e {@code null} é
     * mapeado para {@link AppIcon#INFO}.
     */
    @Test
    void notificationTypesMapToIcons() {
        for (TaskNotificationType type : TaskNotificationType.values()) {
            AppIcon icon = AppIcons.forNotification(type);
            assertNotNull(icon, type.name());
            Icon rendered = AppIcons.notification(type, 20, Color.WHITE);
            assertEquals(20, rendered.getIconWidth(), type.name());
            assertEquals(20, rendered.getIconHeight(), type.name());
        }
        assertEquals(AppIcon.INFO, AppIcons.forNotification(null));
    }

    /**
     * Verifica se a imagem possui ao menos um pixel visível.
     * @param image imagem a inspecionar
     * @return {@code true} se existir algum pixel com canal alfa diferente de zero
     */
    private static boolean hasVisiblePixels(BufferedImage image) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) != 0) {
                    return true;
                }
            }
        }
        return false;
    }
}
