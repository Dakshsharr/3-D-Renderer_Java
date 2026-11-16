package math;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class Mat4Test {

    private static final double EPSILON = 1e-9;

    @Test
    void identityAndTranslationDistinguishPointsFromDirections() {
        Vec3 value = new Vec3(1, 2, 3);
        assertVector(value, Mat4.identity().transform(value));

        Mat4 translation = Mat4.translation(4, -2, 7);
        assertVector(new Vec3(5, 0, 10), translation.transform(value));
        assertVector(value, translation.transformDirection(value));
    }

    @Test
    void rotationMatricesRotateSpecificPoints() {
        assertVector(new Vec3(0, 0, 1), Mat4.rotationX(Math.PI / 2).transform(new Vec3(0, 1, 0)));
        assertVector(new Vec3(1, 0, 0), Mat4.rotationY(Math.PI / 2).transform(new Vec3(0, 0, 1)));
        assertVector(new Vec3(0, 1, 0), Mat4.rotationZ(Math.PI / 2).transform(new Vec3(1, 0, 0)));
    }

    @Test
    void multiplicationAppliesTheRightMatrixFirst() {
        Mat4 combined = Mat4.translation(2, 0, 0).multiply(Mat4.rotationZ(Math.PI / 2));

        assertVector(new Vec3(2, 1, 0), combined.transform(new Vec3(1, 0, 0)));
    }

    @Test
    void lookAtMapsEyeToOriginAndTargetOntoPositiveZ() {
        Vec3 eye = new Vec3(2, 3, 4);
        Vec3 target = new Vec3(2, 3, 9);
        Mat4 view = Mat4.lookAt(eye, target, Vec3.UP);

        assertVector(Vec3.ZERO, view.transform(eye));
        assertVector(new Vec3(0, 0, 5), view.transform(target));
    }

    @Test
    void perspectiveMapsNearAndFarToZeroAndOneAfterDivide() {
        double near = 0.25;
        double far = 80;
        Mat4 projection = Mat4.perspective(Math.toRadians(60), 16.0 / 9, near, far);

        assertEquals(0, projection.applyToVec4(Vec4.fromVec3(new Vec3(0, 0, near), 1))
            .perspectiveDivide().z, EPSILON);
        assertEquals(1, projection.applyToVec4(Vec4.fromVec3(new Vec3(0, 0, far), 1))
            .perspectiveDivide().z, EPSILON);
    }

    private static void assertVector(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, EPSILON);
        assertEquals(expected.y, actual.y, EPSILON);
        assertEquals(expected.z, actual.z, EPSILON);
    }
}
