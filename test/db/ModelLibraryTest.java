package db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import math.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import scene.Mesh;
import scene.ObjLoader;
import scene.ObjParseException;

/** Runs against a throwaway in-memory SQLite database, so no file is left behind. */
class ModelLibraryTest {

    private static final String QUAD =
        "v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nv 0.5 0.5 1\n"
        + "f 1 2 3 4\nf 1 2 5\nf 2 3 5\n";

    @TempDir
    Path tempDir;

    private Database database;
    private SteppingClock clock;
    private ModelLibrary library;
    private ModelRepository repository;

    @BeforeEach
    void openDatabase() throws SQLException {
        database = Database.open("jdbc:sqlite::memory:");
        clock = new SteppingClock();
        library = new ModelLibrary(database, clock);
        repository = new ModelRepository(database);
    }

    @AfterEach
    void closeDatabase() {
        database.close();
    }

    @Test
    void uploadStoresEveryVertexAndTriangleAndLoadsAnIdenticalMesh() throws Exception {
        File file = write("quad.obj", QUAD);

        UploadResult result = library.upload(file);
        ModelRecord model = result.getModel();

        assertFalse(result.isAlreadyInLibrary());
        assertEquals("quad", model.getName());
        assertEquals("quad.obj", model.getOriginalFileName());
        assertEquals(5, model.getVertexCount());
        assertEquals(4, model.getTriangleCount());
        assertEquals(5, repository.countRows("model_vertices", model.getId()));
        assertEquals(4, repository.countRows("model_triangles", model.getId()));

        Mesh fromFile = ObjLoader.load(file.getPath());
        Mesh fromDatabase = library.open(model.getId());
        assertSameGeometry(fromFile, fromDatabase, 0.0);
        assertEquals(ModelLibrary.DEFAULT_COLOR, fromDatabase.getColor(0));
    }

    @Test
    void openingRecordsTheOpenCountAndTime() throws Exception {
        long id = library.upload(write("quad.obj", QUAD)).getModel().getId();
        assertEquals(null, library.find(id).get().getLastOpenedAt());

        library.open(id);
        library.open(id);

        ModelRecord model = library.find(id).get();
        assertEquals(2, model.getOpenCount());
        assertTrue(model.getLastOpenedAt() != null);
    }

    @Test
    void uploadingTheSameFileTwiceKeepsOneCopy() throws Exception {
        File first = write("quad.obj", QUAD);
        File sameContent = write("copy_of_quad.obj", QUAD);

        long id = library.upload(first).getModel().getId();
        UploadResult second = library.upload(sameContent);

        assertTrue(second.isAlreadyInLibrary());
        assertEquals(id, second.getModel().getId());
        assertEquals(1, library.count());
    }

    @Test
    void badFileIsRejectedLoggedWithItsLineNumberAndNothingIsSaved() throws Exception {
        File broken = write("broken.obj", "v 0 0 0\nv 1 0 0\nv 0 1 oops\nf 1 2 3\n");

        assertThrows(ObjParseException.class, () -> library.upload(broken));

        assertEquals(0, library.count());
        List<ErrorEntry> log = library.errorLog();
        assertEquals(1, log.size());
        assertEquals("UPLOAD", log.get(0).getOperation());
        assertEquals("broken.obj", log.get(0).getFileName());
        assertEquals(Integer.valueOf(3), log.get(0).getLineNumber());
        assertTrue(log.get(0).getMessage().contains("invalid number"));
    }

    @Test
    void missingFileIsLoggedWithoutALineNumber() throws Exception {
        File missing = tempDir.resolve("missing.obj").toFile();

        assertThrows(IOException.class, () -> library.upload(missing));

        ErrorEntry entry = library.errorLog().get(0);
        assertEquals("missing.obj", entry.getFileName());
        assertEquals(null, entry.getLineNumber());
        assertEquals("file not found", entry.getMessage());
    }

    @Test
    void aFailureHalfwayThroughSavingRollsBackTheWholeModel() throws Exception {
        try (Statement statement = database.connection().createStatement()) {
            // Make the second triangle insert fail, after the model row and all vertices are written.
            statement.execute("CREATE TRIGGER fail_second_triangle BEFORE INSERT ON model_triangles"
                + " WHEN NEW.idx = 1 BEGIN SELECT RAISE(ABORT, 'simulated disk failure'); END");
        }

        assertThrows(SQLException.class, () -> library.upload(write("quad.obj", QUAD)));

        assertEquals(0, library.count());
        assertEquals(0, countAll("model_vertices"));
        assertEquals(0, countAll("model_triangles"));
        assertTrue(library.errorLog().get(0).getMessage().contains("simulated disk failure"));
    }

    @Test
    void deletingAModelCascadesToItsVerticesAndTriangles() throws Exception {
        long keep = library.upload(write("keep.obj", "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n")).getModel().getId();
        long remove = library.upload(write("quad.obj", QUAD)).getModel().getId();

        assertTrue(library.delete(remove));

        assertFalse(library.find(remove).isPresent());
        assertEquals(0, repository.countRows("model_vertices", remove));
        assertEquals(0, repository.countRows("model_triangles", remove));
        assertEquals(3, repository.countRows("model_vertices", keep));
        assertEquals(3, countAll("model_vertices"));
    }

    @Test
    void foreignKeysRejectGeometryForAModelThatDoesNotExist() throws Exception {
        try (Statement statement = database.connection().createStatement()) {
            assertThrows(SQLException.class, () -> statement.execute(
                "INSERT INTO model_vertices (model_id, idx, x, y, z) VALUES (999, 0, 0, 0, 0)"));
        }
    }

