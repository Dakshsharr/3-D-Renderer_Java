package db;

import math.Vec3;
import scene.Mesh;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Reads and writes models and their geometry: the models, model_vertices and
 * model_triangles tables. Every query uses a PreparedStatement, so values such
 * as model names are never pasted into SQL text.
 */
public final class ModelRepository {

    private static final String MODEL_COLUMNS =
        "id, name, original_file_name, vertex_count, triangle_count, color,"
        + " uploaded_at, last_opened_at, open_count";

    /** Rows are sent to SQLite in groups of this size while saving geometry. */
    private static final int BATCH_SIZE = 5_000;

    private final Connection connection;

    public ModelRepository(Database database) {
        this.connection = database.connection();
    }

    /**
     * Saves a model row plus all of its vertices and triangles in one transaction.
     * If any insert fails, everything is rolled back, so a model is never half-saved.
     */
    public ModelRecord insert(String name, String originalFileName, String fileHash,
                              Mesh mesh, int color, String uploadedAt) throws SQLException {
        boolean previousAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            long id;
            String sql = "INSERT INTO models (name, original_file_name, file_hash, vertex_count,"
                       + " triangle_count, color, uploaded_at) VALUES (?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement insert = connection.prepareStatement(sql,
                                                Statement.RETURN_GENERATED_KEYS)) {
                insert.setString(1, name);
                insert.setString(2, originalFileName);
                insert.setString(3, fileHash);
                insert.setInt(4, mesh.vertexCount());
                insert.setInt(5, mesh.triangleCount());
                insert.setInt(6, color);
                insert.setString(7, uploadedAt);
                insert.executeUpdate();
                try (ResultSet keys = insert.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("The database did not return the new model's id");
                    }
                    id = keys.getLong(1);
                }
            }

            try (PreparedStatement vertex = connection.prepareStatement(
                    "INSERT INTO model_vertices (model_id, idx, x, y, z) VALUES (?, ?, ?, ?, ?)")) {
                for (int i = 0; i < mesh.vertexCount(); i++) {
                    Vec3 v = mesh.getVertex(i);
                    vertex.setLong(1, id);
                    vertex.setInt(2, i);
                    vertex.setDouble(3, v.x);
                    vertex.setDouble(4, v.y);
                    vertex.setDouble(5, v.z);
                    vertex.addBatch();
                    if ((i + 1) % BATCH_SIZE == 0) {
                        vertex.executeBatch();
                    }
                }
                vertex.executeBatch();
            }

            try (PreparedStatement triangle = connection.prepareStatement(
                    "INSERT INTO model_triangles (model_id, idx, v0, v1, v2) VALUES (?, ?, ?, ?, ?)")) {
                for (int t = 0; t < mesh.triangleCount(); t++) {
                    triangle.setLong(1, id);
                    triangle.setInt(2, t);
                    triangle.setInt(3, mesh.vertexIndex(t, 0));
                    triangle.setInt(4, mesh.vertexIndex(t, 1));
                    triangle.setInt(5, mesh.vertexIndex(t, 2));
                    triangle.addBatch();
                    if ((t + 1) % BATCH_SIZE == 0) {
                        triangle.executeBatch();
                    }
                }
                triangle.executeBatch();
            }

            connection.commit();
            return findById(id).orElseThrow(() -> new SQLException("Saved model disappeared"));
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(previousAutoCommit);
        }
    }

    /** Rebuilds a Mesh from the stored rows, giving every triangle the model's colour. */
    public Mesh loadMesh(long modelId) throws SQLException {
        ModelRecord model = findById(modelId)
            .orElseThrow(() -> new SQLException("No model with id " + modelId));

        Vec3[] vertices = new Vec3[model.getVertexCount()];
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT idx, x, y, z FROM model_vertices WHERE model_id = ? ORDER BY idx")) {
            query.setLong(1, modelId);
            try (ResultSet rows = query.executeQuery()) {
                int expected = 0;
                while (rows.next()) {
                    int idx = rows.getInt(1);
                    if (idx != expected || idx >= vertices.length) {
                        throw new SQLException("Vertex rows for model " + modelId + " are incomplete");
                    }
                    vertices[idx] = new Vec3(rows.getDouble(2), rows.getDouble(3), rows.getDouble(4));
                    expected++;
                }
                if (expected != vertices.length) {
                    throw new SQLException("Model " + modelId + " should have " + vertices.length
                                         + " vertices but has " + expected);
                }
            }
        }

        int[][] triangles = new int[model.getTriangleCount()][];
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT idx, v0, v1, v2 FROM model_triangles WHERE model_id = ? ORDER BY idx")) {
            query.setLong(1, modelId);
            try (ResultSet rows = query.executeQuery()) {
                int expected = 0;
                while (rows.next()) {
                    int idx = rows.getInt(1);
                    if (idx != expected || idx >= triangles.length) {
                        throw new SQLException("Triangle rows for model " + modelId + " are incomplete");
                    }
                    int[] corners = { rows.getInt(2), rows.getInt(3), rows.getInt(4) };
                    for (int corner : corners) {
                        if (corner < 0 || corner >= vertices.length) {
                            throw new SQLException("Triangle " + idx + " of model " + modelId
                                                 + " points at a missing vertex");
                        }
                    }
                    triangles[idx] = corners;
                    expected++;
                }
                if (expected != triangles.length) {
                    throw new SQLException("Model " + modelId + " should have " + triangles.length
                                         + " triangles but has " + expected);
                }
            }
        }

        int[] colors = new int[triangles.length];
        Arrays.fill(colors, model.getColor());
        return new Mesh(vertices, triangles, colors);
    }

    public Optional<ModelRecord> findById(long id) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT " + MODEL_COLUMNS + " FROM models WHERE id = ?")) {
            query.setLong(1, id);
            return single(query);
        }
    }

    public Optional<ModelRecord> findByHash(String fileHash) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT " + MODEL_COLUMNS + " FROM models WHERE file_hash = ?")) {
            query.setString(1, fileHash);
            return single(query);
        }
    }

    /** All models whose name contains the search text (case-insensitive), sorted by name. */
    public List<ModelRecord> search(String nameContains) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT " + MODEL_COLUMNS + " FROM models"
                + " WHERE name LIKE ? ESCAPE '\\' ORDER BY name COLLATE NOCASE, id")) {
            query.setString(1, "%" + escapeLike(nameContains == null ? "" : nameContains) + "%");
            return list(query);
        }
    }

    /** The most recently opened models, newest first. */
    public List<ModelRecord> findRecent(int limit) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT " + MODEL_COLUMNS + " FROM models WHERE last_opened_at IS NOT NULL"
                + " ORDER BY last_opened_at DESC, id DESC LIMIT ?")) {
            query.setInt(1, limit);
            return list(query);
        }
    }

    /** The earliest uploaded model, used when nothing has been opened yet. */
    public Optional<ModelRecord> findFirstUploaded() throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT " + MODEL_COLUMNS + " FROM models ORDER BY id LIMIT 1")) {
            return single(query);
        }
    }

    public int count() throws SQLException {
        try (PreparedStatement query = connection.prepareStatement("SELECT COUNT(*) FROM models");
             ResultSet rows = query.executeQuery()) {
            return rows.next() ? rows.getInt(1) : 0;
        }
    }

    public void markOpened(long id, String openedAt) throws SQLException {
        update("UPDATE models SET open_count = open_count + 1, last_opened_at = ? WHERE id = ?",
               openedAt, id);
    }

    public void rename(long id, String newName) throws SQLException {
        update("UPDATE models SET name = ? WHERE id = ?", newName, id);
    }

    public void setColor(long id, int rgb) throws SQLException {
        update("UPDATE models SET color = ? WHERE id = ?", rgb & 0xFFFFFF, id);
    }

    /** Deletes a model; ON DELETE CASCADE removes its vertices and triangles too. */
    public boolean delete(long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM models WHERE id = ?")) {
            statement.setLong(1, id);
            return statement.executeUpdate() == 1;
        }
    }

    /** Counts geometry rows for a model; used by tests and handy in the viva. */
    public int countRows(String table, long modelId) throws SQLException {
        if (!table.equals("model_vertices") && !table.equals("model_triangles")) {
            throw new IllegalArgumentException("Unknown geometry table: " + table);
        }
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + table + " WHERE model_id = ?")) {
            query.setLong(1, modelId);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? rows.getInt(1) : 0;
            }
        }
    }

    private void update(String sql, Object value, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, value);
            statement.setLong(2, id);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("No model with id " + id);
            }
        }
    }

    private static Optional<ModelRecord> single(PreparedStatement query) throws SQLException {
        List<ModelRecord> rows = list(query);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    private static List<ModelRecord> list(PreparedStatement query) throws SQLException {
        List<ModelRecord> result = new ArrayList<>();
        try (ResultSet rows = query.executeQuery()) {
            while (rows.next()) {
                result.add(new ModelRecord(
                    rows.getLong("id"),
                    rows.getString("name"),
                    rows.getString("original_file_name"),
                    rows.getInt("vertex_count"),
                    rows.getInt("triangle_count"),
                    rows.getInt("color"),
                    rows.getString("uploaded_at"),
                    rows.getString("last_opened_at"),
                    rows.getInt("open_count")));
            }
        }
        return result;
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
