package net.kdt.pojavlaunch;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;

/**
 * Sound for the Java game. The bundled Java runtime has no native Java Sound library, so the game's audio
 * goes through rs.compat.audio.AndroidLine, which streams raw PCM over a local socket to this class,
 * which plays it with an AudioTrack. Only this app can connect: the socket listens on loopback and each
 * connection must start with a random per-launch token.
 */
public final class AudioBridge {
    private static final int MAGIC = 0x41554449; // "AUDI"
    private static ServerSocket sServer;
    private static long sToken;

    private AudioBridge() {}

    /** Starts (or reuses) the receiver. Returns {port, token}. */
    public static synchronized long[] start() throws IOException {
        if (sServer == null || sServer.isClosed()) {
            sToken = new SecureRandom().nextLong();
            sServer = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
            final ServerSocket server = sServer;
            final long token = sToken;
            Thread acceptor = new Thread(() -> {
                while (!server.isClosed()) {
                    try {
                        final Socket s = server.accept();
                        Thread t = new Thread(() -> play(s, token), "AudioBridge-line");
                        t.setDaemon(true);
                        t.start();
                    } catch (IOException e) {
                        return;
                    }
                }
            }, "AudioBridge-accept");
            acceptor.setDaemon(true);
            acceptor.start();
        }
        return new long[] {sServer.getLocalPort(), sToken};
    }

    private static void play(Socket s, long token) {
        AudioTrack track = null;
        try (Socket sock = s) {
            sock.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(sock.getInputStream());
            if (in.readInt() != MAGIC || in.readLong() != token) return;
            int rate = in.readInt();
            int channels = in.readInt();
            int bits = in.readInt();
            if (bits != 16 || rate < 4000 || rate > 96000 || channels < 1 || channels > 2) return;
            int chanMask = channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
            int min = AudioTrack.getMinBufferSize(rate, chanMask, AudioFormat.ENCODING_PCM_16BIT);
            int want = rate * channels * 2 / 5; // about 200 ms
            int size = Math.max(min * 2, want);
            track = new AudioTrack(AudioManager.STREAM_MUSIC, rate, chanMask,
                    AudioFormat.ENCODING_PCM_16BIT, size, AudioTrack.MODE_STREAM);
            track.play();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                int off = 0;
                while (off < n) {
                    int w = track.write(buf, off, n - off);
                    if (w <= 0) return;
                    off += w;
                }
            }
        } catch (Exception ignored) {
            // the game closed the line, or the process is ending
        } finally {
            if (track != null) {
                try { track.stop(); } catch (Exception ignored) {}
                track.release();
            }
        }
    }
}
