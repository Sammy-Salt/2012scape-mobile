package rs.compat.audio;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Control;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineListener;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

/**
 * An output line. PCM goes to the Android app over a local socket. A software clock tells the
 * game how much of what it wrote has "played", so it can feed the line at the right speed. If the
 * app is not reachable the audio is dropped (silently) but the line still behaves normally.
 */
final class AndroidLine implements SourceDataLine {
    private final AndroidMixer mixer;
    private AudioFormat format;
    private int bufferSize;
    private boolean open;
    private boolean running;
    private Socket socket;
    private OutputStream out;
    private long written;      // bytes handed to the line
    private long playedBase;   // bytes played before the current run started
    private long runStart;     // nanoTime when the current run started
    private double bytesPerNano;
    private final List<LineListener> listeners = new ArrayList<LineListener>();

    AndroidLine(AndroidMixer mixer, AudioFormat format, int bufferSize) {
        this.mixer = mixer;
        this.format = format;
        this.bufferSize = bufferSize;
    }

    // ---- opening and closing

    @Override public synchronized void open(AudioFormat fmt, int size) throws LineUnavailableException {
        if (open) throw new IllegalStateException("already open");
        if (fmt == null) throw new IllegalArgumentException("no format");
        if (fmt.getEncoding() != AudioFormat.Encoding.PCM_SIGNED || fmt.getSampleSizeInBits() != 16
                || fmt.isBigEndian() || fmt.getChannels() < 1 || fmt.getChannels() > 2) {
            throw new IllegalArgumentException("Unsupported format " + fmt);
        }
        format = fmt;
        int frame = frameSize();
        int want = size > 0 ? size : (int) (fmt.getSampleRate() * frame / 4); // 250 ms by default
        bufferSize = Math.max(frame * 64, want - want % frame);
        bytesPerNano = fmt.getSampleRate() * frame / 1e9;
        written = 0;
        playedBase = 0;
        connect();
        open = true;
        fire(LineEvent.Type.OPEN);
    }

    @Override public void open(AudioFormat fmt) throws LineUnavailableException { open(fmt, AudioSystem.NOT_SPECIFIED); }

    @Override public void open() throws LineUnavailableException {
        if (format == null) throw new IllegalStateException("no format");
        open(format, bufferSize);
    }

    private void connect() {
        String port = System.getProperty("rs.audio.port");
        String token = System.getProperty("rs.audio.token");
        if (port == null || token == null) return;
        try {
            Socket s = new Socket(InetAddress.getByName("127.0.0.1"), Integer.parseInt(port));
            s.setTcpNoDelay(true);
            DataOutputStream d = new DataOutputStream(s.getOutputStream());
            d.writeInt(0x41554449); // "AUDI"
            d.writeLong(Long.parseLong(token));
            d.writeInt((int) format.getSampleRate());
            d.writeInt(format.getChannels());
            d.writeInt(16);
            d.flush();
            socket = s;
            out = s.getOutputStream();
        } catch (Throwable t) {
            socket = null;
            out = null;
        }
    }

    @Override public synchronized void close() {
        if (!open) return;
        stop();
        open = false;
        if (socket != null) {
            try { socket.close(); } catch (IOException ignored) {}
        }
        socket = null;
        out = null;
        notifyAll();
        fire(LineEvent.Type.CLOSE);
    }

    // ---- playing

    private int frameSize() { return Math.max(1, format.getFrameSize()); }

    private long played() {
        long p = playedBase;
        if (running) p += (long) ((System.nanoTime() - runStart) * bytesPerNano);
        return Math.min(p, written);
    }

    @Override public synchronized void start() {
        if (!open || running) return;
        running = true;
        runStart = System.nanoTime();
        fire(LineEvent.Type.START);
    }

    @Override public synchronized void stop() {
        if (!running) return;
        playedBase = played();
        running = false;
        notifyAll();
        fire(LineEvent.Type.STOP);
    }

    @Override public synchronized int available() {
        if (!open) return 0;
        int free = (int) (bufferSize - (written - played()));
        int frame = frameSize();
        return Math.max(0, free - free % frame);
    }

    @Override public int write(byte[] b, int off, int len) {
        int frame = frameSize();
        len -= len % frame;
        int done = 0;
        while (done < len) {
            int chunk;
            synchronized (this) {
                if (!open) return done;
                chunk = Math.min(available(), len - done);
                if (chunk <= 0 && !running) return done;
                if (chunk > 0) written += chunk;
            }
            if (chunk > 0) {
                send(b, off + done, chunk);
                done += chunk;
            } else {
                try { Thread.sleep(3); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return done; }
            }
        }
        return done;
    }

    private void send(byte[] b, int off, int len) {
        OutputStream o = out;
        if (o == null) return;
        try {
            o.write(b, off, len);
        } catch (IOException e) {
            out = null; // the app went away; keep running silently
        }
    }

    @Override public void drain() {
        while (true) {
            synchronized (this) {
                if (!open || !running || played() >= written) return;
            }
            try { Thread.sleep(5); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }

    @Override public synchronized void flush() {
        written = 0;
        playedBase = 0;
        if (running) runStart = System.nanoTime();
    }

    // ---- state and position

    @Override public synchronized boolean isRunning() { return running; }
    @Override public synchronized boolean isActive() { return running; }
    @Override public AudioFormat getFormat() { return format; }
    @Override public int getBufferSize() { return bufferSize; }
    @Override public int getFramePosition() { return (int) getLongFramePosition(); }
    @Override public synchronized long getLongFramePosition() { return played() / frameSize(); }
    @Override public long getMicrosecondPosition() {
        return (long) (getLongFramePosition() * 1e6 / Math.max(1f, format.getSampleRate()));
    }
    @Override public float getLevel() { return AudioSystem.NOT_SPECIFIED; }

    // ---- Line plumbing

    @Override public Line.Info getLineInfo() {
        return new DataLine.Info(SourceDataLine.class, format == null ? new AudioFormat(44100f, 16, 2, true, false) : format);
    }
    @Override public synchronized boolean isOpen() { return open; }
    @Override public Control[] getControls() { return new Control[0]; }
    @Override public boolean isControlSupported(Control.Type type) { return false; }
    @Override public Control getControl(Control.Type type) { throw new IllegalArgumentException("No controls"); }
    @Override public void addLineListener(LineListener l) { synchronized (listeners) { listeners.add(l); } }
    @Override public void removeLineListener(LineListener l) { synchronized (listeners) { listeners.remove(l); } }

    private void fire(LineEvent.Type type) {
        LineListener[] ls;
        synchronized (listeners) { ls = listeners.toArray(new LineListener[0]); }
        if (ls.length == 0) return;
        LineEvent ev = new LineEvent(this, type, played() / frameSize());
        for (LineListener l : ls) {
            try { l.update(ev); } catch (Throwable ignored) {}
        }
    }
}
