package renderer;

import java.util.ArrayList;
import java.util.List;
import math.Mat4;
import math.Vec3;
import math.Vec4;
import scene.Camera;
import scene.Light;
import scene.Mesh;


public final class Renderer {

    private static final int BACKGROUND = 0x202020;
    private static final int WIRE_COLOR = 0xD8D8D8;

    private final Framebuffer framebuffer;
    private final int width;
    private final int height;

    public Renderer(Framebuffer framebuffer) {
        this.framebuffer = framebuffer;
        this.width = framebuffer.getWidth();
        this.height = framebuffer.getHeight();
    }

    public int render(Mesh mesh, Light light, Camera camera, double angle, RenderMode mode) {
        framebuffer.clear(BACKGROUND);

        Mat4 model = Mat4.rotationY(angle);
        Mat4 viewProj = camera.getProjectionMatrix().multiply(camera.getViewMatrix());
        Vec3 camPos = camera.getPosition();
        Vec3[] worldVertices = new Vec3[mesh.vertexCount()];
        Vec4[] clipVertices = new Vec4[mesh.vertexCount()];
        for (int i = 0; i < mesh.vertexCount(); i++) {
            Vec3 world = model.transform(mesh.getVertex(i));
            worldVertices[i] = world;
            clipVertices[i] = viewProj.applyToVec4(Vec4.fromVec3(world, 1));
        }
        double[] clipRange = new double[2];
        int drawn = 0;

        for (int t = 0; t < mesh.triangleCount(); t++) {
            int i0 = mesh.vertexIndex(t, 0);
            int i1 = mesh.vertexIndex(t, 1);
            int i2 = mesh.vertexIndex(t, 2);
            Vec3 w0 = worldVertices[i0];
            Vec3 w1 = worldVertices[i1];
            Vec3 w2 = worldVertices[i2];

            Vec3 normal = w2.sub(w0).cross(w1.sub(w0)).normalize();
            if (normal.dot(camPos.sub(w0)) <= 0) {
                continue;
            }

            Vec4 c0 = clipVertices[i0];
            Vec4 c1 = clipVertices[i1];
            Vec4 c2 = clipVertices[i2];

            if (mode == RenderMode.WIREFRAME) {
                boolean visible = drawClippedEdge(c0, c1, WIRE_COLOR, clipRange);
                visible |= drawClippedEdge(c1, c2, WIRE_COLOR, clipRange);
                visible |= drawClippedEdge(c2, c0, WIRE_COLOR, clipRange);
                if (visible) {
                    drawn++;
                }
                continue;
            }

            List<Vec4> poly = new ArrayList<>();
            poly.add(c0);
            poly.add(c1);
            poly.add(c2);

            poly = clipW(poly, camera.getNear(), true);
            poly = clipW(poly, camera.getFar(), false);
            if (poly.size() < 3) {
                continue;   
            }

            int color = Shader.flat(mesh.getColor(t), normal, light);

            for (int k = 1; k + 1 < poly.size(); k++) {
                drawTriangle(poly.get(0), poly.get(k), poly.get(k + 1), color);
            }
            drawn++;
        }
        return drawn;
    }

 
    private static List<Vec4> clipW(List<Vec4> in, double limit, boolean keepGreater) {
        List<Vec4> out = new ArrayList<>();
        for (int i = 0; i < in.size(); i++) {
            Vec4 a = in.get(i);
            Vec4 b = in.get((i + 1) % in.size());

            boolean aInside = keepGreater ? a.w >= limit : a.w <= limit;
            boolean bInside = keepGreater ? b.w >= limit : b.w <= limit;

            if (aInside) {
                out.add(a);
            }
            if (aInside != bInside) {
                double t = (limit - a.w) / (b.w - a.w);
                out.add(a.add(b.sub(a).mul(t)));
            }
        }
        return out;
    }

    private boolean drawClippedEdge(Vec4 a, Vec4 b, int color, double[] range) {
        range[0] = 0;
        range[1] = 1;

        if (!clipPlane(a.x + a.w, b.x + b.w, range)
                || !clipPlane(a.w - a.x, b.w - b.x, range)
                || !clipPlane(a.y + a.w, b.y + b.w, range)
                || !clipPlane(a.w - a.y, b.w - b.y, range)
                || !clipPlane(a.z, b.z, range)
                || !clipPlane(a.w - a.z, b.w - b.z, range)) {
            return false;
        }

        Vec4 clippedA = a.add(b.sub(a).mul(range[0]));
        Vec4 clippedB = a.add(b.sub(a).mul(range[1]));
        Vec3 ndcA = clippedA.perspectiveDivide();
        Vec3 ndcB = clippedB.perspectiveDivide();
        framebuffer.drawLine(
            (int) Math.round(screenX(ndcA)), (int) Math.round(screenY(ndcA)),
            (int) Math.round(screenX(ndcB)), (int) Math.round(screenY(ndcB)),
            color);
        return true;
    }

    private static boolean clipPlane(double distanceA, double distanceB, double[] range) {
        if (distanceA < 0 && distanceB < 0) {
            return false;
        }
        if (distanceA >= 0 && distanceB >= 0) {
            return true;
        }

        double t = distanceA / (distanceA - distanceB);
        if (distanceA < 0) {
            range[0] = Math.max(range[0], t);
        } else {
            range[1] = Math.min(range[1], t);
        }
        return range[0] <= range[1];
    }

    private void drawTriangle(Vec4 a, Vec4 b, Vec4 c, int color) {
        Vec3 na = a.perspectiveDivide();
        Vec3 nb = b.perspectiveDivide();
        Vec3 nc = c.perspectiveDivide();

        framebuffer.fillTriangle(
            screenX(na), screenY(na), a.w,
            screenX(nb), screenY(nb), b.w,
            screenX(nc), screenY(nc), c.w,
            color);
    }

    private double screenX(Vec3 ndc) {
        return (ndc.x * 0.5 + 0.5) * width;
    }

    private double screenY(Vec3 ndc) {
        return (0.5 - ndc.y * 0.5) * height;
    }
}
