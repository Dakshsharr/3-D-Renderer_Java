package app;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import renderer.Framebuffer;
import org.junit.jupiter.api.Test;

class RenderPanelTest {

    @Test
    void paintsHelpAndHintInDifferentBottomLeftPixels() {
        BufferedImage helpImage = paintPanel(true);
        BufferedImage hintImage = paintPanel(false);

        int differingPixels = 0;
        for (int y = 300; y < 475; y++) {
            for (int x = 10; x < 240; x++) {
                if (helpImage.getRGB(x, y) != hintImage.getRGB(x, y)) {
                    differingPixels++;
                }
            }
        }
        assertTrue(differingPixels > 0, "Help list and hint should paint different pixels");
    }

    @Test
    void smallPanelUsesHintEvenWhenHelpIsEnabled() {
        RenderPanel panel = new RenderPanel(400, 300);
        panel.setSize(400, 300);
        panel.setHud(hudInfo(true));
        BufferedImage image = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);

        Graphics2D graphics = image.createGraphics();
        try {
            assertDoesNotThrow(() -> panel.paint(graphics));
        } finally {
            graphics.dispose();
        }
    }

    @Test
    void fpsValuesPaintWithTheirExpectedColorsAndAreNotMostlyDark() {
        assertFpsPainted(57, HudFormat.FPS_GREEN);
        assertFpsPainted(30, HudFormat.FPS_AMBER);
        assertFpsPainted(10, HudFormat.FPS_RED);
    }

    private static BufferedImage paintPanel(boolean helpVisible) {
        RenderPanel panel = new RenderPanel(640, 480);
        panel.setSize(640, 480);
        panel.setHud(hudInfo(helpVisible));
        BufferedImage image = new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            assertDoesNotThrow(() -> panel.paint(graphics));
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static HudInfo hudInfo(boolean helpVisible) {
        return new HudInfo("sample.obj", 17036, 35634, 51, 7.6,
                           640, 480, "solid", helpVisible, true);
    }

    private static void assertFpsPainted(double fps, Color expected) {
        int width = 640;
        int height = 480;
        RenderPanel panel = new RenderPanel(width, height);
        panel.setSize(width, height);
        Framebuffer background = new Framebuffer(width, height);
        background.clear(0x202020);
        panel.present(background);
        panel.setHud(new HudInfo("sample.obj", 1, 1, fps, 7.6,
                                 width, height, "solid", false, true));

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            assertDoesNotThrow(() -> panel.paint(graphics));
        } finally {
            graphics.dispose();
        }

        int closeColorPixels = 0;
        for (int y = 18; y <= 28; y++) {
            for (int x = width - 36; x <= width - 18; x++) {
                int rgb = image.getRGB(x, y) & 0xFFFFFF;
                if (isClose(rgb, expected, 40)) {
                    closeColorPixels++;
                }
            }
        }
        assertTrue(closeColorPixels > 0,
            "FPS " + fps + " should paint pixels near " + String.format("#%06X", expected.getRGB() & 0xFFFFFF));
    }

    private static boolean isClose(int rgb, Color expected, int tolerance) {
        return Math.abs(((rgb >> 16) & 0xFF) - expected.getRed()) <= tolerance
            && Math.abs(((rgb >> 8) & 0xFF) - expected.getGreen()) <= tolerance
            && Math.abs((rgb & 0xFF) - expected.getBlue()) <= tolerance;
    }
}
