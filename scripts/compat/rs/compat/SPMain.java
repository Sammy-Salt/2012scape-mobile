package rs.compat;

import java.awt.AWTEvent;
import java.awt.EventQueue;
import java.awt.Toolkit;
import java.awt.event.MouseEvent;
import java.lang.reflect.Method;

/**
 * Starts the offline game on the phone.
 *
 * The phone's AWT layer (Cacio) sends mouse presses and releases without saying
 * which button was used (button 0). Plain AWT components do not care, but the
 * Swing panel the client sits in throws "button doesn't exist 0" on every click
 * and drops it. This puts a small filter in front of the AWT event queue that
 * fills in the missing button from the event's modifiers, then starts the game.
 */
public final class SPMain {
    private SPMain() {}

    public static void main(String[] args) throws Exception {
        try {
            Toolkit.getDefaultToolkit().getSystemEventQueue().push(new ButtonFixQueue());
            System.out.println("[SPMain] mouse button fix installed");
        } catch (Throwable t) {
            System.out.println("[SPMain] could not install mouse button fix: " + t);
        }
        Thread geometry = new Thread(new Runnable() {
            public void run() {
                for (int i = 0; i < 6; i++) {
                    try {
                        Thread.sleep(i == 0 ? 45000 : 20000);
                        for (java.awt.Frame f : java.awt.Frame.getFrames()) {
                            System.out.println("[SPMain] window " + f.getClass().getName() + " bounds=" + f.getBounds()
                                    + " insets=" + f.getInsets() + " visible=" + f.isVisible()
                                    + " screen=" + Toolkit.getDefaultToolkit().getScreenSize());
                        }
                    } catch (Throwable t) {
                        return;
                    }
                }
            }
        }, "SPMain-geometry");
        geometry.setDaemon(true);
        geometry.start();
        Class<?> game = Class.forName("com.rs.SinglePlayerLauncher");
        Method main = game.getMethod("main", String[].class);
        main.invoke(null, (Object) args);
    }

    private static final class ButtonFixQueue extends EventQueue {
        private int lastButton = MouseEvent.BUTTON1;
        private int logged;
        private int allLogged;

        @Override
        protected void dispatchEvent(AWTEvent event) {
            if (event instanceof MouseEvent) {
                MouseEvent e = (MouseEvent) event;
                int id = e.getID();
                if (id != MouseEvent.MOUSE_MOVED && id != MouseEvent.MOUSE_DRAGGED && allLogged++ < 80) {
                    System.out.println("[SPMain] mouse id=" + id + " button=" + e.getButton() + " mods=" + e.getModifiers()
                            + "/" + e.getModifiersEx() + " at " + e.getX() + "," + e.getY() + " screen " + e.getXOnScreen()
                            + "," + e.getYOnScreen() + " on " + e.getSource().getClass().getName());
                }
                if (e.getButton() == MouseEvent.NOBUTTON
                        && (id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_RELEASED
                        || id == MouseEvent.MOUSE_CLICKED)) {
                    int mods = e.getModifiers() | e.getModifiersEx();
                    int button;
                    if ((mods & (MouseEvent.BUTTON3_MASK | MouseEvent.BUTTON3_DOWN_MASK)) != 0) {
                        button = MouseEvent.BUTTON3;
                    } else if ((mods & (MouseEvent.BUTTON2_MASK | MouseEvent.BUTTON2_DOWN_MASK)) != 0) {
                        button = MouseEvent.BUTTON2;
                    } else if ((mods & (MouseEvent.BUTTON1_MASK | MouseEvent.BUTTON1_DOWN_MASK)) != 0) {
                        button = MouseEvent.BUTTON1;
                    } else {
                        button = lastButton; // e.g. a release whose modifiers were already cleared
                    }
                    if (id == MouseEvent.MOUSE_PRESSED) lastButton = button;
                    if (logged++ < 6) {
                        System.out.println("[SPMain] filled in mouse button " + button + " for event id " + id);
                    }
                    event = new MouseEvent((java.awt.Component) e.getSource(), id, e.getWhen(), e.getModifiers(),
                            e.getX(), e.getY(), e.getClickCount(), e.isPopupTrigger(), button);
                }
            }
            super.dispatchEvent(event);
        }
    }
}
