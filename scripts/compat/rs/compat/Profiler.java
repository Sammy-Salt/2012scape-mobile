package rs.compat;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/**
 * Optional sampling profiler (Settings > Advanced > "Profile the game"). Every 30 ms it looks at what each Java
 * thread is doing and, every 15 seconds, prints which threads and methods used the most time, plus which CPU
 * core each busy thread last ran on. The numbers go to the log. It is off unless -Drs.profile=true is given.
 */
final class Profiler implements Runnable {
    private static final long SAMPLE_MS = 30, REPORT_MS = 15000;

    static void startIfRequested() {
        if (!"true".equals(System.getProperty("rs.profile"))) return;
        Thread t = new Thread(new Profiler(), "SPMain-profiler");
        t.setDaemon(true);
        t.start();
    }

    private final Map<String, Integer> threadSamples = new HashMap<String, Integer>();
    private final Map<String, Map<String, Integer>> methods = new HashMap<String, Map<String, Integer>>();
    private Map<String, long[]> lastCpu = new HashMap<String, long[]>();
    private int rounds;
    private final Map<String, Map<String, Integer>> waits = new HashMap<String, Map<String, Integer>>();
    private final Map<String, Integer> waitTotals = new HashMap<String, Integer>();

    public void run() {
        System.out.println("[prof] profiler on; " + cpuInfo());
        long next = System.currentTimeMillis() + REPORT_MS;
        while (true) {
            try {
                Thread.sleep(SAMPLE_MS);
                sample();
                if (System.currentTimeMillis() >= next) {
                    report();
                    next = System.currentTimeMillis() + REPORT_MS;
                }
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static boolean idle(StackTraceElement top) {
        String m = top.getMethodName();
        return top.isNativeMethod() && (m.startsWith("read") || m.startsWith("accept") || m.contains("poll")
                || m.contains("epoll") || m.contains("wait") || m.contains("park") || m.contains("sleep")
                || m.contains("select") || m.contains("socketAccept") || m.contains("recv"));
    }

    private void sample() {
        Map<Thread, StackTraceElement[]> all = Thread.getAllStackTraces();
        for (Map.Entry<Thread, StackTraceElement[]> e : all.entrySet()) {
            Thread th = e.getKey();
            StackTraceElement[] st = e.getValue();
            if (th == Thread.currentThread() || st.length == 0) continue;
            if (th.getState() != Thread.State.RUNNABLE || idle(st[0])) {
                // Not running: remember where it waits (top 4 frames), so we can see what the game thread blocks on.
                String wn = th.getName();
                StringBuilder w = new StringBuilder(th.getState().toString()).append(" ");
                for (int i = 0; i < Math.min(4, st.length); i++) {
                    if (i > 0) w.append(" < ");
                    w.append(st[i].getClassName().substring(st[i].getClassName().lastIndexOf('.') + 1)).append('.').append(st[i].getMethodName());
                }
                inc(waitTotals, wn);
                Map<String, Integer> wm = waits.get(wn);
                if (wm == null) { wm = new HashMap<String, Integer>(); waits.put(wn, wm); }
                inc(wm, w.toString());
                continue;
            }
            String name = th.getName();
            inc(threadSamples, name);
            Map<String, Integer> mm = methods.get(name);
            if (mm == null) { mm = new HashMap<String, Integer>(); methods.put(name, mm); }
            inc(mm, st[0].getClassName() + "." + st[0].getMethodName());
        }
    }

    private static void inc(Map<String, Integer> m, String k) {
        Integer v = m.get(k);
        m.put(k, v == null ? 1 : v + 1);
    }

    private static <T> ArrayList<Map.Entry<String, T>> sorted(Map<String, T> m, final boolean numeric) {
        ArrayList<Map.Entry<String, T>> l = new ArrayList<Map.Entry<String, T>>(m.entrySet());
        Collections.sort(l, new Comparator<Map.Entry<String, T>>() {
            public int compare(Map.Entry<String, T> a, Map.Entry<String, T> b) {
                return Integer.compare(((Integer) b.getValue()).intValue(), ((Integer) a.getValue()).intValue());
            }
        });
        return l;
    }

    private void report() {
        rounds++;
        StringBuilder sb = new StringBuilder("[prof] ---- report ").append(rounds).append(" ----\n");
        // 1) which threads burn CPU, and on which core they last ran
        Map<String, long[]> now = readThreads();
        ArrayList<String> lines = new ArrayList<String>();
        final Map<String, Long> delta = new HashMap<String, Long>();
        for (Map.Entry<String, long[]> e : now.entrySet()) {
            long[] prev = lastCpu.get(e.getKey());
            long d = e.getValue()[0] - (prev == null ? 0 : prev[0]);
            if (d > 0) delta.put(e.getKey(), d);
        }
        ArrayList<String> names = new ArrayList<String>(delta.keySet());
        Collections.sort(names, new Comparator<String>() {
            public int compare(String a, String b) { return delta.get(b).compareTo(delta.get(a)); }
        });
        sb.append("[prof] CPU by thread (percent of one core over 15s, last core):\n");
        for (int i = 0; i < Math.min(8, names.size()); i++) {
            String n = names.get(i);
            sb.append(String.format("[prof]   %5.0f%%  cpu%-2d  %s\n", delta.get(n) / 100.0 / (REPORT_MS / 1000.0) * 100.0,
                    now.get(n)[1], n));
        }
        lastCpu = now;
        sb.append("[prof] ").append(cpuFreq()).append("\n");
        // 2) which methods those Java threads were running
        int shown = 0;
        for (Map.Entry<String, Integer> t : sorted(threadSamples, true)) {
            if (shown++ >= 3) break;
            sb.append("[prof] thread ").append(t.getKey()).append(": ").append(t.getValue()).append(" samples\n");
            int k = 0;
            for (Map.Entry<String, Integer> m : sorted(methods.get(t.getKey()), true)) {
                if (k++ >= 12) break;
                sb.append("[prof]     ").append(m.getValue()).append("  ").append(m.getKey()).append("\n");
            }
        }
        // 3) what the busiest game threads wait on when they are not running
        int wshown = 0;
        for (Map.Entry<String, Integer> t : sorted(threadSamples, true)) {
            if (wshown++ >= 2) break;
            Map<String, Integer> wm = waits.get(t.getKey());
            if (wm == null) continue;
            sb.append("[prof] thread ").append(t.getKey()).append(" NOT running in ").append(waitTotals.get(t.getKey()))
                    .append(" samples (vs ").append(t.getValue()).append(" running); it waits in:\n");
            int k = 0;
            for (Map.Entry<String, Integer> m : sorted(wm, true)) {
                if (k++ >= 6) break;
                sb.append("[prof]     ").append(m.getValue()).append("  ").append(m.getKey()).append("\n");
            }
        }
        System.out.print(sb);
        System.out.flush();
        waits.clear();
        waitTotals.clear();
        threadSamples.clear();
        methods.clear();
    }

    /** thread name -> {cpu ticks (user+system), last core} from /proc */
    private static Map<String, long[]> readThreads() {
        Map<String, long[]> out = new HashMap<String, long[]>();
        File[] tasks = new File("/proc/self/task").listFiles();
        if (tasks == null) return out;
        for (File t : tasks) {
            try {
                String s = read(new File(t, "stat"));
                int a = s.indexOf('('), b = s.lastIndexOf(')');
                String name = s.substring(a + 1, b) + "#" + t.getName();
                String[] f = s.substring(b + 2).split(" ");
                // after ")" the fields start at #3 (state): utime=#14, stime=#15, processor=#39
                long ticks = Long.parseLong(f[11]) + Long.parseLong(f[12]);
                long cpu = Long.parseLong(f[36]);
                out.put(name, new long[]{ticks, cpu});
            } catch (Throwable ignored) { }
        }
        return out;
    }

    private static String read(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[1024];
            int n = in.read(buf);
            return new String(buf, 0, Math.max(0, n));
        } finally {
            in.close();
        }
    }

    private static String cpuInfo() {
        StringBuilder sb = new StringBuilder("cores=" + Runtime.getRuntime().availableProcessors() + " max MHz:");
        for (int i = 0; i < 16; i++) {
            try {
                String v = read(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq")).trim();
                sb.append(" cpu").append(i).append('=').append(Long.parseLong(v) / 1000);
            } catch (Throwable ignored) { }
        }
        return sb.toString();
    }

    private static String cpuFreq() {
        StringBuilder sb = new StringBuilder("now MHz:");
        for (int i = 0; i < 16; i++) {
            try {
                String v = read(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq")).trim();
                sb.append(" cpu").append(i).append('=').append(Long.parseLong(v) / 1000);
            } catch (Throwable ignored) { }
        }
        return sb.toString();
    }
}
