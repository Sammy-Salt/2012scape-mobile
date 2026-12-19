package net.kdt.pojavlaunch;

import android.view.Surface;

/** Hands the launcher's SurfaceView window to the native GL bridge (libjaggl.so) used by the client's OpenGL renderer. */
public final class GpuBridge {
    private static boolean loaded;

    private GpuBridge() { }

    public static synchronized boolean load() {
        if (!loaded) {
            try {
                System.loadLibrary("jaggl");
                loaded = true;
            } catch (Throwable t) {
                Logger.appendToLog("[gpu] cannot load libjaggl: " + t);
            }
        }
        return loaded;
    }

    public static void setSurface(Surface s) {
        if (load()) nativeSetSurface(s);
    }

    public static boolean hasSurface() {
        return loaded && nativeHasSurface();
    }

    /** Number of frames the game has presented to the GPU view so far. */
    public static long swapCount() {
        return loaded ? nativeSwapCount() : 0;
    }

    private static native long nativeSwapCount();
    private static native void nativeSetSurface(Surface s);
    private static native boolean nativeHasSurface();
}
