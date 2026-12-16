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

class AppIconsTest {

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
