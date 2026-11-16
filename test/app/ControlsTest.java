package app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import javax.swing.JPanel;
import math.Vec3;
import org.junit.jupiter.api.Test;
import renderer.RenderMode;
import scene.Camera;

class ControlsTest {

    private static final double EPSILON = 1e-9;
    private final JPanel source = new JPanel();

    @Test
    void draggingChangesYawAndPitchWithExpectedSigns() {
        Controls controls = new Controls();
        controls.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, 100, 100));
        controls.mouseDragged(mouse(MouseEvent.MOUSE_DRAGGED, 110, 120));

        Camera camera = controls.camera(1);
        assertTrue(camera.getPosition().x < 0);
        assertTrue(camera.getPosition().y > 0);
    }

    @Test
    void pitchIsClampedBelowNinetyDegrees() {
        Controls controls = new Controls();
        controls.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, 0, 0));
        controls.mouseDragged(mouse(MouseEvent.MOUSE_DRAGGED, 0, 100000));
        Vec3 position = controls.camera(1).getPosition();
        double pitch = Math.atan2(position.y, Math.sqrt(position.x * position.x + position.z * position.z));

        assertTrue(pitch < Math.PI / 2);
        assertEquals(Math.toRadians(89), pitch, 1e-9);
    }

    @Test
    void zoomClampsAtMinimumAndMaximumDistances() {
        Controls controls = new Controls();
        controls.mouseWheelMoved(wheel(-100));
        assertEquals(1.5, controls.camera(1).getPosition().length(), EPSILON);

        controls.mouseWheelMoved(wheel(100));
        assertEquals(50, controls.camera(1).getPosition().length(), EPSILON);
    }

    @Test
    void resetRestoresOrbitAndKeysToggleModeAndSpinning() {
        Controls controls = new Controls();
        Vec3 initial = controls.camera(1).getPosition();
        assertEquals(3.5, initial.length(), EPSILON);
        controls.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, 0, 0));
        controls.mouseDragged(mouse(MouseEvent.MOUSE_DRAGGED, 20, 20));
        press(controls, KeyEvent.VK_R);
        assertEquals(initial.x, controls.camera(1).getPosition().x, EPSILON);
        assertEquals(initial.y, controls.camera(1).getPosition().y, EPSILON);
        assertEquals(initial.z, controls.camera(1).getPosition().z, EPSILON);

        assertEquals(RenderMode.SOLID, controls.getMode());
        press(controls, KeyEvent.VK_W);
        assertEquals(RenderMode.WIREFRAME, controls.getMode());
        press(controls, KeyEvent.VK_W);
        assertEquals(RenderMode.SOLID, controls.getMode());

        assertTrue(controls.isSpinning());
        press(controls, KeyEvent.VK_SPACE);
        assertFalse(controls.isSpinning());
        press(controls, KeyEvent.VK_SPACE);
        assertTrue(controls.isSpinning());
    }

    @Test
    void helpAndHudKeysToggleTheirVisibilityIndependently() {
        Controls controls = new Controls();
        assertFalse(controls.isHelpVisible());
        assertTrue(controls.isHudVisible());

        press(controls, KeyEvent.VK_H);
        assertTrue(controls.isHelpVisible());
        press(controls, KeyEvent.VK_F3);
        assertFalse(controls.isHudVisible());
        assertTrue(controls.isHelpVisible());

        press(controls, KeyEvent.VK_H);
        press(controls, KeyEvent.VK_F3);
        assertFalse(controls.isHelpVisible());
        assertTrue(controls.isHudVisible());
    }

    private MouseEvent mouse(int id, int x, int y) {
        return new MouseEvent(source, id, 0, 0, x, y, 1, false);
    }

    private MouseWheelEvent wheel(int rotation) {
        return new MouseWheelEvent(source, MouseEvent.MOUSE_WHEEL, 0, 0,
            0, 0, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, rotation);
    }

    private static void press(Controls controls, int keyCode) {
        controls.keyPressed(new KeyEvent(new JPanel(), KeyEvent.KEY_PRESSED,
            0, 0, keyCode, KeyEvent.CHAR_UNDEFINED));
    }
}
