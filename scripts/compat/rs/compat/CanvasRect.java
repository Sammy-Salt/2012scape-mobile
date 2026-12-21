package rs.compat;

import java.awt.Component;
import java.awt.Container;
import java.awt.Frame;
import java.awt.Point;
import java.io.File;
import java.io.FileWriter;

/**
 * GPU drawing only (-Ddarkan.gpu=true and -Ddarkan.rectfile=<path>). The client positions its game canvas inside the
 * window (centred in "Fixed" mode, offset in other modes) but the phone's GL surface covers the whole screen, so the
 * picture was drawn at the screen's top-left while touches were mapped relative to the canvas: the pointer was far off.
 * This tells the launcher where the canvas is (screen coordinates and size) so it can place the GL surface exactly on it.
 * Writes "x y w h" to the file whenever it changes (checked 10 times a second).
 */
final class CanvasRect implements Runnable {
    static void startIfRequested() {
        String path = System.getProperty("darkan.rectfile");
        if (!"true".equals(System.getProperty("darkan.gpu")) || path == null) return;
        Thread t = new Thread(new CanvasRect(new File(path)), "SPMain-canvasrect");
        t.setDaemon(true);
        t.start();
    }

    private final File file;
    private String last = "";

    private CanvasRect(File file) { this.file = file; }

    public void run() {
        while (true) {
            try {
                Thread.sleep(100);
                Component c = null;
                for (Frame f : Frame.getFrames()) {
                    if (!f.isVisible()) continue;
                    c = find(f);
                    if (c != null) break;
                }
                if (c == null || !c.isShowing() || c.getWidth() < 50 || c.getHeight() < 50) continue;
                Point p = c.getLocationOnScreen();
                int cy = p.y, ch = c.getHeight();
                // Fixed mode is a 765x553 canvas whose top 50 px are the (hidden) web bar: the surface is bottom-aligned
                // in GL, so a surface 50 px shorter simply crops those rows; mouse coordinates stay consistent.
                if (c.getWidth() == 765 && ch == 553) { cy += 50; ch -= 50; }
                String s = p.x + " " + cy + " " + c.getWidth() + " " + ch;
                if (s.equals(last)) continue;
                last = s;
                File tmp = new File(file.getPath() + ".tmp");
                FileWriter w = new FileWriter(tmp);
                w.write(s);
                w.close();
                if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file); }
                System.out.println("[canvasrect] game canvas at " + s);
            } catch (InterruptedException e) {
                return;
            } catch (Throwable ignored) { }
        }
    }

    private static Component find(Container c) {
        for (Component k : c.getComponents()) {
            if (k.getClass().getName().endsWith("Canvas_Sub1")) return k;
            if (k instanceof Container) {
                Component r = find((Container) k);
                if (r != null) return r;
            }
        }
        return null;
    }
}
