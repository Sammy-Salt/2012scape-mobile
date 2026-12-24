package net.kdt.pojavlaunch;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Unpacks the bundled Single RS 2012 game (assets/singlerp) into the app's
 * private storage the first time Single Player is started, and again whenever
 * the app is updated. Save data lives in a separate folder that is never touched.
 */
final class SinglePlayerSetup {
    static final String ASSET_DIR = "singlerp";

    private SinglePlayerSetup() {}

    interface Progress { void log(String line); }

    static File root() { return new File(Tools.DIR_DATA, "singlerp"); }
    static File worldDir() { return new File(root(), "world"); }
    static File cacheDir() { return new File(root(), "cache"); }
    static File saveDir() { return new File(Tools.DIR_DATA, "singlerp-saves"); }
    static File clientJar() { return new File(root(), "client.jar"); }
    static File serverJar() { return new File(root(), "world-server.jar"); }

    static boolean bundled(Context ctx) {
        try (InputStream in = ctx.getAssets().open(ASSET_DIR + "/manifest.txt")) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Copies everything out of the APK unless the previous copy is complete. */
    static void ensureUnpacked(Context ctx, Progress p) throws IOException {
        AssetManager am = ctx.getAssets();
        long version;
        try {
            version = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).lastUpdateTime;
        } catch (Exception e) {
            version = 0;
        }
        File done = new File(root(), ".unpacked");
        if (done.exists() && String.valueOf(version).equals(readLine(done))) {
            p.log("Single Player files are ready.");
            return;
        }

        List<long[]> sizes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        long total = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                am.open(ASSET_DIR + "/manifest.txt"), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                int tab = line.indexOf('\t');
                if (tab < 0) continue;
                long size = Long.parseLong(line.substring(0, tab));
                sizes.add(new long[]{size});
                names.add(line.substring(tab + 1));
                total += size;
            }
        }

        p.log("First launch: unpacking Single Player (" + (total >> 20) + " MB). This can take a few minutes.");
        File base = root();
        if (done.exists()) //noinspection ResultOfMethodCallIgnored
            done.delete();
        long copied = 0;
        int lastPct = -1;
        byte[] buf = new byte[1 << 16];
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            File out = new File(base, name);
            if (out.exists() && out.length() == sizes.get(i)[0]) {
                copied += sizes.get(i)[0];
                continue;
            }
            //noinspection ResultOfMethodCallIgnored
            out.getParentFile().mkdirs();
            try (InputStream in = am.open(ASSET_DIR + "/" + name);
                 OutputStream os = new FileOutputStream(out)) {
                int n;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    copied += n;
                    int pct = (int) (copied * 100 / Math.max(1, total));
                    if (pct != lastPct && pct % 5 == 0) {
                        lastPct = pct;
                        p.log("Unpacking Single Player... " + pct + "%");
                    }
                }
            }
        }

        // The server's data/plugins ship as one zip so the manifest stays short.
        p.log("Unpacking server data...");
        File world = worldDir();
        //noinspection ResultOfMethodCallIgnored
        world.mkdirs();
        try (ZipInputStream zin = new ZipInputStream(new java.io.BufferedInputStream(
                new java.io.FileInputStream(new File(base, "world-files.zip"))))) {
            for (ZipEntry e; (e = zin.getNextEntry()) != null; ) {
                File out = new File(world, e.getName());
                if (!out.getCanonicalPath().startsWith(world.getCanonicalPath() + File.separator)) continue;
                if (e.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    out.mkdirs();
                    continue;
                }
                //noinspection ResultOfMethodCallIgnored
                out.getParentFile().mkdirs();
                try (OutputStream os = new FileOutputStream(out)) {
                    int n;
                    while ((n = zin.read(buf)) > 0) os.write(buf, 0, n);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        new File(base, "world-files.zip").delete();
        //noinspection ResultOfMethodCallIgnored
        saveDir().mkdirs();
        try (OutputStream os = new FileOutputStream(done)) {
            os.write(String.valueOf(version).getBytes(StandardCharsets.UTF_8));
        }
        p.log("Single Player is ready.");
    }

    private static String readLine(File f) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new java.io.FileInputStream(f), StandardCharsets.UTF_8))) {
            return r.readLine();
        } catch (IOException e) {
            return null;
        }
    }

    /** Java arguments that start the bundled world server and client together. */
    static void addLaunchArgs(Context ctx, List<String> args, String compatJar) {
        args.add("-Ddarkan.singlePlayer=true");
        args.add("-Ddarkan.safemode=true"); // the client's software renderer
        args.add("-Ddarkan.cache.path=" + cacheDir());
        args.add("-Ddarkan.save.path=" + saveDir());
        args.add("-Ddarkan.xpRate=1");
        String character = OfflineCharacter.chosen();
        if (character != null) args.add("-Ddarkan.character=" + character); // the launcher's character is played, whatever is typed
        if (ScapeSettings.devCommands(ctx)) args.add("-Ddarkan.admin=true"); // staff rights for ::commands
        if (character != null && ScapeSettings.skipLogin(ctx)) args.add("-Ddarkan.autologin=" + character); // press Log In for them
        args.add("-cp");
        args.add(compatJar + ":" + serverJar() + ":" + clientJar());
        args.add("rs.compat.SPMain"); // fixes mouse buttons, then starts com.rs.SinglePlayerLauncher
    }
}
