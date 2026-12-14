package rs.compat.audio;

import javax.sound.sampled.Mixer;
import javax.sound.sampled.spi.MixerProvider;

/**
 * Java Sound output for the phone. The Java 17 runtime that ships with the app has no native sound
 * library, so the game finds no audio device. This provider exposes one mixer whose lines stream
 * their audio to the Android app, which plays it (see AudioBridge in the app).
 */
public final class AndroidMixerProvider extends MixerProvider {
    private static final AndroidMixer MIXER = new AndroidMixer();

    @Override
    public Mixer.Info[] getMixerInfo() {
        return new Mixer.Info[] {AndroidMixer.INFO};
    }

    @Override
    public Mixer getMixer(Mixer.Info info) {
        if (info == null || info == AndroidMixer.INFO) return MIXER;
        throw new IllegalArgumentException("Unknown mixer " + info);
    }
}
