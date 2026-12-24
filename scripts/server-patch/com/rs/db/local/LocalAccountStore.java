package com.rs.db.local;

import com.rs.lib.game.Rights;
import com.rs.lib.model.Account;
import com.rs.lib.util.Utils;

/**
 * Single-player accounts. Java replacement for the original Kotlin object (same static API) with two changes for the
 * phone app:
 *  - the launcher can pick the character: with -Ddarkan.character=<name> every login uses that character, whatever was
 *    typed on the login screen (so a character made in the launcher is the one that is played);
 *  - nobody gets staff rights by typing a name: only the reserved name "root" is OWNER (the worldConfig owner name is no
 *    longer special), everyone else is a normal player, unless the launcher turned on -Ddarkan.admin (developer
 *    commands such as ::god and ::tele).
 * No password is kept or checked, as before.
 */
public final class LocalAccountStore {
    private LocalAccountStore() {
    }

    private static String chosen() {
        String c = System.getProperty("darkan.character");
        return c == null || c.trim().isEmpty() ? null : c;
    }

    private static boolean validName(String username) {
        return username != null && username.matches("[a-z0-9_]{1,12}");
    }

    private static Account make(String username) {
        Account a = new Account(username);
        a.setRights("root".equals(username) || Boolean.getBoolean("darkan.admin") ? Rights.OWNER : Rights.PLAYER);
        return a;
    }

    public static synchronized Account authenticate(String rawUsername, String password) {
        String raw = chosen() != null ? chosen() : (rawUsername == null ? "" : rawUsername);
        String username = Utils.formatPlayerNameForProtocol(raw);
        if (!validName(username)) return null;
        String path = "accounts/" + username + ".json";
        if (LocalFileStore.read(path) == null) LocalFileStore.writeAtomic(path, "{\"local\":true}");
        return make(username);
    }

    public static Account find(String username) {
        String normalized = Utils.formatPlayerNameForProtocol(username == null ? "" : username);
        if (LocalFileStore.read("accounts/" + normalized + ".json") == null) return null;
        return make(normalized);
    }
}
