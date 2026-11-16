package scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import math.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ObjLoaderTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsTriangleQuadNegativeIndicesAndVertexTextureNormalFaces() throws IOException {
        Mesh triangle = load("triangle.obj", "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n");
        assertEquals(1, triangle.triangleCount());

        Mesh quad = load("quad.obj", "v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nf 1 2 3 4\n");
        assertEquals(2, quad.triangleCount());

        Mesh negative = load("negative.obj", "v 0 0 0\nv 1 0 0\nv 0 1 0\nf -3 -2 -1\n");
        assertEquals(1, negative.triangleCount());
        assertEquals(0, negative.vertexIndex(0, 0));
        assertEquals(1, negative.vertexIndex(0, 1));
        assertEquals(2, negative.vertexIndex(0, 2));

        Mesh textured = load("textured.obj",
            "v 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nvt 1 0\nvt 0 1\nvn 0 0 1\nf 1/1/1 2/2/1 3/3/1\n");
        assertEquals(1, textured.triangleCount());
    }

    @Test
    void normalizesVerticesIntoCenteredTwoUnitBoundingBox() throws IOException {
        String obj = "v 2 4 6\nv 6 4 6\nv 6 6 6\nv 2 6 6\n"
            + "v 2 4 8\nv 6 4 8\nv 6 6 8\nv 2 6 8\nf 1 2 3\n";
        Mesh mesh = load("box.obj", obj);
        double[] min = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
        double[] max = {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (int i = 0; i < mesh.vertexCount(); i++) {
            Vec3 vertex = mesh.getVertex(i);
            double[] values = {vertex.x, vertex.y, vertex.z};
            for (int axis = 0; axis < 3; axis++) {
                min[axis] = Math.min(min[axis], values[axis]);
                max[axis] = Math.max(max[axis], values[axis]);
            }
        }
        double longest = 0;
        for (int axis = 0; axis < 3; axis++) {
            assertEquals(0, (min[axis] + max[axis]) / 2, 1e-9);
            longest = Math.max(longest, max[axis] - min[axis]);
        }
        assertEquals(2, longest, 1e-9);
    }

    @Test
    void reportsMalformedFacesNumbersIndicesAndMissingOrEmptyFiles() throws IOException {
        ObjParseException shortFace = assertThrows(ObjParseException.class,
            () -> load("short-face.obj", "v 0 0 0\nv 1 0 0\nf 1 2\n"));
        assertTrue(shortFace.getMessage().contains("short-face.obj:3"));

        ObjParseException nonNumeric = assertThrows(ObjParseException.class,
            () -> load("bad-vertex.obj", "v nope 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n"));
        assertTrue(nonNumeric.getMessage().contains("bad-vertex.obj:1"));

        ObjParseException outOfRange = assertThrows(ObjParseException.class,
            () -> load("bad-index.obj", "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 4\n"));
        assertTrue(outOfRange.getMessage().contains("bad-index.obj:4"));

        ObjParseException empty = assertThrows(ObjParseException.class,
            () -> load("empty.obj", ""));
        assertTrue(empty.getMessage().contains("empty.obj"));

        ObjParseException missing = assertThrows(ObjParseException.class,
            () -> ObjLoader.load(tempDir.resolve("missing.obj").toString()));
        assertTrue(missing.getMessage().contains("missing.obj"));
    }

    private Mesh load(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return ObjLoader.load(file.toString());
    }
}
