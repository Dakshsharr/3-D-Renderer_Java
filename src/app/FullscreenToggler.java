package app;

import java.awt.Rectangle;
import javax.swing.JFrame;
import javax.swing.JMenuBar;

/** Toggles a JFrame between its saved windowed bounds and borderless monitor bounds. */
public final class FullscreenToggler implements Controls.WindowActions {

    private final JFrame frame;
    private final RenderPanel panel;
    private Rectangle windowedBounds;
    private boolean fullscreen;

    public FullscreenToggler(JFrame frame, RenderPanel panel) {
        this.frame = frame;
        this.panel = panel;
    }

    @Override
    public void toggleFullscreen() {
        if (fullscreen) {
            leaveFullscreen();
        } else {
            enterFullscreen();
        }
    }

    @Override
    public void exitFullscreen() {
        if (fullscreen) {
            leaveFullscreen();
        }
    }

    private void enterFullscreen() {
        windowedBounds = frame.getBounds();
        Rectangle monitorBounds = frame.getGraphicsConfiguration().getBounds();
        frame.dispose();
        frame.setUndecorated(true);
        JMenuBar menuBar = frame.getJMenuBar();
        if (menuBar != null) {
            menuBar.setVisible(false);
        }
        frame.setBounds(monitorBounds);
        frame.setVisible(true);
        fullscreen = true;
        panel.requestFocusInWindow();
    }

    private void leaveFullscreen() {
        frame.dispose();
        frame.setUndecorated(false);
        JMenuBar menuBar = frame.getJMenuBar();
        if (menuBar != null) {
            menuBar.setVisible(true);
        }
        if (windowedBounds != null) {
            frame.setBounds(windowedBounds);
        }
        frame.setVisible(true);
        fullscreen = false;
        panel.requestFocusInWindow();
    }
}
