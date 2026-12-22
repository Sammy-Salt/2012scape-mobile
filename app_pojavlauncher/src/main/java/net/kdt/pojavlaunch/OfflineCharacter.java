package net.kdt.pojavlaunch;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Play Offline characters. A character is just a name (the game keeps no password offline); its save lives under
 * singlerp-saves/ keyed by the lower-case name. The chosen one is passed to the game as -Ddarkan.character.
 */
public final class OfflineCharacter {
    private OfflineCharacter() {
    }

    static File file() {
        return new File(Tools.DIR_DATA, "offline-character.txt");
    }

    /** Name as typed -> the game's username ("sir bob" -> "sir_bob"), or null when it is not allowed. */
    public static String toUsername(String typed) {
        if (typed == null) return null;
        String u = typed.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "_");
        if (!u.matches("[a-z0-9_]{1,12}") || u.startsWith("_") || u.endsWith("_")) return null;
        if (u.equals("root")) return null; // reserved for the developer account
        return u;
    }

    /** "sir_bob" -> "Sir Bob" */
    public static String display(String username) {
        StringBuilder sb = new StringBuilder();
        for (String part : username.split("_")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    public static List<String> existing() {
        List<String> out = new ArrayList<>();
        File[] files = new File(SinglePlayerSetup.saveDir(), "accounts").listFiles();
        if (files != null) {
            Arrays.sort(files);
            for (File f : files) {
                String n = f.getName();
                if (n.endsWith(".json")) {
                    String u = n.substring(0, n.length() - 5);
                    if (toUsername(u) != null) out.add(u);
                }
            }
        }
        return out;
    }

    public static String chosen() {
        try {
            File f = file();
            if (f.isFile()) {
                String u = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
                if (toUsername(u) != null) return u;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void choose(String username) throws java.io.IOException {
        Files.write(file().toPath(), username.getBytes(StandardCharsets.UTF_8));
    }

    /** Removes a character's account, save and highscore entry. Returns true when something was deleted. */
    public static boolean delete(String username) {
        if (toUsername(username) == null) return false;
        boolean any = false;
        for (String dir : new String[]{"accounts", "players", "highscores"}) {
            File f = new File(new File(SinglePlayerSetup.saveDir(), dir), username + ".json");
            if (f.isFile() && f.delete()) any = true;
        }
        if (username.equals(chosen())) file().delete();
        return any;
    }
}
