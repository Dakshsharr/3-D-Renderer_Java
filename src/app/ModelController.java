package app;

import db.ModelLibrary;
import db.ModelRecord;
import db.UploadResult;
import scene.Mesh;
import scene.ObjLoader;
import javax.swing.JColorChooser;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Toolkit;
import java.io.File;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Owns the model currently on screen and carries out every model action:
 * upload, open from the library, export, rename, recolour and delete.
 *
 * Slow work (parsing, database reads and writes) runs on a SwingWorker so the
 * window never freezes; results are applied back on the Swing thread.
 * When no database is available, uploads fall back to loading the file directly.
 */
final class ModelController {

    /** The model being rendered. modelId is null when it is not stored in the database. */
    static final class Loaded {
        final Mesh mesh;
        final String name;
        final Long modelId;

        Loaded(Mesh mesh, String name, Long modelId) {
            this.mesh = mesh;
            this.name = name;
            this.modelId = modelId;
        }
    }

    private final JFrame frame;
    private final ModelLibrary library;               // null when the database is unavailable
    private final AtomicReference<Loaded> current;
    private final Runnable onModelShown;
    private final List<Runnable> libraryListeners = new CopyOnWriteArrayList<>();
    private File lastDirectory;
    private boolean busy;

    ModelController(JFrame frame, ModelLibrary library, Loaded initial, Runnable onModelShown) {
        this.frame = frame;
        this.library = library;
        this.current = new AtomicReference<>(initial);
        this.onModelShown = onModelShown;
        File models = new File("models");
        this.lastDirectory = models.isDirectory() ? models : new File(".");
        updateTitle();
    }

    /** Read by the render loop every frame. */
    Loaded current() {
        return current.get();
    }

    boolean hasLibrary() {
        return library != null;
    }

    ModelLibrary library() {
        return library;
    }

    /** Called whenever the stored models change, so open windows can refresh. */
    void addLibraryListener(Runnable listener) {
        libraryListeners.add(listener);
    }

    // ----------------------------------------------------------------- upload / open

    /** Shows a file chooser, then uploads (or, without a database, opens) the chosen file. */
    void chooseAndUpload(Component dialogParent) {
        JFileChooser chooser = new JFileChooser(lastDirectory);
        chooser.setDialogTitle(hasLibrary() ? "Upload 3D model to library" : "Open 3D model");
        chooser.setFileFilter(new FileNameExtensionFilter("Wavefront OBJ (*.obj)", "obj"));
        if (chooser.showOpenDialog(dialogParent) == JFileChooser.APPROVE_OPTION) {
            uploadAndOpen(chooser.getSelectedFile(), dialogParent);
        }
    }

    /** Stores the file in the database and then shows the stored copy. */
    void uploadAndOpen(File file, Component dialogParent) {
        if (file.getParentFile() != null) {
            lastDirectory = file.getParentFile();
        }
        if (!hasLibrary()) {
            openFileDirectly(file, dialogParent);
            return;
        }
        runInBackground("Uploading " + file.getName() + "...", dialogParent, new Job<Object[]>() {
            @Override
            public Object[] work() throws Exception {
                UploadResult result = library.upload(file);
                Mesh mesh = library.open(result.getModel().getId());
                return new Object[] { result, mesh };
            }

            @Override
            public void succeeded(Object[] value) {
                UploadResult result = (UploadResult) value[0];
                ModelRecord model = result.getModel();
                show(new Loaded((Mesh) value[1], model.getName(), model.getId()));
                fireLibraryChanged();
                if (result.isAlreadyInLibrary()) {
                    JOptionPane.showMessageDialog(dialogParent,
                        file.getName() + " is already in the library as \"" + model.getName()
                            + "\".\nNothing new was saved; the stored copy is now open.",
                        "Already in library", JOptionPane.INFORMATION_MESSAGE);
                }
            }

            @Override
            public String failureTitle() {
                return "Upload failed";
            }
        });
    }

