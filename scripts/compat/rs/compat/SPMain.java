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
                        dumpClientThreads();
                    } catch (Throwable t) {
                        return;
                    }
                }
            }
        }, "SPMain-geometry");
        geometry.setDaemon(true);
        geometry.start();
        Thread fill = new Thread(new Runnable() {
            public void run() {
                int lastW = -1, lastH = -1;
                while (true) {
                    try {
                        Thread.sleep(700);
                        final java.awt.Dimension scr = Toolkit.getDefaultToolkit().getScreenSize();
                        for (final java.awt.Frame f : java.awt.Frame.getFrames()) {
                            if (!f.isVisible() || f.getWidth() < 300 || f.isUndecorated()) continue;
                            final java.awt.Insets in = f.getInsets();
                            final int x = -in.left, y = -in.top;
                            final int w = scr.width + in.left + in.right, h = scr.height + in.top + in.bottom;
                            java.awt.Rectangle b = f.getBounds();
                            if (b.x == x && b.y == y && b.width == w && b.height == h) continue;
                            EventQueue.invokeLater(new Runnable() {
                                public void run() {
                                    f.setBounds(x, y, w, h);
                                    f.validate();
                                }
                            });
                            if (w != lastW || h != lastH) {
                                System.out.println("[SPMain] filling screen " + scr.width + "x" + scr.height
                                        + " (frame " + w + "x" + h + " at " + x + "," + y + ")");
                                lastW = w; lastH = h;
                            }
                        }
                    } catch (Throwable t) {
                        return;
                    }
                }
            }
        }, "SPMain-fill");
        fill.setDaemon(true);
        fill.start();
        Class<?> game = Class.forName("com.rs.SinglePlayerLauncher");
        Method main = game.getMethod("main", String[].class);
        main.invoke(null, (Object) args);
    }

    /** Prints where the client's own threads are (to tell a busy loop from a stuck one). */
    static void dumpClientThreads() {
        for (java.util.Map.Entry<Thread, StackTraceElement[]> en : Thread.getAllStackTraces().entrySet()) {
            StackTraceElement[] st = en.getValue();
            boolean client = false;
            for (StackTraceElement el : st) {
                String c = el.getClassName();
                if (c.startsWith("com.rs.jagex.") || c.equals("com.rs.Loader") || c.startsWith("com.rs.client")) {
                    client = true;
                    break;
                }
            }
            if (!client) continue;
            StringBuilder sb = new StringBuilder("[SPMain] thread " + en.getKey().getName() + " " + en.getKey().getState());
            for (int i = 0; i < Math.min(6, st.length); i++) sb.append("\n      ").append(st[i]);
            System.out.println(sb);
        }
    }

    private static final class ButtonFixQueue extends EventQueue {
        private int lastButton = MouseEvent.BUTTON1;
        private int logged;
        private int allLogged;

        private int keyLogged;

        @Override
        protected void dispatchEvent(AWTEvent event) {
            if (event instanceof java.awt.event.KeyEvent && keyLogged++ < 80) {
                java.awt.event.KeyEvent k = (java.awt.event.KeyEvent) event;
                System.out.println("[SPMain] key id=" + k.getID() + " code=" + k.getKeyCode() + " char="
                        + (int) k.getKeyChar() + " mods=" + k.getModifiersEx() + " on "
                        + k.getSource().getClass().getName());
            }
            if (event instanceof MouseEvent) {
                MouseEvent e = (MouseEvent) event;
                int id = e.getID();
                if (id != MouseEvent.MOUSE_MOVED && id != MouseEvent.MOUSE_DRAGGED && allLogged++ < 80) {
                    java.awt.Component source = (java.awt.Component) e.getSource();
                    String componentScreen;
                    try {
                        java.awt.Point p = source.getLocationOnScreen();
                        componentScreen = p.x + "," + p.y;
                    } catch (Throwable ignored) {
                        componentScreen = "unavailable";
                    }
                    System.out.println("[SPMain] mouse id=" + id + " button=" + e.getButton() + " mods=" + e.getModifiers()
                            + "/" + e.getModifiersEx() + " local=" + e.getX() + "," + e.getY()
                            + " screen=" + e.getXOnScreen() + "," + e.getYOnScreen()
                            + " componentScreen=" + componentScreen + " bounds=" + source.getBounds()
                            + " on " + source.getClass().getName());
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
            if (event instanceof MouseEvent && !(event instanceof java.awt.event.MouseWheelEvent)
                    && event.getSource() instanceof java.awt.Container) {
                event = retarget((MouseEvent) event);
            }
            super.dispatchEvent(event);
        }

        /**
         * The phone's AWT layer hands every mouse event to the outer window/panel instead of the
         * heavyweight canvas the game actually listens on. Forward the event to the component
         * under the pointer so the game sees it, like a desktop AWT does.
         */
        private MouseEvent retarget(MouseEvent e) {
            try {
                java.awt.Container src = (java.awt.Container) e.getSource();
                java.awt.Component deep = javax.swing.SwingUtilities.getDeepestComponentAt(src, e.getX(), e.getY());
                if (deep == null || deep == src || deep.isLightweight() || deep.getMouseListeners().length == 0) {
                    return e;
                }
                java.awt.Point p = javax.swing.SwingUtilities.convertPoint(src, e.getX(), e.getY(), deep);
                if (retargeted++ < 8) {
                    System.out.println("[SPMain] retarget id=" + e.getID() + " " + src.getClass().getName() + " -> "
                            + deep.getClass().getName() + " at " + p.x + "," + p.y);
                }
                return new MouseEvent(deep, e.getID(), e.getWhen(), e.getModifiers() | e.getModifiersEx(), p.x, p.y,
                        e.getXOnScreen(), e.getYOnScreen(), e.getClickCount(), e.isPopupTrigger(), e.getButton());
            } catch (Throwable t) {
                return e;
            }
        }
        private int retargeted;
    }
}
