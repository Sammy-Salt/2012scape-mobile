package rs.compat;

import java.awt.AWTEvent;
import java.awt.EventQueue;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.Component;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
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
        Profiler.startIfRequested();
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
        // Offline: the bundled single player launcher. Online: set -Drs.main to the client's own main class.
        Class<?> game = Class.forName(System.getProperty("rs.main", "com.rs.SinglePlayerLauncher"));
        Method main = game.getMethod("main", String[].class);
        main.invoke(null, (Object) args);
    }

    private static final class ButtonFixQueue extends EventQueue {
        private int lastButton = MouseEvent.BUTTON1;
        private int logged;
        private int allLogged;

        private int keyLogged;

        @Override
        protected void dispatchEvent(AWTEvent event) {
            if (event instanceof KeyEvent) {
                KeyEvent k = (KeyEvent) event;
                Component source = k.getSource() instanceof Component ? (Component) k.getSource() : null;
                Component target = isGameCanvas(source) ? source : findKeyboardTarget();
                String from = source == null ? "unknown" : source.getClass().getName();
                if (target != null) {
                    try {
                        // Cacio may report the Loader as focus owner even while the game canvas
                        // is visible. Make the canvas focusable, but do not depend on native focus
                        // succeeding: redispatchEvent bypasses the focus-manager pre-dispatch filter.
                        if (!target.isFocusable()) target.setFocusable(true);
                        if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() != target) {
                            target.requestFocusInWindow();
                        }
                        KeyEvent forwarded = new KeyEvent(target, k.getID(), k.getWhen(),
                                k.getModifiers() | k.getModifiersEx(), k.getKeyCode(), k.getKeyChar(),
                                k.getKeyLocation());
                        java.awt.event.KeyListener[] listeners = target.getKeyListeners();
                        int delivered = 0;
                        for (int i = 0; i < listeners.length; i++) {
                            java.awt.event.KeyListener listener = listeners[i];
                            try {
                                if (forwarded.getID() == KeyEvent.KEY_PRESSED) listener.keyPressed(forwarded);
                                else if (forwarded.getID() == KeyEvent.KEY_RELEASED) listener.keyReleased(forwarded);
                                else if (forwarded.getID() == KeyEvent.KEY_TYPED) listener.keyTyped(forwarded);
                                else continue;
                                delivered++;
                                if (keyLogged < 40) {
                                    System.out.println("[SPMain] key callback " + listener.getClass().getName()
                                            + " id=" + forwarded.getID() + " char=" + (int) forwarded.getKeyChar());
                                }
                            } catch (Throwable listenerError) {
                                System.out.println("[SPMain] key listener failed " + listener.getClass().getName()
                                        + ": " + listenerError);
                            }
                        }
                        if (keyLogged++ < 40) {
                            System.out.println("[SPMain] key direct id=" + k.getID() + " code=" + k.getKeyCode()
                                    + " char=" + (int) k.getKeyChar() + " -> " + target.getClass().getName()
                                    + " listeners=" + listeners.length + " delivered=" + delivered);
                        }
                    } catch (Throwable t) {
                        if (keyLogged++ < 40) System.out.println("[SPMain] key dispatch failed: " + t);
                    }
                    return;
                }
                if (keyLogged++ < 40) {
                    System.out.println("[SPMain] key id=" + k.getID() + " code=" + k.getKeyCode()
                            + " char=" + (int) k.getKeyChar() + " on " + from + " (no game canvas)");
                }
            }
            if (event instanceof MouseEvent) {
                MouseEvent e = (MouseEvent) event;
                int id = e.getID();
                if (id != MouseEvent.MOUSE_MOVED && id != MouseEvent.MOUSE_DRAGGED && allLogged++ < 30) {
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
         * Find the visible heavyweight game canvas. Cacio currently injects keyboard
         * events with the outer Loader as their source, bypassing the canvas focus owner.
         */
        private Component findKeyboardTarget() {
            KeyboardFocusManager manager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
            Component focus = manager.getFocusOwner();
            if (isGameCanvas(focus)) return focus;

            Component best = null;
            int bestScore = -1;
            Window[] windows = Window.getWindows();
            for (int i = 0; i < windows.length; i++) {
                Window window = windows[i];
                if (!window.isShowing()) continue;
                Component candidate = findCanvas(window);
                if (candidate != null && canvasScore(candidate) > bestScore) {
                    best = candidate;
                    bestScore = canvasScore(candidate);
                }
            }
            return best;
        }

        private Component findCanvas(Container parent) {
            Component best = isGameCanvas(parent) ? parent : null;
            Component[] children = parent.getComponents();
            for (int i = 0; i < children.length; i++) {
                Component child = children[i];
                if (!child.isVisible() || !child.isEnabled()) continue;
                Component candidate = isGameCanvas(child) ? child : null;
                if (child instanceof Container) {
                    Component nested = findCanvas((Container) child);
                    if (nested != null && (candidate == null
                            || canvasScore(nested) > canvasScore(candidate))) candidate = nested;
                }
                if (candidate != null && (best == null
                        || canvasScore(candidate) > canvasScore(best))) best = candidate;
            }
            return best;
        }

        private boolean isGameCanvas(Component component) {
            if (component == null || !component.isShowing() || !component.isEnabled()) return false;
            String name = component.getClass().getName();
            return name.indexOf("Canvas") >= 0 && name.indexOf("AWTCanvasView") < 0;
        }

        private int canvasScore(Component component) {
            int score = 100;
            if (component.getKeyListeners().length > 0) score += 30;
            if (component instanceof java.awt.Canvas) score += 20;
            return score;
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
