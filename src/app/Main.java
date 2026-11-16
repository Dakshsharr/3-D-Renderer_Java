package app;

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
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** Sets up the window and the scene, then runs the render loop on the main thread. */
public final class Main {

    private static final double SPIN_SPEED = 1.2;    
    // There is no benefit to rendering faster than the display can present frames.
    private static final long TARGET_FRAME_MS = 16;

    private static final class Loaded {
        final Mesh mesh;
        final String name;
        Loaded(Mesh mesh, String name) {
            this.mesh = mesh;
            this.name = name;
        }
    }

    public static void main(String[] args) throws Exception {
        int width = 800;
        int height = 600;

        Framebuffer backBuffer = new Framebuffer(width, height);
        Renderer renderer = new Renderer(backBuffer);
        Controls controls = new Controls();
        FpsCounter stats = new FpsCounter();
        Light light = new Light(new Vec3(-0.5, 0.7, -1.0), 0.2);

        AtomicReference<Loaded> current = new AtomicReference<>(startingModel(args));

        AtomicReference<RenderPanel> panelReference = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            RenderPanel panel = new RenderPanel(width, height);
            JFrame frame = new JFrame("3D renderer");
            ModelOpener opener = new ModelOpener(frame, (mesh, file) -> {
                current.set(new Loaded(mesh, file.getName()));
                controls.resetView();
                panel.requestFocusInWindow();
            });
            FullscreenToggler fullscreen = new FullscreenToggler(frame, panel);
            controls.setWindowActions(fullscreen);
            Action openAction = createOpenAction(opener, panel);
            panelReference.set(panel);

            panel.addMouseListener(controls);
            panel.addMouseMotionListener(controls);
            panel.addMouseWheelListener(controls);
            panel.addKeyListener(controls);
            panel.setFocusable(true);
            panel.setTransferHandler(dropHandler(opener));
            bindOpenShortcut(panel, openAction);

            frame.setJMenuBar(buildMenu(openAction, fullscreen));
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(panel);
            frame.setMinimumSize(new Dimension(480, 360));
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.requestFocusInWindow();
        });
        RenderPanel panel = panelReference.get();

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

            Loaded model = current.get();                  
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


    private static Loaded startingModel(String[] args) {
        String path;
        if (args.length > 0) {
            path = args[0];
        } else {
            File modelFromRoot = new File("models/utah_teapot.obj");
            File modelFromSrc = new File("../models/utah_teapot.obj");
            path = modelFromRoot.isFile() ? modelFromRoot.getPath() : modelFromSrc.getPath();
        }
        try {
            return new Loaded(ObjLoader.load(path), new File(path).getName());
        } catch (Exception e) {
            System.err.println("Could not load " + path + " (" + e.getMessage() + "). Using the built-in cube.");
            return new Loaded(Mesh.cube(), "built-in cube");
        }
    }

    private static JMenuBar buildMenu(Action openAction, FullscreenToggler fullscreen) {
        int menuKey = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();   

        JMenuItem open = new JMenuItem(openAction);
        open.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_O, menuKey));

        JMenuItem exit = new JMenuItem("Exit");
        exit.addActionListener(e -> System.exit(0));

        JMenuItem fullscreenItem = new JMenuItem("Fullscreen (F11)");
        fullscreenItem.addActionListener(e -> fullscreen.toggleFullscreen());

        JMenu file = new JMenu("File");
        file.setMnemonic(KeyEvent.VK_F);
        file.add(open);
        file.addSeparator();
        file.add(exit);

        JMenu view = new JMenu("View");
        view.add(fullscreenItem);

        JMenuBar bar = new JMenuBar();
        bar.add(file);
        bar.add(view);
        return bar;
    }

    private static Action createOpenAction(ModelOpener opener, RenderPanel panel) {
        return new AbstractAction("Open model...") {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                opener.chooseAndOpen();
                panel.requestFocusInWindow();
            }
        };
    }

    private static void bindOpenShortcut(RenderPanel panel, Action openAction) {
        int menuKey = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
             .put(KeyStroke.getKeyStroke(KeyEvent.VK_O, menuKey), "open-model");
        panel.getActionMap().put("open-model", openAction);
    }

   
    private static TransferHandler dropHandler(ModelOpener opener) {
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
                    opener.open(files.get(0));
                    return true;
                } catch (Exception e) {
                    return false;
                }
            }
        };
    }
}
