package com.dsg.ui.icons;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Ícones vetoriais da base, desenhados em qualquer tamanho sem perder nitidez.
 */
public enum AppIcon {
    SUCCESS(AppIcon::drawSuccess),
    INFO(AppIcon::drawInfo),
    QUESTION(AppIcon::drawQuestion),
    WARNING(AppIcon::drawWarning),
    ERROR(AppIcon::drawError),
    CLOSE(AppIcon::drawClose),
    SETTINGS(AppIcon::drawSettings),
    PLUGINS(AppIcon::drawPlugins),
    UPDATE(AppIcon::drawUpdate),
    DOWNLOAD(AppIcon::drawDownload),
    LOGS(AppIcon::drawLogs),
    ADD(AppIcon::drawAdd),
    EDIT(AppIcon::drawEdit),
    DELETE(AppIcon::drawDelete),
    SEARCH(AppIcon::drawSearch),
    FOLDER(AppIcon::drawFolder),
    FILE(AppIcon::drawFile),
    MENU(AppIcon::drawMenu),
    SIDEBAR_COLLAPSE(AppIcon::drawSidebarCollapse),
    SIDEBAR_EXPAND(AppIcon::drawSidebarExpand),
    CHEVRON_DOWN(AppIcon::drawChevronDown),
    CHEVRON_UP(AppIcon::drawChevronUp),
    CHEVRON_LEFT(AppIcon::drawChevronLeft),
    CHEVRON_RIGHT(AppIcon::drawChevronRight),
    HOME(AppIcon::drawHome),
    BELL(AppIcon::drawBell);

    @FunctionalInterface
    private interface Renderer {
        void paint(Graphics2D g, float size, Color color);
    }

    private final Renderer renderer;

    AppIcon(Renderer renderer) {
        this.renderer = renderer;
    }

    public void paint(Graphics2D g, float size, Color color) {
        renderer.paint(g, size, color);
    }

    private static void setup(Graphics2D g, float size, Color color) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(color);
        g.setStroke(new BasicStroke(
                Math.max(1.2f, size * 0.085f),
                BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
    }

    private static void ring(Graphics2D g, float size) {
        float inset = size * 0.10f;
        g.draw(new Ellipse2D.Float(inset, inset, size - inset * 2, size - inset * 2));
    }

    private static void line(Graphics2D g, float size, float x1, float y1, float x2, float y2) {
        g.draw(new Line2D.Float(x1 * size, y1 * size, x2 * size, y2 * size));
    }

    private static void dot(Graphics2D g, float size, float cx, float cy, float radius) {
        g.fill(new Ellipse2D.Float(
                (cx - radius) * size,
                (cy - radius) * size,
                radius * 2 * size,
                radius * 2 * size));
    }

    private static void arrowHead(Graphics2D g, float size, float tipX, float tipY, float dirX, float dirY, float length) {
        float baseX = tipX - dirX * length;
        float baseY = tipY - dirY * length;
        float perpX = -dirY * length * 0.65f;
        float perpY = dirX * length * 0.65f;
        line(g, size, tipX, tipY, baseX + perpX, baseY + perpY);
        line(g, size, tipX, tipY, baseX - perpX, baseY - perpY);
    }

    private static void drawSuccess(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        ring(g, s);
        Path2D.Float check = new Path2D.Float();
        check.moveTo(0.30 * s, 0.52 * s);
        check.lineTo(0.44 * s, 0.66 * s);
        check.lineTo(0.72 * s, 0.35 * s);
        g.draw(check);
    }

    private static void drawInfo(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        ring(g, s);
        dot(g, s, 0.5f, 0.32f, 0.055f);
        line(g, s, 0.5f, 0.45f, 0.5f, 0.72f);
    }

    private static void drawQuestion(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        ring(g, s);
        Path2D.Float hook = new Path2D.Float();
        hook.moveTo(0.36 * s, 0.40 * s);
        hook.curveTo(0.36 * s, 0.23 * s, 0.64 * s, 0.23 * s, 0.64 * s, 0.41 * s);
        hook.curveTo(0.64 * s, 0.53 * s, 0.50 * s, 0.53 * s, 0.50 * s, 0.63 * s);
        g.draw(hook);
        dot(g, s, 0.5f, 0.73f, 0.05f);
    }

    private static void drawWarning(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        Path2D.Float triangle = new Path2D.Float();
        triangle.moveTo(0.5 * s, 0.11 * s);
        triangle.lineTo(0.91 * s, 0.86 * s);
        triangle.lineTo(0.09 * s, 0.86 * s);
        triangle.closePath();
        g.draw(triangle);
        line(g, s, 0.5f, 0.38f, 0.5f, 0.59f);
        dot(g, s, 0.5f, 0.72f, 0.048f);
    }

    private static void drawError(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        ring(g, s);
        line(g, s, 0.34f, 0.34f, 0.66f, 0.66f);
        line(g, s, 0.66f, 0.34f, 0.34f, 0.66f);
    }

    private static void drawClose(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.24f, 0.24f, 0.76f, 0.76f);
        line(g, s, 0.76f, 0.24f, 0.24f, 0.76f);
    }

