package renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.DataBufferInt;
import org.junit.jupiter.api.Test;

class FramebufferTest {

    @Test
    void clearAndSetPixelRespectFramebufferBounds() {
        Framebuffer framebuffer = new Framebuffer(3, 2);
        framebuffer.setPixel(1, 1, 0x123456);
        framebuffer.setPixel(-1, 0, 0xFFFFFF);
        framebuffer.setPixel(3, 1, 0xFFFFFF);
        framebuffer.setPixel(0, 2, 0xFFFFFF);
        framebuffer.clear(0xABCDEF);

        int[] pixels = pixels(framebuffer);
        for (int pixel : pixels) {
            assertEquals(0xABCDEF, pixel);
        }
    }

    @Test
    void triangleCoversExpectedPixelCentres() {
        Framebuffer framebuffer = new Framebuffer(4, 4);
        framebuffer.clear(0);
        framebuffer.fillTriangle(0, 0, 1, 4, 0, 1, 0, 4, 1, 0xFFFFFF);

        int filled = 0;
        for (int pixel : pixels(framebuffer)) {
            if (pixel == 0xFFFFFF) {
                filled++;
            }
        }
        assertEquals(10, filled);
    }

    @Test
    void nearerOverlappingTriangleWinsInEitherDrawOrder() {
        Framebuffer nearThenFar = overlappingTriangles(true);
        Framebuffer farThenNear = overlappingTriangles(false);

        assertEquals(0x00FF00, pixels(nearThenFar)[1 * 4 + 1]);
        assertEquals(0x00FF00, pixels(farThenNear)[1 * 4 + 1]);
    }

    @Test
    void rejectsNonPositiveSizes() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
            () -> new Framebuffer(0, 5));
        assertEquals("width and height must be positive", exception.getMessage());
        assertThrows(IllegalArgumentException.class, () -> new Framebuffer(5, -1));
    }

    private static Framebuffer overlappingTriangles(boolean nearFirst) {
        Framebuffer framebuffer = new Framebuffer(4, 4);
        framebuffer.clear(0);
        if (nearFirst) {
            draw(framebuffer, 2, 0x00FF00);
            draw(framebuffer, 5, 0xFF0000);
        } else {
            draw(framebuffer, 5, 0xFF0000);
            draw(framebuffer, 2, 0x00FF00);
        }
        return framebuffer;
    }

    private static void draw(Framebuffer framebuffer, double depth, int color) {
        framebuffer.fillTriangle(0, 0, depth, 4, 0, depth, 0, 4, depth, color);
    }

    private static int[] pixels(Framebuffer framebuffer) {
        return ((DataBufferInt) framebuffer.getImage().getRaster().getDataBuffer()).getData();
    }
}
