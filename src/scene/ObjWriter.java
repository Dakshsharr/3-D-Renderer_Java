package scene;

import math.Vec3;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.util.Locale;

/** Writes a mesh as a Wavefront OBJ file that ObjLoader can read back. */
public final class ObjWriter {

    private ObjWriter() { }

    public static void write(Mesh mesh, File file, String title) throws IOException {
        try (Writer out = new BufferedWriter(new FileWriter(file))) {
            write(mesh, out, title);
        }
    }

    /**
     * ObjLoader negates z when reading, so z is negated again here to give
     * a file in OBJ's usual right-handed coordinates.
     */
    public static void write(Mesh mesh, Writer out, String title) throws IOException {
        out.write("# " + title + "\n");
        out.write("# Exported by Software 3D Renderer: "
                + mesh.vertexCount() + " vertices, " + mesh.triangleCount() + " triangles\n");
        for (int i = 0; i < mesh.vertexCount(); i++) {
            Vec3 v = mesh.getVertex(i);
            double z = -v.z;
            if (z == 0) {
                z = 0;   // avoid writing "-0.0"
            }
            out.write(String.format(Locale.ROOT, "v %.9g %.9g %.9g\n", v.x, v.y, z));
        }
        for (int t = 0; t < mesh.triangleCount(); t++) {
            out.write("f " + (mesh.vertexIndex(t, 0) + 1)
                    + " " + (mesh.vertexIndex(t, 1) + 1)
                    + " " + (mesh.vertexIndex(t, 2) + 1) + "\n");
        }
    }
}