    private static void drawSettings(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        float cx = s / 2f;
        float cy = s / 2f;
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            float x1 = cx + (float) (Math.cos(angle) * s * 0.30f);
            float y1 = cy + (float) (Math.sin(angle) * s * 0.30f);
            float x2 = cx + (float) (Math.cos(angle) * s * 0.44f);
            float y2 = cy + (float) (Math.sin(angle) * s * 0.44f);
            g.draw(new Line2D.Float(x1, y1, x2, y2));
        }
        g.draw(new Ellipse2D.Float(cx - s * 0.29f, cy - s * 0.29f, s * 0.58f, s * 0.58f));
        g.draw(new Ellipse2D.Float(cx - s * 0.10f, cy - s * 0.10f, s * 0.20f, s * 0.20f));
    }

    private static void drawPlugins(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.36f, 0.08f, 0.36f, 0.30f);
        line(g, s, 0.64f, 0.08f, 0.64f, 0.30f);
        g.draw(new RoundRectangle2D.Float(0.25f * s, 0.30f * s, 0.50f * s, 0.30f * s, 0.12f * s, 0.12f * s));
        line(g, s, 0.5f, 0.60f, 0.5f, 0.86f);
    }

    private static void drawUpdate(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        float cx = 0.5f * s;
        float cy = 0.5f * s;
        float radius = 0.33f * s;
        g.draw(new Arc2D.Float(cx - radius, cy - radius, radius * 2, radius * 2, 50, 275, Arc2D.OPEN));
        double endAngle = Math.toRadians(325);
        float tipX = cx + (float) (Math.cos(endAngle) * radius);
        float tipY = cy - (float) (Math.sin(endAngle) * radius);
        float dirX = (float) -Math.sin(endAngle);
        float dirY = (float) -Math.cos(endAngle);
        arrowHead(g, s, tipX, tipY, dirX, dirY, 0.20f * s);
    }

    private static void drawDownload(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.5f, 0.12f, 0.5f, 0.66f);
        line(g, s, 0.30f, 0.47f, 0.5f, 0.67f);
        line(g, s, 0.70f, 0.47f, 0.5f, 0.67f);
        line(g, s, 0.18f, 0.86f, 0.82f, 0.86f);
    }

    private static void drawLogs(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        g.draw(new RoundRectangle2D.Float(0.24f * s, 0.10f * s, 0.52f * s, 0.80f * s, 0.08f * s, 0.08f * s));
        line(g, s, 0.36f, 0.34f, 0.64f, 0.34f);
        line(g, s, 0.36f, 0.50f, 0.64f, 0.50f);
        line(g, s, 0.36f, 0.66f, 0.56f, 0.66f);
    }

    private static void drawAdd(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.5f, 0.18f, 0.5f, 0.82f);
        line(g, s, 0.18f, 0.5f, 0.82f, 0.5f);
    }

    private static void drawEdit(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        Path2D.Float pencil = new Path2D.Float();
        pencil.moveTo(0.20 * s, 0.80 * s);
        pencil.lineTo(0.29 * s, 0.56 * s);
        pencil.lineTo(0.66 * s, 0.19 * s);
        pencil.lineTo(0.81 * s, 0.34 * s);
        pencil.lineTo(0.44 * s, 0.71 * s);
        pencil.closePath();
        g.draw(pencil);
        line(g, s, 0.58f, 0.27f, 0.73f, 0.42f);
    }

    private static void drawDelete(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.20f, 0.26f, 0.80f, 0.26f);
        Path2D.Float handle = new Path2D.Float();
        handle.moveTo(0.38 * s, 0.26 * s);
        handle.lineTo(0.40 * s, 0.13 * s);
        handle.lineTo(0.60 * s, 0.13 * s);
        handle.lineTo(0.62 * s, 0.26 * s);
        g.draw(handle);
        Path2D.Float body = new Path2D.Float();
        body.moveTo(0.28 * s, 0.26 * s);
        body.lineTo(0.32 * s, 0.88 * s);
        body.lineTo(0.68 * s, 0.88 * s);
        body.lineTo(0.72 * s, 0.26 * s);
        g.draw(body);
        line(g, s, 0.43f, 0.40f, 0.45f, 0.74f);
        line(g, s, 0.57f, 0.40f, 0.55f, 0.74f);
    }

    private static void drawSearch(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        g.draw(new Ellipse2D.Float(0.14f * s, 0.14f * s, 0.50f * s, 0.50f * s));
        line(g, s, 0.58f, 0.58f, 0.86f, 0.86f);
    }

    private static void drawFolder(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        Path2D.Float folder = new Path2D.Float();
        folder.moveTo(0.12 * s, 0.28 * s);
        folder.lineTo(0.40 * s, 0.28 * s);
        folder.lineTo(0.47 * s, 0.38 * s);
        folder.lineTo(0.88 * s, 0.38 * s);
        folder.lineTo(0.88 * s, 0.80 * s);
        folder.lineTo(0.12 * s, 0.80 * s);
        folder.closePath();
        g.draw(folder);
    }

    private static void drawFile(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        Path2D.Float file = new Path2D.Float();
        file.moveTo(0.26 * s, 0.10 * s);
        file.lineTo(0.58 * s, 0.10 * s);
        file.lineTo(0.76 * s, 0.28 * s);
        file.lineTo(0.76 * s, 0.90 * s);
        file.lineTo(0.26 * s, 0.90 * s);
        file.closePath();
        g.draw(file);
        line(g, s, 0.58f, 0.10f, 0.58f, 0.28f);
        line(g, s, 0.58f, 0.28f, 0.76f, 0.28f);
    }

    private static void drawMenu(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.18f, 0.28f, 0.82f, 0.28f);
        line(g, s, 0.18f, 0.50f, 0.82f, 0.50f);
        line(g, s, 0.18f, 0.72f, 0.82f, 0.72f);
    }

    private static void drawSidebarFrame(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        g.draw(new RoundRectangle2D.Float(0.10f * s, 0.14f * s, 0.80f * s, 0.72f * s, 0.16f * s, 0.16f * s));
        line(g, s, 0.38f, 0.14f, 0.38f, 0.86f);
    }

    private static void drawSidebarCollapse(Graphics2D g, float s, Color color) {
        drawSidebarFrame(g, s, color);
        line(g, s, 0.78f, 0.36f, 0.58f, 0.50f);
        line(g, s, 0.58f, 0.50f, 0.78f, 0.64f);
    }

    private static void drawSidebarExpand(Graphics2D g, float s, Color color) {
        drawSidebarFrame(g, s, color);
        line(g, s, 0.54f, 0.36f, 0.74f, 0.50f);
        line(g, s, 0.74f, 0.50f, 0.54f, 0.64f);
    }

    private static void drawChevronDown(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.26f, 0.38f, 0.5f, 0.64f);
        line(g, s, 0.5f, 0.64f, 0.74f, 0.38f);
    }

    private static void drawChevronUp(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.26f, 0.62f, 0.5f, 0.36f);
        line(g, s, 0.5f, 0.36f, 0.74f, 0.62f);
    }

    private static void drawChevronLeft(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.62f, 0.26f, 0.36f, 0.5f);
        line(g, s, 0.36f, 0.5f, 0.62f, 0.74f);
    }

    private static void drawChevronRight(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.38f, 0.26f, 0.64f, 0.5f);
        line(g, s, 0.64f, 0.5f, 0.38f, 0.74f);
    }

    private static void drawHome(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        line(g, s, 0.12f, 0.48f, 0.5f, 0.14f);
        line(g, s, 0.5f, 0.14f, 0.88f, 0.48f);
        Path2D.Float body = new Path2D.Float();
        body.moveTo(0.24 * s, 0.44 * s);
        body.lineTo(0.24 * s, 0.86 * s);
        body.lineTo(0.76 * s, 0.86 * s);
        body.lineTo(0.76 * s, 0.44 * s);
        g.draw(body);
        Path2D.Float door = new Path2D.Float();
        door.moveTo(0.42 * s, 0.86 * s);
        door.lineTo(0.42 * s, 0.62 * s);
        door.lineTo(0.58 * s, 0.62 * s);
        door.lineTo(0.58 * s, 0.86 * s);
        g.draw(door);
    }

    private static void drawBell(Graphics2D g, float s, Color color) {
        setup(g, s, color);
        Path2D.Float bell = new Path2D.Float();
        bell.moveTo(0.24 * s, 0.70 * s);
        bell.lineTo(0.32 * s, 0.60 * s);
        bell.lineTo(0.32 * s, 0.42 * s);
        bell.curveTo(0.32 * s, 0.20 * s, 0.68 * s, 0.20 * s, 0.68 * s, 0.42 * s);
        bell.lineTo(0.68 * s, 0.60 * s);
        bell.lineTo(0.76 * s, 0.70 * s);
        bell.closePath();
        g.draw(bell);
        dot(g, s, 0.5f, 0.83f, 0.055f);
    }
}
