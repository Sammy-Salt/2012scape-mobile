package rs.compat.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Control;
import javax.sound.sampled.Line;
import javax.sound.sampled.LineListener;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;

/** A mixer that hands out output lines streaming to the Android app. */
final class AndroidMixer implements Mixer {
    static final Mixer.Info INFO = new Info();

    private static final class Info extends Mixer.Info {
        Info() {
            super("Android Audio", "2012scape", "Plays through the phone's speakers", "1.0");
        }
    }

    // 16-bit signed little-endian PCM, mono or stereo, at the usual sample rates. Java Sound matches
    // formats exactly, so every rate has to be listed.
    private static final int[] RATES = {8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000};
    private static final AudioFormat[] FORMATS = buildFormats();

    private static AudioFormat[] buildFormats() {
        AudioFormat[] f = new AudioFormat[RATES.length * 2];
        int n = 0;
        for (int rate : RATES) {
            for (int ch = 1; ch <= 2; ch++) {
                f[n++] = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, rate, 16, ch, 2 * ch, rate, false);
            }
        }
        return f;
    }
    private static final DataLine.Info SOURCE = new DataLine.Info(SourceDataLine.class, FORMATS,
            AudioSystem.NOT_SPECIFIED, AudioSystem.NOT_SPECIFIED);

    /** Our own matching: Java Sound's DataLine.Info.matches is strict about buffer sizes and rates. */
    static boolean supports(Line.Info info) {
        if (!(info instanceof DataLine.Info)) return false;
        DataLine.Info di = (DataLine.Info) info;
        if (!di.getLineClass().isAssignableFrom(SourceDataLine.class)) return false;
        AudioFormat[] fs = di.getFormats();
        if (fs == null || fs.length == 0) return true;
        for (AudioFormat f : fs) if (usable(f)) return true;
        return false;
    }

    static boolean usable(AudioFormat f) {
        return f != null && AudioFormat.Encoding.PCM_SIGNED.equals(f.getEncoding())
                && (f.getSampleSizeInBits() == 16 || f.getSampleSizeInBits() == AudioSystem.NOT_SPECIFIED)
                && !f.isBigEndian() && (f.getChannels() == 1 || f.getChannels() == 2);
    }

    @Override public Mixer.Info getMixerInfo() { return INFO; }
    @Override public Line.Info[] getSourceLineInfo() { return new Line.Info[] {SOURCE}; }
    @Override public Line.Info[] getTargetLineInfo() { return new Line.Info[0]; }
    @Override public Line.Info[] getSourceLineInfo(Line.Info info) {
        return supports(info) ? getSourceLineInfo() : new Line.Info[0];
    }
    @Override public Line.Info[] getTargetLineInfo(Line.Info info) { return new Line.Info[0]; }
    @Override public boolean isLineSupported(Line.Info info) { return supports(info); }

    @Override
    public Line getLine(Line.Info info) throws javax.sound.sampled.LineUnavailableException {
        if (!isLineSupported(info)) throw new IllegalArgumentException("Line not supported: " + info);
        AudioFormat fmt = null;
        int bufferSize = AudioSystem.NOT_SPECIFIED;
        if (info instanceof DataLine.Info) {
            DataLine.Info di = (DataLine.Info) info;
            for (AudioFormat f : di.getFormats()) {
                if (f.getSampleRate() != AudioSystem.NOT_SPECIFIED && f.getChannels() != AudioSystem.NOT_SPECIFIED) {
                    fmt = f;
                    break;
                }
            }
            bufferSize = di.getMaxBufferSize();
        }
        return new AndroidLine(this, fmt, bufferSize);
    }

    @Override public int getMaxLines(Line.Info info) { return AudioSystem.NOT_SPECIFIED; }
    @Override public Line[] getSourceLines() { return new Line[0]; }
    @Override public Line[] getTargetLines() { return new Line[0]; }
    @Override public void synchronize(Line[] lines, boolean maintainSync) { throw new IllegalArgumentException(); }
    @Override public void unsynchronize(Line[] lines) { throw new IllegalArgumentException(); }
    @Override public boolean isSynchronizationSupported(Line[] lines, boolean maintainSync) { return false; }

    @Override public Line.Info getLineInfo() { return SOURCE; }
    @Override public void open() {}
    @Override public void close() {}
    @Override public boolean isOpen() { return true; }
    @Override public Control[] getControls() { return new Control[0]; }
    @Override public boolean isControlSupported(Control.Type type) { return false; }
    @Override public Control getControl(Control.Type type) { throw new IllegalArgumentException("No controls"); }
    @Override public void addLineListener(LineListener listener) {}
    @Override public void removeLineListener(LineListener listener) {}
}
