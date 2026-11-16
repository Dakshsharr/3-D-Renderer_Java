package app;

import java.awt.Color;
import java.util.Locale;

/** Pure formatting and colour rules for the developer HUD. */
public final class HudFormat {

    public static final Color FPS_GREEN = new Color(0x4C, 0xD9, 0x64);
    public static final Color FPS_AMBER = new Color(0xFF, 0xC8, 0x3D);
    public static final Color FPS_RED = new Color(0xFF, 0x5A, 0x52);

    private HudFormat() { }

    public static String formatInteger(int value) {
        return String.format(Locale.US, "%,d", value);
    }

    public static String formatResolution(int width, int height) {
        return width + " × " + height;
    }

    public static Color fpsColor(double fps) {
        if (fps >= 45) {
            return FPS_GREEN;
        }
        if (fps >= 25) {
            return FPS_AMBER;
        }
        return FPS_RED;
    }

    public static String formatFps(double fps) {
        return String.format(Locale.US, "%.0f", fps);
    }

    public static String formatFrameTime(double renderMs) {
        return String.format(Locale.US, "%.1f ms", renderMs);
    }

    public static String formatTriangles(int drawn, int total) {
        return formatInteger(drawn) + " / " + formatInteger(total);
    }
}