    @Test
    void renameAndColourAreSavedAndTheColourReachesTheMesh() throws Exception {
        long id = library.upload(write("quad.obj", QUAD)).getModel().getId();

        library.rename(id, "  Pyramid  ");
        library.setColor(id, 0xFF8800);

        ModelRecord model = library.find(id).get();
        assertEquals("Pyramid", model.getName());
        assertEquals(0xFF8800, model.getColor());
        Mesh mesh = library.loadMesh(id);
        for (int t = 0; t < mesh.triangleCount(); t++) {
            assertEquals(0xFF8800, mesh.getColor(t));
        }
        assertThrows(IllegalArgumentException.class, () -> library.rename(id, "   "));
    }

    @Test
    void exportWritesAnObjFileThatLoadsBackToTheSameGeometry() throws Exception {
        long id = library.upload(write("quad.obj", QUAD)).getModel().getId();
        File exported = tempDir.resolve("exported.obj").toFile();

        library.export(id, exported);

        Mesh stored = library.loadMesh(id);
        Mesh reloaded = ObjLoader.load(exported.getPath());
        assertSameGeometry(stored, reloaded, 1e-7);

        UploadResult reuploaded = library.upload(exported);
        assertFalse(reuploaded.isAlreadyInLibrary());
        assertEquals(stored.triangleCount(), reuploaded.getModel().getTriangleCount());
    }

    @Test
    void openingAModelThatWasDeletedIsLogged() throws Exception {
        long id = library.upload(write("quad.obj", QUAD)).getModel().getId();
        library.delete(id);

        assertThrows(SQLException.class, () -> library.open(id));

        assertEquals("OPEN", library.errorLog().get(0).getOperation());
    }

    @Test
    void startupModelIsTheMostRecentlyOpenedOrElseTheFirstUploaded() throws Exception {
        long a = library.upload(write("a.obj", "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n")).getModel().getId();
        long b = library.upload(write("b.obj", QUAD)).getModel().getId();
        assertEquals(a, library.startupModel().get().getId());

        library.open(b);
        library.open(a);
        library.open(b);

        assertEquals(b, library.startupModel().get().getId());
        List<ModelRecord> recent = library.recent(5);
        assertEquals(2, recent.size());
        assertEquals(b, recent.get(0).getId());
        assertEquals(a, recent.get(1).getId());
    }

    @Test
    void searchIgnoresCaseAndTreatsPercentAndUnderscoreLiterally() throws Exception {
        long teapot = library.upload(write("Utah_Teapot.obj", QUAD)).getModel().getId();
        library.upload(write("UtahXTeapot.obj", "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n"));

        assertEquals(2, library.search("utah").size());
        List<ModelRecord> underscore = library.search("h_t");
        assertEquals(1, underscore.size());
        assertEquals(teapot, underscore.get(0).getId());
        assertEquals(0, library.search("%").size());
        assertEquals(2, library.search("").size());
    }

    @Test
    void seedingUploadsThePreferredModelFirstAndSkipsBrokenFiles() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("models"));
        Files.write(folder.resolve("a_first_alphabetically.obj"), QUAD.getBytes());
        Files.write(folder.resolve("teapot.obj"), "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n".getBytes());
        Files.write(folder.resolve("broken.obj"), "f 1 2 3\n".getBytes());

        int added = library.seedIfEmpty(folder.toFile(), "teapot.obj");

        assertEquals(2, added);
        assertEquals("teapot", library.startupModel().get().getName());
        assertEquals(1, library.errorLog().size());
        assertEquals(0, library.seedIfEmpty(folder.toFile(), "teapot.obj"));
    }

    @Test
    void clearingTheErrorLogRemovesEveryEntry() throws Exception {
        assertThrows(IOException.class, () -> library.upload(tempDir.resolve("nope.obj").toFile()));
        assertEquals(1, library.errorLog().size());

        assertEquals(1, library.clearErrorLog());

        assertTrue(library.errorLog().isEmpty());
    }

    private File write(String name, String content) throws IOException {
        Path path = tempDir.resolve(name);
        Files.write(path, content.getBytes());
        return path.toFile();
    }

    private int countAll(String table) throws SQLException {
        try (Statement statement = database.connection().createStatement();
             java.sql.ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static void assertSameGeometry(Mesh expected, Mesh actual, double tolerance) {
        assertEquals(expected.vertexCount(), actual.vertexCount());
        assertEquals(expected.triangleCount(), actual.triangleCount());
        for (int i = 0; i < expected.vertexCount(); i++) {
            Vec3 e = expected.getVertex(i);
            Vec3 a = actual.getVertex(i);
            assertEquals(e.x, a.x, tolerance);
            assertEquals(e.y, a.y, tolerance);
            assertEquals(e.z, a.z, tolerance);
        }
        for (int t = 0; t < expected.triangleCount(); t++) {
            for (int corner = 0; corner < 3; corner++) {
                assertEquals(expected.vertexIndex(t, corner), actual.vertexIndex(t, corner));
            }
        }
    }

    /** A clock that moves forward one minute every time it is read, so timestamps never tie. */
    private static final class SteppingClock extends Clock {
        private Instant now = Instant.parse("2026-12-03T09:00:00Z");

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }

        @Override
        public synchronized Instant instant() {
            now = now.plusSeconds(60);
            return now;
        }
    }
}
