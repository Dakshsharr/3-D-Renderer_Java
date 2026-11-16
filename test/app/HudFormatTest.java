package app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HudFormatTest {

    @Test
    void formatsThousandsAndTriangleCountsWithSeparators() {
        assertEquals("17,036", HudFormat.formatInteger(17036));
        assertEquals("17,036 / 35,634", HudFormat.formatTriangles(17036, 35634));
    }

    @Test
    void formatsResolutionWithMultiplicationSign() {
        assertEquals("800 × 600", HudFormat.formatResolution(800, 600));
    }

    @Test
    void selectsFpsColorsAtThresholdBoundaries() {
        assertEquals(HudFormat.FPS_RED, HudFormat.fpsColor(24));
        assertEquals(HudFormat.FPS_AMBER, HudFormat.fpsColor(25));
        assertEquals(HudFormat.FPS_AMBER, HudFormat.fpsColor(44));
        assertEquals(HudFormat.FPS_GREEN, HudFormat.fpsColor(45));
    }
}
