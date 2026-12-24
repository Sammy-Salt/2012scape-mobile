package net.kdt.pojavlaunch;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * The game settings chosen on the Settings screen. Every default equals what the app did before the
 * setting existed, and nothing here changes by itself: values only differ once the user picks them.
 */
public final class ScapeSettings {
    private ScapeSettings() {}

    private static SharedPreferences prefs(Context c) {
        return PreferenceManager.getDefaultSharedPreferences(c);
    }

    private static int intPref(Context c, String key, int def) {
        try {
            return Integer.parseInt(prefs(c).getString(key, String.valueOf(def)));
        } catch (Exception e) {
            return def;
        }
    }

    /** Width of the game's virtual screen; 0 means the phone's own width (capped). */
    public static int renderWidth(Context c) {
        String v = prefs(c).getString("renderRes", "1200");
        if ("native".equals(v)) return 0;
        return intPref(c, "renderRes", 1200);
    }

    public static boolean profile(Context c) { return prefs(c).getBoolean("profileGame", false); }
    public static boolean gpuRenderer(Context c) { return prefs(c).getBoolean("gpuRenderer", true); }
    public static boolean glThread(Context c) { return prefs(c).getBoolean("glThread", true); }
    public static boolean shadowMap(Context c) { return prefs(c).getBoolean("shadowMap", true); }
    public static boolean noFrameSleep(Context c) { return prefs(c).getBoolean("noFrameSleep", true); }
    public static boolean pinFastCores(Context c) { return prefs(c).getBoolean("pinFastCores", false); }
    public static boolean showStats(Context c) { return prefs(c).getBoolean("showStats", false); }
    public static int fpsCap(Context c) { return intPref(c, "fpsCap", 60); }
    /** Interface size slider, 100-200 (percent). */
    public static int uiScalePercent(Context c) {
        int v;
        try { v = prefs(c).getInt("uiScale", 100); } catch (ClassCastException e) { v = intPref(c, "uiScale", 100); }
        return Math.max(100, Math.min(200, v));
    }
    public static boolean devCommands(Context c) { return prefs(c).getBoolean("devCommands", false); }
    public static boolean skipLogin(Context c) { return prefs(c).getBoolean("skipLogin", true); }
    public static int botPercent(Context c) { return intPref(c, "botCount", 100); }
    public static float hudScale(Context c) { return intPref(c, "hudSize", 100) / 100f; }
    public static float hudAlpha(Context c) { return intPref(c, "hudOpacity", 100) / 100f; }
    public static boolean hudOnLeft(Context c) { return "left".equals(prefs(c).getString("hudSide", "right")); }

    /** Java runtime tuning flags, only the ones the user picked (default adds nothing). */
    public static java.util.List<String> runtimeFlags(Context c) {
        java.util.List<String> flags = new java.util.ArrayList<>();
        String gc = prefs(c).getString("gcMode", "default");
        if ("serial".equals(gc)) flags.add("-XX:+UseSerialGC");
        else if ("parallel".equals(gc)) flags.add("-XX:+UseParallelGC");
        String jit = prefs(c).getString("jitMode", "default");
        if ("fast".equals(jit)) flags.add("-XX:TieredStopAtLevel=1");
        if ("steady".equals(jit)) {
            // Stops the optimizer from betting on code paths it has only seen so far; it then does not have to
            // throw its work away (and run slow code while rebuilding it) every time the scene changes.
            flags.add("-XX:PerMethodTrapLimit=0");
            flags.add("-XX:PerBytecodeTrapLimit=0");
        }
        // Multi-core drawing: only when the user picked a count above one (default is off = the original renderer).
        try {
            int threads = Integer.parseInt(prefs(c).getString("rastThreads", "1"));
            if (threads > 1) flags.add("-Ddarkan.rastthreads=" + Math.min(threads, 6));
        } catch (NumberFormatException ignored) { }
        return flags;
    }

    /** The memory the user chose, or -1 if they never touched the slider. */
    public static int chosenMemoryMb(Context c) {
        SharedPreferences p = prefs(c);
        return p.contains("allocation") ? p.getInt("allocation", -1) : -1;
    }

    /**
     * Scales the bot population of the offline world. The untouched original file is kept next to the
     * live one, so choosing "Normal" always restores the full population.
     */
    public static void applyBots(Context c, File worldDir) {
        File live = new File(worldDir, "data/npcs/simulated-players.json");
        File orig = new File(worldDir, "data/npcs/simulated-players.original.json");
        try {
            if (!live.isFile()) return;
            String text = new String(Files.readAllBytes(live.toPath()), StandardCharsets.UTF_8);
            JSONObject liveJson = new JSONObject(text);
            if (!liveJson.has("scapeBotPercent") || !orig.isFile()) {
                // The live file is the shipped one (first run, or the app was just updated).
                Files.write(orig.toPath(), text.getBytes(StandardCharsets.UTF_8));
            }
            int pct = botPercent(c);
            JSONObject json = new JSONObject(new String(Files.readAllBytes(orig.toPath()), StandardCharsets.UTF_8));
            if (pct != 100) {
                if (pct <= 0) {
                    json.put("enabled", false);
                } else {
                    JSONArray regions = json.optJSONArray("regions");
                    if (regions != null) {
                        for (int i = 0; i < regions.length(); i++) {
                            JSONObject r = regions.getJSONObject(i);
                            if (r.has("count")) r.put("count", r.getInt("count") * pct / 100);
                        }
                    }
                }
                json.put("scapeBotPercent", pct);
            }
            Files.write(live.toPath(), json.toString(2).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            Logger.appendToLog("Warning: could not apply the bot setting: " + e);
        }
    }
}
