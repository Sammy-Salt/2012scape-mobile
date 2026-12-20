package rs.compat;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;

/**
 * Diagnostic only (on with "Show performance stats"; never changes game behaviour). Every 3 s it logs
 * [gcwatch] lines: garbage-collection count/pause deltas, and where the game thread (darkan-game) spent its
 * time, sampled every 2 ms (stack only every 10 ms when not running): running, blocked, or waiting/sleeping (with the top frame of the wait). Once, after
 * 20 s, it dumps the fields of the client's FrameLimiter class (found from the game thread's stack).
 */
final class GcWatch implements Runnable {
    static void startIfRequested() {
        if (!"true".equals(System.getProperty("rs.gcwatch"))) return;
        Thread t = new Thread(new GcWatch(), "SPMain-gcwatch");
        t.setDaemon(true);
        t.start();
    }

    private final Map<String, long[]> lastGc = new HashMap<String, long[]>();
    private boolean dumped, listed;
    private Map<String, Integer> tops;
    private long lastStack, lastFind;

    public void run() {
        System.out.println("[gcwatch] on");
        long start = System.currentTimeMillis();
        long next = start + 3000;
        Map<String, Integer> states = new HashMap<String, Integer>();
        Map<String, Integer> waits = new HashMap<String, Integer>();
        tops = new HashMap<String, Integer>();
        Thread game = null;
        while (true) {
            try {
                Thread.sleep(2);
                if ((game == null || !game.isAlive()) && System.currentTimeMillis() - lastFind > 1000) {
                    lastFind = System.currentTimeMillis();
                    game = find("darkan-game");
                    if (game != null) System.out.println("[gcwatch] watching thread " + game.getName());
                }
                if (game != null) {
                    Thread.State st = game.getState();
                    inc(states, st.toString());
                    long tn = System.nanoTime();
                    StackTraceElement[] s = new StackTraceElement[0];
                    // stack walks cost a handshake with the game thread, so take one only every ~10 ms, only when it is not running
                    if (tn - lastStack > 10000000L) { s = game.getStackTrace(); lastStack = tn;
                        if (s.length > 0) inc(tops, s[0].getClassName() + "." + s[0].getMethodName()
                                + (s.length > 1 && s[0].getClassName().equals("jaggl.OpenGL") ? "" : " < " + s[1].getClassName() + "." + s[1].getMethodName() + ":" + s[1].getLineNumber())); }
                    if (st != Thread.State.RUNNABLE && s.length > 0) {
                        StringBuilder w = new StringBuilder(st.toString()).append(' ').append(s[0].getClassName())
                                .append('.').append(s[0].getMethodName());
                        for (int i = 1; i < Math.min(4, s.length); i++)
                            w.append(" < ").append(s[i].getClassName()).append('.').append(s[i].getMethodName())
                                    .append(':').append(s[i].getLineNumber());
                        inc(waits, w.toString());
                    }
                    if (!dumped && System.currentTimeMillis() - start > 20000) {
                        dumped = true;
                        dumpLimiter(game, game.getStackTrace());
                    }
                }
                long now = System.currentTimeMillis();
                if (!listed && now - start > 25000) {
                    listed = true;
                    StringBuilder tb = new StringBuilder("[gcwatch] threads at 25 s:");
                    for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
                        StackTraceElement[] st = e.getValue();
                        tb.append("\n[gcwatch]   ").append(e.getKey().getName()).append(" ").append(e.getKey().getState());
                        for (int i = 0; i < Math.min(3, st.length); i++)
                            tb.append(i == 0 ? "  " : " < ").append(st[i].getClassName()).append('.').append(st[i].getMethodName());
                    }
                    System.out.println(tb);
                }
                if (now >= next) {
                    next = now + 3000;
                    report(states, waits);
                    states.clear();
                    waits.clear();
                }
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static Thread find(String name) {
        for (Thread t : Thread.getAllStackTraces().keySet()) if (name.equals(t.getName())) return t;
        for (Map.Entry<Thread, StackTraceElement[]> t : Thread.getAllStackTraces().entrySet()) { // the thread making GL calls
            for (StackTraceElement e : t.getValue()) if (e.getClassName().equals("jaggl.OpenGL")) return t.getKey();
        }
        return null;
    }

    private static void inc(Map<String, Integer> m, String k) {
        Integer v = m.get(k);
        m.put(k, v == null ? 1 : v + 1);
    }

    private void report(Map<String, Integer> states, Map<String, Integer> waits) {
        StringBuilder sb = new StringBuilder("[gcwatch] game thread samples(2ms): ").append(states);
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            long[] p = lastGc.get(gc.getName());
            long c = gc.getCollectionCount(), t = gc.getCollectionTime();
            sb.append("\n[gcwatch] gc ").append(gc.getName()).append(": +").append(c - (p == null ? 0 : p[0]))
                    .append(" collections, +").append(t - (p == null ? 0 : p[1])).append(" ms pause");
            lastGc.put(gc.getName(), new long[]{c, t});
        }
        // where the game thread was (top frame every 10 ms, any state)
        int total = 0; for (Integer v : tops.values()) total += v;
        sb.append("\n[gcwatch] game thread top frames (").append(total).append(" samples):");
        for (int k = 0; k < 10 && !tops.isEmpty(); k++) {
            String best = null; int bv = 0;
            for (Map.Entry<String, Integer> e : tops.entrySet()) if (e.getValue() > bv) { bv = e.getValue(); best = e.getKey(); }
            sb.append("\n[gcwatch]   top ").append(bv).append("  ").append(best);
            tops.remove(best);
        }
        // top waits
        for (int k = 0; k < 4 && !waits.isEmpty(); k++) {
            String best = null; int bv = 0;
            for (Map.Entry<String, Integer> e : waits.entrySet()) if (e.getValue() > bv) { bv = e.getValue(); best = e.getKey(); }
            sb.append("\n[gcwatch]   ").append(bv).append("  ").append(best);
            waits.remove(best);
        }
        System.out.println(sb);
        System.out.flush();
    }

    private static void dumpLimiter(Thread game, StackTraceElement[] s) {
        try {
            String cn = null;
            for (StackTraceElement e : s) if (e.getClassName().contains("FrameLimiter")) { cn = e.getClassName(); break; }
            if (cn == null) cn = "com.jagex.game.runetek5.client.cycle.FrameLimiter";
            Class<?> c = null;
            try { c = Class.forName(cn, false, game.getContextClassLoader()); } catch (Throwable ignored) { }
            if (c == null) c = Class.forName(cn);
            StringBuilder sb = new StringBuilder("[gcwatch] " + cn + " fields:");
            for (Field f : c.getDeclaredFields()) {
                f.setAccessible(true);
                sb.append("\n[gcwatch]   ").append(f.getType().getSimpleName()).append(' ').append(f.getName());
                if (Modifier.isStatic(f.getModifiers())) sb.append(" = ").append(f.get(null));
            }
            sb.append("\n[gcwatch] methods:");
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) sb.append(' ').append(m.getName());
            System.out.println(sb);
        } catch (Throwable t) {
            System.out.println("[gcwatch] FrameLimiter dump failed: " + t);
        }
    }
}
