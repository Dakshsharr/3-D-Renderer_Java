package scene;

import math.Mat4;
import math.Vec3;

public final class Camera {

    private final Vec3 position;
    private final Vec3 target;
    private final double fovRadians;
    private final double aspect;
    private final double near;
    private final double far;

    public Camera(Vec3 position, Vec3 target, double fovDegrees,
                  double aspect, double near, double far) {
        if (position == null || target == null) {
            throw new IllegalArgumentException("position and target must not be null");
        }
        if (!isFinite(position) || !isFinite(target)) {
            throw new IllegalArgumentException("position and target must be finite");
        }
        if (position.x == target.x && position.y == target.y && position.z == target.z) {
            throw new IllegalArgumentException("position must not equal target");
        }
        if (!(fovDegrees > 0 && fovDegrees < 180)) {
            throw new IllegalArgumentException("fov must be strictly between 0 and 180 degrees");
        }
        if (!(aspect > 0) || !Double.isFinite(aspect)) {
            throw new IllegalArgumentException("aspect must be finite and greater than 0");
        }
        if (!(near > 0) || !Double.isFinite(near)) {
            throw new IllegalArgumentException("near must be finite and greater than 0");
        }
        if (!(far > near) || !Double.isFinite(far)) {
            throw new IllegalArgumentException("far must be finite and greater than near");
        }

        this.position = position;
        this.target = target;
        this.fovRadians = Math.toRadians(fovDegrees);
        this.aspect = aspect;
        this.near = near;
        this.far = far;
    }

    private static boolean isFinite(Vec3 value) {
        return Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
    }

    public Vec3 getPosition() { return position;}
    public double getNear() { return near;}
    public double getFar() {return far;}

    public Mat4 getViewMatrix() {
        return Mat4.lookAt(position, target, Vec3.UP);
    }

    public Mat4 getProjectionMatrix() {
        return Mat4.perspective(fovRadians, aspect, near, far);
    }
}
