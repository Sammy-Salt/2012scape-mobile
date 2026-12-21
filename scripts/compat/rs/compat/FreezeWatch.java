package rs.compat;

import java.util.Map;

/**
 * Always-on, near-free freeze detector (one stack sample per second). If the game thread (the one making GL calls) shows the
 * exact same stack for 5 samples in a row, its stack is printed to the log, up to 4 times per run, so a hang such as the
 * world map freeze leaves evidence. It changes no behaviour.
 */
final class FreezeWatch implements Runnable {
    static void startIfRequested() {
        Thread t = new Thread(new FreezeWatch(), "freeze-watch");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static Thread findGameThread() {
        for (Map.Entry<Thread, StackTraceElement[]> t : Thread.getAllStackTraces().entrySet())
            for (StackTraceElement e : t.getValue()) if (e.getClassName().equals("jaggl.OpenGL")) return t.getKey();
        for (Thread t : Thread.getAllStackTraces().keySet()) if ("darkan-game".equals(t.getName())) return t;
        return null;
    }

    public void run() {
        Thread game = null;
        String last = "";
        int same = 0, dumps = 0;
        while (dumps < 4) {
            try {
                Thread.sleep(1000);
                if (game == null || !game.isAlive()) { game = findGameThread(); if (game == null) continue; }
                StackTraceElement[] s = game.getStackTrace();
                StringBuilder sb = new StringBuilder();
                for (StackTraceElement e : s) sb.append(e).append('\n');
                String cur = sb.toString();
                if (cur.length() > 0 && cur.equals(last)) same++; else { same = 0; last = cur; }
                if (same == 4 || same == 24) {
                    dumps++;
                    StringBuilder out = new StringBuilder("[freezewatch] game thread '" + game.getName() + "' " + game.getState()
                            + " with an unchanged stack for " + (same + 1) + " s:\n");
                    for (int i = 0; i < Math.min(30, s.length); i++) out.append("    at ").append(s[i]).append('\n');
                    Thread edt = null;
                    for (Thread t : Thread.getAllStackTraces().keySet()) if (t.getName().startsWith("AWT-EventQueue")) edt = t;
                    if (edt != null) {
                        out.append("[freezewatch] ").append(edt.getName()).append(' ').append(edt.getState()).append(":\n");
                        StackTraceElement[] es = edt.getStackTrace();
                        for (int i = 0; i < Math.min(12, es.length); i++) out.append("    at ").append(es[i]).append('\n');
                    }
                    System.out.println(out);
                    System.out.flush();
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
