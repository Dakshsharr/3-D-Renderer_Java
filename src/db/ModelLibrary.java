package db;

import scene.Mesh;
import scene.ObjLoader;
import scene.ObjParseException;
import scene.ObjWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The application's single entry point to the database. It uploads, opens,
 * exports and deletes models, and writes any failure to the error log.
 *
 * Every public method is synchronized because the Swing thread and background
 * loaders share one JDBC connection.
 */
public final class ModelLibrary {

    public static final int DEFAULT_COLOR = 0xCCCCCC;

    // Keep sub-second precision so rapid opens sort in their actual order.
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private final ModelRepository models;
    private final ErrorLogRepository errors;
    private final Clock clock;

    public ModelLibrary(Database database) {
        this(database, Clock.systemDefaultZone());
    }

    /** Tests pass a fixed clock so timestamps are predictable. */
    public ModelLibrary(Database database, Clock clock) {
        this.models = new ModelRepository(database);
        this.errors = new ErrorLogRepository(database);
        this.clock = clock;
    }

    /**
     * Parses an OBJ file and stores the whole model in the database.
     * If the same file (same SHA-256 hash) is already stored, nothing new is
     * saved and the existing model is returned instead.
     */
    public synchronized UploadResult upload(File file) throws IOException, SQLException {
        try {
            if (!file.isFile()) {
                throw new ObjParseException(file.getName(), 0, "file not found");
            }
            String hash = sha256(file);
            Optional<ModelRecord> existing = models.findByHash(hash);
            if (existing.isPresent()) {
                return new UploadResult(existing.get(), true);
            }
            Mesh mesh = ObjLoader.load(file.getPath());
            ModelRecord saved = models.insert(displayName(file), file.getName(), hash,
                                              mesh, DEFAULT_COLOR, now());
            return new UploadResult(saved, false);
        } catch (ObjParseException e) {
            Integer line = e.getLineNumber() > 0 ? e.getLineNumber() : null;
            String reason = e.getReason();
            if (e.getCause() != null && e.getCause().getMessage() != null) {
                reason += " (" + e.getCause().getMessage() + ")";
            }
            log(Operation.UPLOAD, file.getName(), line, reason);
            throw e;
        } catch (IOException | SQLException e) {
            log(Operation.UPLOAD, file.getName(), null, describe(e));
            throw e;
        }
    }

    /** Loads a stored model's geometry and records that it was opened. */
    public synchronized Mesh open(long modelId) throws SQLException {
        Mesh mesh = loadMesh(modelId);
        models.markOpened(modelId, now());
        return mesh;
    }

    /** Loads a stored model's geometry without counting it as an open (used after a colour change). */
    public synchronized Mesh loadMesh(long modelId) throws SQLException {
        try {
            return models.loadMesh(modelId);
        } catch (SQLException e) {
            log(Operation.OPEN, nameOf(modelId), null, describe(e));
            throw e;
        }
    }

    /** Writes a stored model back out as an OBJ file, built entirely from database rows. */
    public synchronized void export(long modelId, File target) throws IOException, SQLException {
        try {
            ModelRecord model = models.findById(modelId)
                .orElseThrow(() -> new SQLException("No model with id " + modelId));
            Mesh mesh = models.loadMesh(modelId);
            ObjWriter.write(mesh, target, model.getName());
        } catch (IOException | SQLException e) {
            log(Operation.EXPORT, target.getName(), null, describe(e));
            throw e;
        }
    }

    public synchronized boolean delete(long modelId) throws SQLException {
        String name = nameOf(modelId);
        try {
            return models.delete(modelId);
        } catch (SQLException e) {
            log(Operation.DELETE, name, null, describe(e));
            throw e;
        }
    }

    public synchronized void rename(long modelId, String newName) throws SQLException {
        String trimmed = newName == null ? "" : newName.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("The name must not be empty");
        }
        models.rename(modelId, trimmed);
    }

    public synchronized void setColor(long modelId, int rgb) throws SQLException {
        models.setColor(modelId, rgb);
    }

    public synchronized Optional<ModelRecord> find(long modelId) throws SQLException {
        return models.findById(modelId);
    }

    public synchronized List<ModelRecord> search(String nameContains) throws SQLException {
        return models.search(nameContains);
    }

    public synchronized List<ModelRecord> recent(int limit) throws SQLException {
        return models.findRecent(limit);
    }

    /** The model to show at startup: the last one opened, or else the first one uploaded. */
    public synchronized Optional<ModelRecord> startupModel() throws SQLException {
        List<ModelRecord> recent = models.findRecent(1);
        return recent.isEmpty() ? models.findFirstUploaded() : Optional.of(recent.get(0));
    }

    public synchronized int count() throws SQLException {
        return models.count();
    }

    /**
     * Fills an empty library with the OBJ files in a folder, uploading
     * {@code firstFileName} first. Files that fail are logged and skipped.
     * Returns how many models were added.
     */
    public synchronized int seedIfEmpty(File folder, String firstFileName) throws SQLException {
        if (models.count() > 0) {
            return 0;
        }
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase().endsWith(".obj"));
        if (files == null) {
            return 0;
        }
        List<File> ordered = new ArrayList<>(Arrays.asList(files));
        ordered.sort((a, b) -> {
            if (a.getName().equals(firstFileName)) return -1;
            if (b.getName().equals(firstFileName)) return 1;
            return a.getName().compareToIgnoreCase(b.getName());
        });
        int added = 0;
        for (File file : ordered) {
            try {
                if (!upload(file).isAlreadyInLibrary()) {
                    added++;
                }
            } catch (IOException e) {
                System.err.println("Skipped " + file.getName() + ": " + e.getMessage());
            }
        }
        return added;
    }

    public synchronized List<ErrorEntry> errorLog() throws SQLException {
        return errors.findAll();
    }

    public synchronized int clearErrorLog() throws SQLException {
        return errors.clear();
    }

    /** Records a failure. A problem writing the log must never hide the original error. */
    private void log(Operation operation, String fileName, Integer lineNumber, String message) {
        try {
            errors.insert(now(), operation, fileName, lineNumber, message);
        } catch (SQLException e) {
            System.err.println("Could not write to the error log: " + e.getMessage());
        }
    }

    private String nameOf(long modelId) {
        try {
            return models.findById(modelId).map(ModelRecord::getName).orElse("model #" + modelId);
        } catch (SQLException e) {
            return "model #" + modelId;
        }
    }

    private String now() {
        return LocalDateTime.now(clock).format(TIMESTAMP);
    }

    private static String displayName(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String describe(Exception e) {
        String message = e.getMessage();
        return message == null || message.isEmpty() ? e.getClass().getSimpleName() : message;
    }

    private static String sha256(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in Java", e);
        }
        try (InputStream in = Files.newInputStream(file.toPath())) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }
}
