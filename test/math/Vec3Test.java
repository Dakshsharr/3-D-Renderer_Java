package math;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class Vec3Test {

    private static final double EPSILON = 1e-9;

    @Test
    void dotAndRightHandedCrossProducts() {
        Vec3 a = new Vec3(1, 2, 3);
        Vec3 b = new Vec3(4, -5, 6);

        assertEquals(12, a.dot(b), EPSILON);
        assertVector(new Vec3(0, 0, 1), new Vec3(1, 0, 0).cross(new Vec3(0, 1, 0)));
    }

    @Test
    void normalizeHandlesRegularAndZeroVectors() {
        assertVector(new Vec3(0.6, 0, 0.8), new Vec3(3, 0, 4).normalize());
        assertVector(Vec3.ZERO, Vec3.ZERO.normalize());
    }

    @Test
    void negateAndLerpReturnExpectedValues() {
        assertVector(new Vec3(-1, 2, -3), new Vec3(1, -2, 3).negate());
        assertVector(new Vec3(2, 3, 4), new Vec3(1, 2, 3).lerp(new Vec3(3, 4, 5), 0.5));
    }

    private static void assertVector(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, EPSILON);
        assertEquals(expected.y, actual.y, EPSILON);
        assertEquals(expected.z, actual.z, EPSILON);
    }
}
