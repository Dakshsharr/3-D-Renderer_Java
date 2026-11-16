package scene;

import math.Vec3;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Loads OBJ positions and faces using v, v/vt, v//vn, and v/vt/vn tokens,
 * including negative indices. N-gons are triangulated as convex fans; concave
 * polygons are not triangulated correctly. Texture coordinates, normals,
 * usemtl/mtllib, g/o/s records are ignored.
 */
public final class ObjLoader {

    private static final int DEFAULT_COLOR = 0xCCCCCC;

    private ObjLoader() { }

    public static Mesh load(String path) throws IOException {
        return load(path, true);
    }

    /**
     * flipZ converts from OBJ's right-handed coordinates to this renderer's
     * left-handed ones by negating every z.
     */
    public static Mesh load(String path, boolean flipZ) throws IOException {
        File file = new File(path);
        if (!file.exists()) {
            throw new ObjParseException(file.getName(), 0, "file not found");
        }

        List<Vec3> vertices = new ArrayList<>();
        List<int[]> triangles = new ArrayList<>();
        int textureCoordinateCount = 0;
        int normalCount = 0;
        int lineNumber = 0;

        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                int commentStart = line.indexOf('#');
                if (commentStart >= 0) {
                    line = line.substring(0, commentStart);
                }
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\\s+");

                try {
                    if (parts[0].equals("v")) {
                        if (parts.length < 4) {
                            throw parseError(file, lineNumber, "vertex needs x, y, and z values");
                        }
                        double x = Double.parseDouble(parts[1]);
                        double y = Double.parseDouble(parts[2]);
                        double z = Double.parseDouble(parts[3]);
                        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                            throw parseError(file, lineNumber, "vertex coordinates must be finite");
                        }
                        vertices.add(new Vec3(x, y, flipZ ? -z : z));

                    } else if (parts[0].equals("vt")) {
                        textureCoordinateCount++;

                    } else if (parts[0].equals("vn")) {
                        normalCount++;

                    } else if (parts[0].equals("f")) {
                        int corners = parts.length - 1;
                        if (corners < 3) {
                            throw parseError(file, lineNumber, "face must have at least 3 corners");
                        }
                        int[] face = new int[corners];
                        for (int i = 0; i < corners; i++) {
                            face[i] = parseFaceIndex(parts[i + 1], vertices.size(),
                                textureCoordinateCount, normalCount, file, lineNumber);
                        }
                        // Split the polygon into triangles as a fan from corner 0.
                        for (int k = 1; k + 1 < corners; k++) {
                            triangles.add(new int[] { face[0], face[k], face[k + 1] });
                        }
                    }
                } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                    throw new ObjParseException(file.getName(), lineNumber,
                        "invalid number or index", e);
                }
            }
        }

        if (vertices.isEmpty() || triangles.isEmpty()) {
            throw parseError(file, lineNumber, "no geometry found");
        }
        normalize(vertices);

        int[][] triangleArray = triangles.toArray(new int[0][]);
        int[] colors = new int[triangleArray.length];
        Arrays.fill(colors, DEFAULT_COLOR);
        return new Mesh(vertices.toArray(new Vec3[0]), triangleArray, colors);
    }


    private static int parseFaceIndex(String token, int vertexCount, int textureCoordinateCount,
                                      int normalCount, File file, int lineNumber)
            throws ObjParseException {
        String[] fields = token.split("/", -1);
        if (fields.length < 1 || fields.length > 3 || fields[0].isEmpty()) {
            throw parseError(file, lineNumber, "invalid face index '" + token + "'");
        }

        int vertexIndex = parseIndex(fields[0], vertexCount, file, lineNumber, "vertex");
        if (fields.length == 1) {
            return vertexIndex;
        }
        if (fields.length == 2 && !fields[1].isEmpty()) {
            parseIndex(fields[1], textureCoordinateCount, file, lineNumber, "texture coordinate");
            return vertexIndex;
        }
        if (fields.length == 3 && !fields[2].isEmpty()) {
            if (!fields[1].isEmpty()) {
                parseIndex(fields[1], textureCoordinateCount, file, lineNumber, "texture coordinate");
            }
            parseIndex(fields[2], normalCount, file, lineNumber, "normal");
            return vertexIndex;
        }
        throw parseError(file, lineNumber, "invalid face index '" + token + "'");
    }

    private static int parseIndex(String token, int count, File file, int lineNumber, String kind)
            throws ObjParseException {
        int rawIndex = Integer.parseInt(token);
        if (rawIndex == 0) {
            throw parseError(file, lineNumber, kind + " index must not be 0");
        }
        long index = rawIndex > 0 ? (long) rawIndex - 1 : (long) count + rawIndex;
        if (index < 0 || index >= count) {
            throw parseError(file, lineNumber, kind + " index is out of range: " + rawIndex);
        }
        return (int) index;
    }

    private static ObjParseException parseError(File file, int lineNumber, String message) {
        return new ObjParseException(file.getName(), lineNumber, message);
    }

    /** Moves the model's centre to the origin and scales its longest side to 2 units. */
    private static void normalize(List<Vec3> v) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Vec3 p : v) {
            minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x);
            minY = Math.min(minY, p.y); maxY = Math.max(maxY, p.y);
            minZ = Math.min(minZ, p.z); maxZ = Math.max(maxZ, p.z);
        }
        Vec3 center = new Vec3((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2);
        double longest = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
        double scale = longest > 0 ? 2.0 / longest : 1.0;

        for (int i = 0; i < v.size(); i++) {
            v.set(i, v.get(i).sub(center).mul(scale));
        }
    }
}
