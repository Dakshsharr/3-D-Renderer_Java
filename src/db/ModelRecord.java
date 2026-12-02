package db;

/** One row of the models table: everything about a stored model except its geometry. */
public final class ModelRecord {

    private final long id;
    private final String name;
    private final String originalFileName;
    private final int vertexCount;
    private final int triangleCount;
    private final int color;
    private final String uploadedAt;
    private final String lastOpenedAt;   // null until the model is opened for the first time
    private final int openCount;

    public ModelRecord(long id, String name, String originalFileName, int vertexCount,
                       int triangleCount, int color, String uploadedAt, String lastOpenedAt,
                       int openCount) {
        this.id = id;
        this.name = name;
        this.originalFileName = originalFileName;
        this.vertexCount = vertexCount;
        this.triangleCount = triangleCount;
        this.color = color;
        this.uploadedAt = uploadedAt;
        this.lastOpenedAt = lastOpenedAt;
        this.openCount = openCount;
    }

    public long getId() { return id; }
    public String getName() { return name; }
    public String getOriginalFileName() { return originalFileName; }
    public int getVertexCount() { return vertexCount; }
    public int getTriangleCount() { return triangleCount; }
    public int getColor() { return color; }
    public String getUploadedAt() { return uploadedAt; }
    public String getLastOpenedAt() { return lastOpenedAt; }
    public int getOpenCount() { return openCount; }
}