    /** Loads a stored model's vertices and triangles from the database and shows it. */
    void openFromLibrary(long modelId, Component dialogParent) {
        runInBackground("Loading model from database...", dialogParent, new Job<Object[]>() {
            @Override
            public Object[] work() throws Exception {
                ModelRecord model = library.find(modelId)
                    .orElseThrow(() -> new SQLException("That model is no longer in the library."));
                return new Object[] { model, library.open(modelId) };
            }

            @Override
            public void succeeded(Object[] value) {
                ModelRecord model = (ModelRecord) value[0];
                show(new Loaded((Mesh) value[1], model.getName(), model.getId()));
                fireLibraryChanged();   // open count and last-opened time changed
            }

            @Override
            public String failureTitle() {
                return "Open failed";
            }
        });
    }

    private void openFileDirectly(File file, Component dialogParent) {
        runInBackground("Loading " + file.getName() + "...", dialogParent, new Job<Mesh>() {
            @Override
            public Mesh work() throws Exception {
                return ObjLoader.load(file.getPath());
            }

            @Override
            public void succeeded(Mesh mesh) {
                show(new Loaded(mesh, file.getName(), null));
            }

            @Override
            public String failureTitle() {
                return "Open failed";
            }
        });
    }

    // ----------------------------------------------------------------- export

    void exportCurrent() {
        Loaded shown = current.get();
        if (!hasLibrary()) {
            showError(frame, "Export failed", "Export needs the model library, but the database is not available.");
            return;
        }
        if (shown.modelId == null) {
            showError(frame, "Export failed", "\"" + shown.name + "\" is not stored in the library, so it cannot be exported.");
            return;
        }
        export(shown.modelId, shown.name, frame);
    }

