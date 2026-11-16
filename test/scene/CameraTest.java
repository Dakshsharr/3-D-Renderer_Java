package scene;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import math.Vec3;
import org.junit.jupiter.api.Test;

class CameraTest {

    private static final Vec3 POSITION = new Vec3(0, 0, -5);
    private static final Vec3 TARGET = Vec3.ZERO;

    @Test
    void acceptsValidProjectionParameters() {
        assertDoesNotThrow(() -> new Camera(POSITION, TARGET, 60, 16.0 / 9, 0.1, 100));
    }

    @Test
    void rejectsInvalidFovAspectPlanesAndCoincidentPosition() {
        assertThrows(IllegalArgumentException.class, () -> camera(0, 1, 0.1, 100, TARGET));
        assertThrows(IllegalArgumentException.class, () -> camera(180, 1, 0.1, 100, TARGET));
        assertThrows(IllegalArgumentException.class, () -> camera(60, 0, 0.1, 100, TARGET));
        assertThrows(IllegalArgumentException.class, () -> camera(60, -1, 0.1, 100, TARGET));
        assertThrows(IllegalArgumentException.class, () -> camera(60, 1, 0, 100, TARGET));
        assertThrows(IllegalArgumentException.class, () -> camera(60, 1, 1, 1, TARGET));
        assertThrows(IllegalArgumentException.class, () -> camera(60, 1, 1, 0.5, TARGET));
        assertThrows(IllegalArgumentException.class, () -> camera(60, 1, 0.1, 100, POSITION));
    }

    private static Camera camera(double fov, double aspect, double near, double far, Vec3 target) {
        return new Camera(POSITION, target, fov, aspect, near, far);
    }
}
