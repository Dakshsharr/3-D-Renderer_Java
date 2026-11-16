package app;

import renderer.Framebuffer;
import javax.swing.JPanel;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

public final class RenderPanel extends JPanel {

    private static final Font HUD_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 13);

    private final Dimension preferred;
    private Framebuffer front;
    private final Object lock = new Object();
    private volatile String[] hud = new String[0];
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

    public void setHud(String... lines) {
        this.hud = lines;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        synchronized (lock) {
            g.drawImage(front.getImage(), 0, 0, null);
        }

        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                            RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(HUD_FONT);
        int y = 20;
        for (String line : hud) {
            g2.setColor(Color.BLACK);          
            g2.drawString(line, 11, y + 1);
            g2.setColor(Color.WHITE);
            g2.drawString(line, 10, y);
            y += 16;
        }
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(preferred);
    }
}
