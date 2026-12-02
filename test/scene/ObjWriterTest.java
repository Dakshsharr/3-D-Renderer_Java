package scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringWriter;
import math.Vec3;
import org.junit.jupiter.api.Test;

class ObjWriterTest {

    @Test
    void writesOneBasedFacesAndFlipsZBackToObjCoordinates() throws IOException {
        Mesh mesh = new Mesh(
            new Vec3[] { new Vec3(0, 0, 0.5), new Vec3(1, 0, 0), new Vec3(0, 1, 0) },
            new int[][] { { 0, 1, 2 } },
            new int[] { 0xCCCCCC });
        StringWriter out = new StringWriter();

        ObjWriter.write(mesh, out, "tiny");

        String text = out.toString();
        assertTrue(text.startsWith("# tiny\n"));
        assertTrue(text.contains("\nv 0.00000000 0.00000000 -0.500000000\n"), text);
        assertTrue(text.endsWith("f 1 2 3\n"));
        assertEquals(3, text.split("\nv ").length - 1);
    }
}
