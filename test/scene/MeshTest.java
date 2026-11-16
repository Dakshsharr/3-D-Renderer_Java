package scene;

import static org.junit.jupiter.api.Assertions.assertEquals;

import math.Vec3;
import org.junit.jupiter.api.Test;

class MeshTest {

    @Test
    void constructorCopiesAllInputArrays() {
        Vec3[] vertices = {new Vec3(0, 0, 0), new Vec3(1, 0, 0), new Vec3(0, 1, 0)};
        int[][] triangles = {{0, 1, 2}};
        int[] colors = {0x123456};
        Mesh mesh = new Mesh(vertices, triangles, colors);

        vertices[0] = new Vec3(9, 9, 9);
        triangles[0][0] = 2;
        colors[0] = 0;

        assertEquals(0, mesh.getVertex(0).x);
        assertEquals(0, mesh.vertexIndex(0, 0));
        assertEquals(0x123456, mesh.getColor(0));
    }
}
