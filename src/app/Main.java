package app;

import db.Database;
import db.ModelLibrary;
import db.ModelRecord;
import math.Vec3;
import renderer.Framebuffer;
import renderer.RenderMode;
import renderer.Renderer;
import scene.Light;
import scene.Mesh;
import scene.ObjLoader;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.KeyEvent;
import java.io.File;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/** Sets up the window and the scene, then runs the render loop on the main thread. */
public final class Main {

    private static final double SPIN_SPEED = 1.2;    
    // There is no benefit to rendering faster than the display can present frames.
    private static final long TARGET_FRAME_MS = 16;

    private static final int RECENT_MODEL_COUNT = 5;

    public static void main(String[] args) throws Exception {
        int width = 800;
        int height = 600;

        Framebuffer backBuffer = new Framebuffer(width, height);
        Renderer renderer = new Renderer(backBuffer);
        Controls controls = new Controls();
        FpsCounter stats = new FpsCounter();
        Light light = new Light(new Vec3(-0.5, 0.7, -1.0), 0.2);

        // Open the model library. If the database cannot be opened, the app still
        // runs and simply loads models straight from files, as before.
        ModelLibrary library = null;
        String databaseProblem = null;
        try {
            Database database = Database.open(Database.DEFAULT_URL);
            Runtime.getRuntime().addShutdownHook(new Thread(database::close));
            library = new ModelLibrary(database);
        } catch (SQLException | RuntimeException e) {
            databaseProblem = e.getMessage();
            System.err.println("Model library unavailable (" + databaseProblem + "). Loading files directly.");
        }

        ModelController.Loaded startModel = startingModel(args, library);
        ModelLibrary libraryForUi = library;
        String problemForUi = databaseProblem;

        AtomicReference<RenderPanel> panelReference = new AtomicReference<>();
        AtomicReference<ModelController> controllerReference = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            RenderPanel panel = new RenderPanel(width, height);
            JFrame frame = new JFrame("3D renderer");
            ModelController controller = new ModelController(frame, libraryForUi, startModel, () -> {
                controls.resetView();
                panel.requestFocusInWindow();
            });
            FullscreenToggler fullscreen = new FullscreenToggler(frame, panel);
            controls.setWindowActions(fullscreen);
            ModelLibraryDialog libraryDialog = controller.hasLibrary() ? new ModelLibraryDialog(frame, controller) : null;
            ErrorLogDialog errorLogDialog = controller.hasLibrary() ? new ErrorLogDialog(frame, controller) : null;

            Action uploadAction = new AbstractAction(controller.hasLibrary() ? "Upload Model..." : "Open Model...") {
                @Override
                public void actionPerformed(java.awt.event.ActionEvent e) {
                    controller.chooseAndUpload(frame);
                }
            };
            Action libraryAction = new AbstractAction("Model Library...") {
                @Override
                public void actionPerformed(java.awt.event.ActionEvent e) {
                    if (libraryDialog != null) {
                        libraryDialog.showLibrary();
                    }
                }
            };
            libraryAction.setEnabled(libraryDialog != null);
            panelReference.set(panel);
            controllerReference.set(controller);

            panel.addMouseListener(controls);
            panel.addMouseMotionListener(controls);
            panel.addMouseWheelListener(controls);
            panel.addKeyListener(controls);
            panel.setFocusable(true);
            panel.setTransferHandler(dropHandler(controller, frame));
            bindShortcut(panel, KeyEvent.VK_O, "upload-model", uploadAction);
            bindShortcut(panel, KeyEvent.VK_L, "model-library", libraryAction);

            frame.setJMenuBar(buildMenu(controller, uploadAction, libraryAction,
                                        errorLogDialog, fullscreen));
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(panel);
            frame.setMinimumSize(new Dimension(480, 360));
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.requestFocusInWindow();

            if (problemForUi != null) {
                // invokeLater so the render loop starts while the warning is open.
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame,
                    "The model library database could not be opened:\n" + problemForUi
                        + "\n\nModels will be opened straight from files and nothing will be saved.",
                    "Database unavailable", JOptionPane.WARNING_MESSAGE));
            }
        });
        RenderPanel panel = panelReference.get();
        ModelController controller = controllerReference.get();

        double angle = 0;
        long lastFrame = System.nanoTime();

        while (true) {
            long frameStart = System.nanoTime();
            double dt = (frameStart - lastFrame) / 1e9;   
            lastFrame = frameStart;

            int viewWidth = panel.getViewWidth();
            int viewHeight = panel.getViewHeight();
            if (viewWidth >= 16 && viewHeight >= 16
                    && (viewWidth != backBuffer.getWidth() || viewHeight != backBuffer.getHeight())) {
                backBuffer = new Framebuffer(viewWidth, viewHeight);
                renderer = new Renderer(backBuffer);
            }
            double aspect = (double) backBuffer.getWidth() / backBuffer.getHeight();

            if (controls.isSpinning()) {
                angle += SPIN_SPEED * dt;
            }

            ModelController.Loaded model = controller.current();
            RenderMode mode = controls.getMode();
            int drawn = renderer.render(model.mesh, light, controls.camera(aspect), angle, mode);
            panel.present(backBuffer);

            stats.tick(System.nanoTime() - frameStart);

            panel.setHud(new HudInfo(
                model.name,
                drawn,
                model.mesh.triangleCount(),
                stats.getFps(),
                stats.getRenderMs(),
                backBuffer.getWidth(),
                backBuffer.getHeight(),
                mode == RenderMode.SOLID ? "solid" : "wireframe",
                controls.isHelpVisible(),
                controls.isHudVisible()));

            long sleepMs = TARGET_FRAME_MS - (System.nanoTime() - frameStart) / 1_000_000;
            try {
                Thread.sleep(Math.max(1, sleepMs));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }


    /**
     * Picks the first model to show. With a database: a path given on the command
     * line is uploaded and opened; otherwise the bundled models are uploaded on the
     * first run and the most recently opened model is shown. Without a database the
     * file is loaded directly, and the built-in cube is the last resort.
     */
    private static ModelController.Loaded startingModel(String[] args, ModelLibrary library) {
        File modelsFolder = new File("models").isDirectory() ? new File("models") : new File("../models");

        if (library != null) {
            if (args.length > 0) {
                try {
                    ModelRecord uploaded = library.upload(new File(args[0])).getModel();
                    return new ModelController.Loaded(library.open(uploaded.getId()),
                                                      uploaded.getName(), uploaded.getId());
                } catch (Exception e) {
                    System.err.println("Could not upload " + args[0] + " (" + e.getMessage()
                                       + "). Details are in File > Error Log.");
                }
            }
            try {
                if (library.count() == 0) {
                    System.out.println("Setting up the model library from " + modelsFolder.getPath() + "...");
                    int added = library.seedIfEmpty(modelsFolder, "utah_teapot.obj");
                    System.out.println("Added " + added + " models to the library.");
                }
                Optional<ModelRecord> start = library.startupModel();
                if (start.isPresent()) {
                    ModelRecord model = start.get();
                    return new ModelController.Loaded(library.open(model.getId()), model.getName(), model.getId());
                }
            } catch (Exception e) {
                System.err.println("Could not load a model from the library (" + e.getMessage() + ").");
            }
            return new ModelController.Loaded(Mesh.cube(), "built-in cube", null);
        }

        String path = args.length > 0 ? args[0] : new File(modelsFolder, "utah_teapot.obj").getPath();
        try {
            return new ModelController.Loaded(ObjLoader.load(path), new File(path).getName(), null);
        } catch (Exception e) {
            System.err.println("Could not load " + path + " (" + e.getMessage() + "). Using the built-in cube.");
            return new ModelController.Loaded(Mesh.cube(), "built-in cube", null);
        }
    }

    private static JMenuBar buildMenu(ModelController controller, Action uploadAction,
                                      Action libraryAction, ErrorLogDialog errorLogDialog,
                                      FullscreenToggler fullscreen) {
        int menuKey = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();

        JMenuItem library = new JMenuItem(libraryAction);
        library.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_L, menuKey));

        JMenuItem upload = new JMenuItem(uploadAction);
        upload.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_O, menuKey));

        JMenu recent = new JMenu("Recent Models");
        recent.setEnabled(controller.hasLibrary());
        recent.addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                fillRecentMenu(recent, controller);
            }
            @Override public void menuDeselected(MenuEvent e) { }
            @Override public void menuCanceled(MenuEvent e) { }
        });

        JMenuItem export = new JMenuItem("Export Current Model...");
        export.setEnabled(controller.hasLibrary());
        export.addActionListener(e -> controller.exportCurrent());

        JMenuItem errorLog = new JMenuItem("Error Log...");
        errorLog.setEnabled(errorLogDialog != null);
        errorLog.addActionListener(e -> errorLogDialog.showLog());

        JMenuItem exit = new JMenuItem("Exit");
        exit.addActionListener(e -> System.exit(0));

        JMenuItem fullscreenItem = new JMenuItem("Fullscreen (F11)");
        fullscreenItem.addActionListener(e -> fullscreen.toggleFullscreen());

        JMenu file = new JMenu("File");
        file.setMnemonic(KeyEvent.VK_F);
        file.add(library);
        file.add(upload);
        file.add(recent);
        file.add(export);
        file.addSeparator();
        file.add(errorLog);
        file.addSeparator();
        file.add(exit);

        JMenu view = new JMenu("View");
        view.add(fullscreenItem);

        JMenuBar bar = new JMenuBar();
        bar.add(file);
        bar.add(view);
        return bar;
    }

    /** Rebuilds File > Recent Models from the database each time the menu opens. */
    private static void fillRecentMenu(JMenu recent, ModelController controller) {
        recent.removeAll();
        List<ModelRecord> models;
        try {
            models = controller.library().recent(RECENT_MODEL_COUNT);
        } catch (SQLException ex) {
            JMenuItem failed = new JMenuItem("Could not read the library");
            failed.setEnabled(false);
            recent.add(failed);
            return;
        }
        if (models.isEmpty()) {
            JMenuItem none = new JMenuItem("No models opened yet");
            none.setEnabled(false);
            recent.add(none);
        }
        for (ModelRecord model : models) {
            JMenuItem item = new JMenuItem(model.getName());
            item.addActionListener(ev -> controller.openFromLibrary(model.getId(), null));
            recent.add(item);
        }
    }

    private static void bindShortcut(RenderPanel panel, int keyCode, String name, Action action) {
        int menuKey = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
             .put(KeyStroke.getKeyStroke(keyCode, menuKey), name);
        panel.getActionMap().put(name, action);
    }

   
    /** Dropping a .obj file onto the window uploads it to the library and opens it. */
    private static TransferHandler dropHandler(ModelController controller, JFrame frame) {
        return new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport support) {
                return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
            }

            @Override
            public boolean importData(TransferSupport support) {
                if (!canImport(support)) {
                    return false;
                }
                try {
                    @SuppressWarnings("unchecked")
                    List<File> files = (List<File>) support.getTransferable()
                                                            .getTransferData(DataFlavor.javaFileListFlavor);
                    if (files.isEmpty()) {
                        return false;
                    }
                    controller.uploadAndOpen(files.get(0), frame);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
        };
    }
}