    /** Asks where to save, then writes an OBJ file built from the model's database rows. */
    void export(long modelId, String modelName, Component dialogParent) {
        JFileChooser chooser = new JFileChooser(lastDirectory);
        chooser.setDialogTitle("Export \"" + modelName + "\" as OBJ");
        chooser.setFileFilter(new FileNameExtensionFilter("Wavefront OBJ (*.obj)", "obj"));
        chooser.setSelectedFile(new File(lastDirectory, safeFileName(modelName) + ".obj"));
        if (chooser.showSaveDialog(dialogParent) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File chosen = chooser.getSelectedFile();
        File target = chosen.getName().toLowerCase().endsWith(".obj")
            ? chosen : new File(chosen.getParentFile(), chosen.getName() + ".obj");
        if (target.exists()) {
            int answer = JOptionPane.showConfirmDialog(dialogParent,
                target.getName() + " already exists. Replace it?", "Confirm export",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.YES_OPTION) {
                return;
            }
        }
        if (target.getParentFile() != null) {
            lastDirectory = target.getParentFile();
        }
        runInBackground("Exporting " + modelName + "...", dialogParent, new Job<File>() {
            @Override
            public File work() throws Exception {
                library.export(modelId, target);
                return target;
            }

            @Override
            public void succeeded(File written) {
                JOptionPane.showMessageDialog(dialogParent,
                    "Exported \"" + modelName + "\" to\n" + written.getAbsolutePath(),
                    "Export complete", JOptionPane.INFORMATION_MESSAGE);
            }

            @Override
            public String failureTitle() {
                return "Export failed";
            }
        });
    }

    // ----------------------------------------------------------------- edit / delete

    void rename(ModelRecord model, Component dialogParent) {
        Object answer = JOptionPane.showInputDialog(dialogParent, "New name:", "Rename model",
            JOptionPane.PLAIN_MESSAGE, null, null, model.getName());
        if (answer == null) {
            return;
        }
        String newName = answer.toString().trim();
        if (newName.isEmpty()) {
            showError(dialogParent, "Rename failed", "The name must not be empty.");
            return;
        }
        try {
            library.rename(model.getId(), newName);
        } catch (SQLException e) {
            showError(dialogParent, "Rename failed", e.getMessage());
            return;
        }
        Loaded shown = current.get();
        if (shown.modelId != null && shown.modelId == model.getId()) {
            current.set(new Loaded(shown.mesh, newName, shown.modelId));
            updateTitle();
        }
        fireLibraryChanged();
    }

    void changeColour(ModelRecord model, Component dialogParent) {
        Color chosen = JColorChooser.showDialog(dialogParent,
            "Colour for \"" + model.getName() + "\"", new Color(model.getColor()));
        if (chosen == null) {
            return;
        }
        int rgb = chosen.getRGB() & 0xFFFFFF;
        try {
            library.setColor(model.getId(), rgb);
        } catch (SQLException e) {
            showError(dialogParent, "Colour change failed", e.getMessage());
            return;
        }
        fireLibraryChanged();

        Loaded shown = current.get();
        if (shown.modelId != null && shown.modelId == model.getId()) {
            // Reload so the on-screen model picks up the colour stored in the database.
            runInBackground("Applying colour...", dialogParent, new Job<Mesh>() {
                @Override
                public Mesh work() throws Exception {
                    return library.loadMesh(model.getId());
                }

                @Override
                public void succeeded(Mesh mesh) {
                    Loaded now = current.get();
                    if (now.modelId != null && now.modelId == model.getId()) {
                        current.set(new Loaded(mesh, now.name, now.modelId));
                    }
                }

                @Override
                public String failureTitle() {
                    return "Colour change failed";
                }
            });
        }
    }

    void delete(ModelRecord model, Component dialogParent) {
        int answer = JOptionPane.showConfirmDialog(dialogParent,
            "Delete \"" + model.getName() + "\" from the library?\n"
                + "Its " + model.getVertexCount() + " vertices and " + model.getTriangleCount()
                + " triangles will be removed from the database.",
            "Delete model", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            library.delete(model.getId());
        } catch (SQLException e) {
            showError(dialogParent, "Delete failed", e.getMessage() + "\n\nDetails were saved to the error log.");
            return;
        }
        Loaded shown = current.get();
        if (shown.modelId != null && shown.modelId == model.getId()) {
            // Keep showing the copy in memory, but it is no longer linked to the database.
            current.set(new Loaded(shown.mesh, shown.name + " (deleted)", null));
            updateTitle();
        }
        fireLibraryChanged();
    }

    // ----------------------------------------------------------------- helpers

    private void show(Loaded loaded) {
        current.set(loaded);
        updateTitle();
        onModelShown.run();
    }

    private void updateTitle() {
        frame.setTitle("3D renderer - " + current.get().name);
    }

    private void fireLibraryChanged() {
        for (Runnable listener : libraryListeners) {
            listener.run();
        }
    }

    private interface Job<T> {
        T work() throws Exception;
        void succeeded(T value);
        String failureTitle();
    }

    /** Runs one job at a time in the background, with a wait cursor while it runs. */
    private <T> void runInBackground(String status, Component requestedParent, Job<T> job) {
        Component dialogParent = requestedParent != null ? requestedParent : frame;
        if (busy) {
            Toolkit.getDefaultToolkit().beep();
            return;
        }
        busy = true;
        setWaitCursor(dialogParent, true);
        System.out.println(status);

        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return job.work();
            }

            @Override
            protected void done() {
                busy = false;
                setWaitCursor(dialogParent, false);
                try {
                    job.succeeded(get());
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    String why = cause instanceof NumberFormatException
                        ? "The file contains a number that can't be read (" + cause.getMessage() + ")."
                        : String.valueOf(cause.getMessage());
                    if (hasLibrary()) {
                        why += "\n\nDetails were saved to the error log (File > Error Log).";
                    }
                    showError(dialogParent, job.failureTitle(), why);
                    fireLibraryChanged();   // the error log changed
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void setWaitCursor(Component dialogParent, boolean waiting) {
        Cursor cursor = waiting ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : null;
        frame.setCursor(cursor);
        if (dialogParent != null && dialogParent != frame) {
            dialogParent.setCursor(cursor);
        }
    }

    static void showError(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private static String safeFileName(String name) {
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return cleaned.isEmpty() ? "model" : cleaned;
    }
}
