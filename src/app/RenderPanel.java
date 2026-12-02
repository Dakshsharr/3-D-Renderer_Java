package app;

import renderer.Framebuffer;
import javax.swing.JPanel;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;

public final class RenderPanel extends JPanel {

    private static final Color HUD_BRIGHT = new Color(0xF2, 0xF2, 0xF2);
    private static final Color HUD_DIM = new Color(0xC4, 0xC4, 0xC4);
    private static final Color HUD_OUTLINE = new Color(0, 0, 0, 200);
    private static final Font MODEL_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 14);
    private static final String MONOSPACED_FAMILY = chooseMonospacedFamily();
    private static final Font DATA_FONT = new Font(MONOSPACED_FAMILY, Font.PLAIN, 12);
    private static final Font HELP_KEY_FONT = new Font(MONOSPACED_FAMILY, Font.BOLD, 12);
    private static final Font HINT_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 11).deriveFont(11.5f);
    private static final String[] HELP_KEYS = {
        "drag", "wheel", "W", "space", "R", "F11", "Ctrl+O", "Ctrl+L", "H"
    };
    private static final String[] HELP_DESCRIPTIONS = {
        "orbit", "zoom", "wireframe", "spin", "reset view", "fullscreen", "upload model", "model library",
        "hide this help"
    };

    private static String chooseMonospacedFamily() {
        String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment()
                                                .getAvailableFontFamilyNames();
        String[] preferred = {"Consolas", "Menlo", "DejaVu Sans Mono"};
        for (String preferredFamily : preferred) {
            for (String availableFamily : available) {
                if (preferredFamily.equalsIgnoreCase(availableFamily)) {
                    return availableFamily;
                }
            }
        }
        return Font.MONOSPACED;
    }

    private final Dimension preferred;
    private Framebuffer front;
    private final Object lock = new Object();
    private volatile HudInfo hud;
    private volatile int viewWidth;
    private volatile int viewHeight;

    public RenderPanel(int width, int height) {
        this.preferred = new Dimension(width, height);
        this.front = new Framebuffer(width, height);
        this.viewWidth = width;
        this.viewHeight = height;
        setBackground(new Color(0x202020));
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                viewWidth = getWidth();
                viewHeight = getHeight();
            }
        });
    }

    /** Called by the render thread when a frame is finished. */
    public void present(Framebuffer finished) {
        synchronized (lock) {
            if (front.getWidth() != finished.getWidth()
                    || front.getHeight() != finished.getHeight()) {
                front = new Framebuffer(finished.getWidth(), finished.getHeight());
            }
            front.copyColorsFrom(finished);
        }
        repaint();
    }

    public int getViewWidth() {
        return viewWidth;
    }

    public int getViewHeight() {
        return viewHeight;
    }

    public void setHud(HudInfo hud) {
        this.hud = hud;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        synchronized (lock) {
            g.drawImage(front.getImage(), 0, 0, null);
        }

        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                            RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        HudInfo info = hud;
        if (info == null || !info.isHudVisible()) {
            return;
        }

        drawModelName(g2, info);
        drawStats(g2, info);
        if (info.isHelpVisible() && getWidth() >= 480 && getHeight() >= 360) {
            drawHelp(g2);
        } else {
            drawHint(g2);
        }
    }

    private void drawModelName(Graphics2D g2, HudInfo info) {
        g2.setFont(MODEL_FONT);
        drawOutlinedString(g2, info.getModelName(), 18, 30, HUD_BRIGHT);
    }

    private void drawStats(Graphics2D g2, HudInfo info) {
        String[] labels = {"fps", "frame", "tris", "res", "mode"};
        String[] values = {
            HudFormat.formatFps(info.getFps()),
            HudFormat.formatFrameTime(info.getRenderMs()),
            HudFormat.formatTriangles(info.getTrianglesDrawn(), info.getTotalTriangles()),
            HudFormat.formatResolution(info.getRenderWidth(), info.getRenderHeight()),
            info.getModeName()
        };
        Color[] valueColors = {
            HudFormat.fpsColor(info.getFps()), HUD_BRIGHT, HUD_BRIGHT, HUD_BRIGHT, HUD_BRIGHT
        };

        g2.setFont(DATA_FONT);
        FontMetrics metrics = g2.getFontMetrics();
        int valueRight = getWidth() - 18;
        int labelRight = valueRight - 150;
        for (int i = 0; i < labels.length; i++) {
            int baseline = 28 + i * 18;
            drawOutlinedString(g2, labels[i], labelRight - metrics.stringWidth(labels[i]),
                               baseline, HUD_DIM);
            drawOutlinedString(g2, values[i], valueRight - metrics.stringWidth(values[i]),
                               baseline, valueColors[i]);
        }
    }

    private void drawHint(Graphics2D g2) {
        g2.setFont(HINT_FONT);
        drawOutlinedString(g2, "H  controls", 18, getHeight() - 18,
                           new Color(255, 255, 255, 153));
    }

    private void drawHelp(Graphics2D g2) {
        int lastBaseline = getHeight() - 18;
        int firstBaseline = lastBaseline - (HELP_KEYS.length - 1) * 18;
        g2.setColor(new Color(255, 255, 255, 70));
        g2.setStroke(new java.awt.BasicStroke(2));
        g2.draw(new Line2D.Float(18, firstBaseline - 12, 18, lastBaseline + 4));

        for (int i = 0; i < HELP_KEYS.length; i++) {
            int baseline = firstBaseline + i * 18;
            g2.setFont(HELP_KEY_FONT);
            drawOutlinedString(g2, HELP_KEYS[i], 30, baseline, HUD_BRIGHT);
            g2.setFont(DATA_FONT);
            drawOutlinedString(g2, HELP_DESCRIPTIONS[i], 110, baseline, HUD_DIM);
        }
    }

    private static void drawOutlinedString(Graphics2D g2, String text,
                                          float x, float baseline, Color color) {
        g2.setColor(HUD_OUTLINE);
        g2.drawString(text, x - 1, baseline);
        g2.drawString(text, x + 1, baseline);
        g2.drawString(text, x, baseline - 1);
        g2.drawString(text, x, baseline + 1);
        g2.drawString(text, x + 1, baseline + 1);
        g2.setColor(color);
        g2.drawString(text, x, baseline);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(preferred);
    }
}
