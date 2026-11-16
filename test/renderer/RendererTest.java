package renderer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.DataBufferInt;
import java.time.Duration;
import math.Vec3;
import org.junit.jupiter.api.Test;
import scene.Camera;
import scene.Light;
import scene.Mesh;

class RendererTest {

    private static final int BACKGROUND = 0x202020;
    private static final Light LIGHT = new Light(new Vec3(-0.5, 0.7, -1), 0.2);

    @Test
    void cubeFacingCameraDrawsPixels() {
        Framebuffer framebuffer = new Framebuffer(64, 64);
        render(framebuffer, Mesh.cube(), camera(new Vec3(0, 0, -5), Vec3.ZERO, 1), RenderMode.SOLID);

        assertTrue(countDifferentFromBackground(framebuffer) > 0);
    }

    @Test
    void triangleBehindCameraDrawsNothing() {
        Mesh behind = triangleAtZ(-2, new int[] {0, 2, 1});
        Framebuffer framebuffer = new Framebuffer(64, 64);

        int drawn = render(framebuffer, behind, camera(Vec3.ZERO, new Vec3(0, 0, 1), 1), RenderMode.SOLID);

        assertTrue(drawn == 0);
        assertTrue(countDifferentFromBackground(framebuffer) == 0);
    }

    @Test
    void backFacingTriangleIsCulled() {
        Mesh backFace = triangleAtZ(2, new int[] {0, 2, 1});
        Framebuffer framebuffer = new Framebuffer(64, 64);

        int drawn = render(framebuffer, backFace, camera(Vec3.ZERO, new Vec3(0, 0, 1), 1), RenderMode.SOLID);

        assertTrue(drawn == 0);
        assertTrue(countDifferentFromBackground(framebuffer) == 0);
    }

    @Test
    void triangleCrossingNearPlaneDoesNotThrow() {
        Vec3[] vertices = {
            new Vec3(-0.2, -0.2, 0.05), new Vec3(0.2, -0.2, 0.5), new Vec3(0, 0.2, 0.5)
        };
        Mesh crossing = new Mesh(vertices, new int[][] {{0, 1, 2}}, new int[] {0xFFFFFF});

        assertDoesNotThrow(() -> render(new Framebuffer(64, 64), crossing,
            camera(Vec3.ZERO, new Vec3(0, 0, 1), 1), RenderMode.SOLID));
    }

    @Test
    void wireframeHugeTriangleFinishesAndWritesOnlyFramebufferPixels() {
        Vec3[] vertices = {
            new Vec3(-100, -100, 2), new Vec3(100, -100, 2), new Vec3(0, 100, 2)
        };
        Mesh huge = new Mesh(vertices, new int[][] {{0, 1, 2}}, new int[] {0xFFFFFF});
        Framebuffer framebuffer = new Framebuffer(64, 48);
        Renderer renderer = new Renderer(framebuffer);

        assertTimeoutPreemptively(Duration.ofSeconds(2),
            () -> renderer.render(huge, LIGHT, camera(Vec3.ZERO, new Vec3(0, 0, 1), 64.0 / 48),
                0, RenderMode.WIREFRAME));
        for (int pixel : pixels(framebuffer)) {
            assertTrue(pixel == BACKGROUND || pixel == 0xD8D8D8);
        }
    }

    @Test
    void rendersAtAwkwardFramebufferSizesInBothModes() {
        int[][] sizes = {{1, 1}, {16, 16}, {4000, 100}, {100, 4000}};
        for (int[] size : sizes) {
            for (RenderMode mode : RenderMode.values()) {
                Framebuffer framebuffer = new Framebuffer(size[0], size[1]);
                Camera camera = camera(new Vec3(0, 0, -1.2), Vec3.ZERO,
                    (double) size[0] / size[1]);
                assertDoesNotThrow(() -> render(framebuffer, Mesh.cube(), camera, mode),
                    size[0] + "x" + size[1] + " " + mode);
            }
        }
    }

    private static int render(Framebuffer framebuffer, Mesh mesh, Camera camera, RenderMode mode) {
        return new Renderer(framebuffer).render(mesh, LIGHT, camera, 0, mode);
    }

    private static Camera camera(Vec3 position, Vec3 target, double aspect) {
        return new Camera(position, target, 60, aspect, 0.1, 100);
    }

    private static Mesh triangleAtZ(double z, int[] indices) {
        Vec3[] vertices = {
            new Vec3(-1, -1, z), new Vec3(1, -1, z), new Vec3(0, 1, z)
        };
        return new Mesh(vertices, new int[][] {indices}, new int[] {0xFFFFFF});
    }

    private static int countDifferentFromBackground(Framebuffer framebuffer) {
        int count = 0;
        for (int pixel : pixels(framebuffer)) {
            if (pixel != BACKGROUND) {
                count++;
            }
        }
        return count;
    }

    private static int[] pixels(Framebuffer framebuffer) {
        return ((DataBufferInt) framebuffer.getImage().getRaster().getDataBuffer()).getData();
    }
}
