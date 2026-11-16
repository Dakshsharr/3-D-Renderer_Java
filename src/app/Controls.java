package app;

import math.Vec3;
import renderer.RenderMode;
import scene.Camera;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;

public final class Controls extends MouseAdapter implements KeyListener {

    public interface WindowActions {
        void toggleFullscreen();
        void exitFullscreen();
    }

    private static final double DRAG_SPEED = 0.01;                    
    private static final double ZOOM_STEP = 1.1;                      
    private static final double MAX_PITCH = Math.toRadians(89);       
    private static final double MIN_DISTANCE = 1.5;
    private static final double MAX_DISTANCE = 50;
    private static final double START_DISTANCE = 3.5;

    private final Vec3 target = Vec3.ZERO;

    private double yaw = 0;
    private double pitch = 0;
    private double distance = START_DISTANCE;
    private boolean spinning = true;
    private RenderMode mode = RenderMode.SOLID;
    private boolean helpVisible;
    private boolean hudVisible = true;
    private WindowActions windowActions;

    private int lastX;   
    private int lastY;


    public synchronized Camera camera(double aspect) {
        double horizontal = Math.cos(pitch);
        Vec3 offset = new Vec3(
            horizontal * Math.sin(yaw),
            Math.sin(pitch),
            -horizontal * Math.cos(yaw)).mul(distance);
        return new Camera(target.add(offset), target, 60, aspect, 0.1, 100);
    }

    public synchronized boolean isSpinning() {
        return spinning;
    }

    public synchronized RenderMode getMode() {
        return mode;
    }

    public synchronized boolean isHelpVisible() {
        return helpVisible;
    }

    public synchronized boolean isHudVisible() {
        return hudVisible;
    }

    public synchronized void resetView() {
        yaw = 0;
        pitch = 0;
        distance = START_DISTANCE;
    }

    public synchronized void setWindowActions(WindowActions windowActions) {
        this.windowActions = windowActions;
    }

    @Override
    public void mousePressed(MouseEvent e) {
        lastX = e.getX();
        lastY = e.getY();
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        int dx = e.getX() - lastX;
        int dy = e.getY() - lastY;
        lastX = e.getX();
        lastY = e.getY();

        synchronized (this) {
            yaw -= dx * DRAG_SPEED;
            pitch = clamp(pitch + dy * DRAG_SPEED, -MAX_PITCH, MAX_PITCH);
        }
    }

    @Override
    public synchronized void mouseWheelMoved(MouseWheelEvent e) {
        double notches = e.getPreciseWheelRotation();   
        distance = clamp(distance * Math.pow(ZOOM_STEP, notches), MIN_DISTANCE, MAX_DISTANCE);
    }

    @Override
    public void keyPressed(KeyEvent e) {
        WindowActions actions;
        int windowAction = 0;
        synchronized (this) {
            switch (e.getKeyCode()) {
                case KeyEvent.VK_SPACE:
                    spinning = !spinning;
                    return;
                case KeyEvent.VK_W:
                    mode = (mode == RenderMode.SOLID) ? RenderMode.WIREFRAME : RenderMode.SOLID;
                    return;
                case KeyEvent.VK_R:
                    resetView();
                    return;
                case KeyEvent.VK_H:
                    helpVisible = !helpVisible;
                    return;
                case KeyEvent.VK_F3:
                    hudVisible = !hudVisible;
                    return;
                case KeyEvent.VK_F11:
                    actions = windowActions;
                    windowAction = 1;
                    break;
                case KeyEvent.VK_ESCAPE:
                    actions = windowActions;
                    windowAction = 2;
                    break;
                default:
                    return;
            }
        }

        if (actions != null) {
            if (windowAction == 1) {
                actions.toggleFullscreen();
            } else {
                actions.exitFullscreen();
            }
        }
    }

    @Override
    public void keyTyped(KeyEvent e) { }

    @Override
    public void keyReleased(KeyEvent e) { }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
