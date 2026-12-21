package net.kdt.pojavlaunch;

import android.content.*;
import android.graphics.*;
import android.os.Debug;
import android.text.*;
import android.util.*;
import android.view.*;

import java.util.*;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.*;

public class AWTCanvasView extends TextureView implements TextureView.SurfaceTextureListener, Runnable {
    // The Darkan client's fixed-size window is 765x503 plus the window frame (title bar and borders),
    // so the virtual screen must be larger or the right and bottom edges are cut off.
    public static int AWT_CANVAS_WIDTH = 1200;
    public static int AWT_CANVAS_HEIGHT = 540;

    /** Size the virtual screen to the phone's landscape aspect ratio so the game fills the display. */
    public static void configureForDisplay(int displayW, int displayH) {
        configureForDisplay(displayW, displayH, 1200);
    }

    /** Frame rate limit chosen in Settings (60 = as before). */
    public static volatile int fpsCap = 60;

    /** @param width virtual screen width; 0 = the phone's own width, capped at 1920 */
    /** Interface size in percent (100 = normal): the virtual screen is made smaller by this factor and stretched. */
    public static volatile int uiScalePercent = 100;

    public static void configureForDisplay(int displayW, int displayH, int width) {
        int w = Math.max(displayW, displayH), h = Math.min(displayW, displayH);
        if (w <= 0 || h <= 0) return;
        int cw = width <= 0 ? Math.min(1920, w) & ~1 : width;
        if (uiScalePercent > 100) cw = Math.max(640, (int) Math.round(cw * 100.0 / uiScalePercent) & ~1);
        AWT_CANVAS_WIDTH = cw;
        AWT_CANVAS_HEIGHT = Math.max(480, (int) Math.round((double) cw * h / w) & ~1);
    }
    private static final double NANOS = 1000000000.0;
    private volatile boolean mIsDestroyed = false;
    /** Bumped every time a render thread starts, so an older thread can tell it has been replaced and exit. */
    private volatile int mSession = 0;
    private Thread mRenderThread;

    /** Optional on-screen performance numbers (Settings > Advanced). Off unless the user turns it on. */
    public static volatile boolean showStats = false;
    /** GPU drawing: the game is drawn by a SurfaceView underneath, so this view stays transparent (only stats are drawn). */
    public static volatile boolean gpuMode = false;
    private long lastGpuSwaps;

    public AWTCanvasView(Context ctx) {
        this(ctx, null);
    }

    public AWTCanvasView(Context ctx, AttributeSet attrs) {
        super(ctx, attrs);
        setSurfaceTextureListener(this);
        post(this::refreshSize);
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
        getSurfaceTexture().setDefaultBufferSize(AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT);
        mIsDestroyed = false;
        // Only one render thread may exist: retire the previous one before starting the next.
        final int session = ++mSession;
        Thread old = mRenderThread;
        if (old != null) old.interrupt();
        Thread t = new Thread(() -> runSession(session), "AndroidAWTRenderer");
        mRenderThread = t;
        t.start();
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        mIsDestroyed = true;
        Thread t = mRenderThread;
        if (t != null) t.interrupt();
        return true;
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {
        getSurfaceTexture().setDefaultBufferSize(AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT);
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture texture) {
        // Nothing to do. (The buffer size used to be reset here on every single frame.)
    }

    @Override
    public void run() { runSession(mSession); }

    private void runSession(final int session) {
        Canvas canvas;
        Surface surface = new Surface(getSurfaceTexture());
        Bitmap rgbArrayBitmap = Bitmap.createBitmap(AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint();
        paint.setAntiAlias(false);
        paint.setDither(false);
        paint.setFilterBitmap(false);
        Paint textPaint = new Paint();
        textPaint.setColor(Color.YELLOW);
        textPaint.setTextSize(Math.max(14f, AWT_CANVAS_WIDTH / 55f));
        textPaint.setShadowLayer(3f, 1f, 1f, Color.BLACK);
        final int[] rgbArray = new int[AWT_CANVAS_WIDTH * AWT_CANVAS_HEIGHT]; // reused for every frame
        // The presenter need not poll faster than the display can present useful frames.
        final long frameTimeNanos = (long)(NANOS / Math.max(5, Math.min(120, fpsCap)));
        long lastDrawNanos = 0;
        long nextDeadline = System.nanoTime();

        // performance counters (only used when showStats is on)
        long statStart = System.nanoTime(), bridgeWallNs = 0, bridgeCpuNs = 0, blitNs = 0;
        int polls = 0, newFrames = 0, idlePolls = 0;
        String statLine = null, statLine2 = null;

        try {
            while (!mIsDestroyed && mSession == session && surface.isValid()) {
                long frameStartNanos = System.nanoTime();
                long bridgeCpuStart = showStats ? Debug.threadCpuTimeNanos() : 0;
                int state = JREUtils.renderAWTScreenFrame(rgbArray);
                long afterJni = System.nanoTime();
                polls++;
                bridgeWallNs += afterJni - frameStartNanos;
                if (showStats) {
                    bridgeCpuNs += Math.max(0L, Debug.threadCpuTimeNanos() - bridgeCpuStart);
                }
                if (state == 2) { newFrames++; idlePolls = 0; } else idlePolls++;
                // Menus and idle moments leave the picture unchanged: skip the redraw. The view keeps its last
                // image, but repaint now and then anyway in case the surface lost it.
                if (state == 2 || (state == 1 && frameStartNanos - lastDrawNanos > 1_000_000_000L)) {
                    canvas = null;
                    try {
                        canvas = surface.lockCanvas(null);
                        if (canvas != null) {
                            if (gpuMode) {
                                canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR);
                            } else {
                                rgbArrayBitmap.setPixels(rgbArray, 0, AWT_CANVAS_WIDTH, 0, 0, AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT);
                                canvas.drawBitmap(rgbArrayBitmap, 0, 0, paint);
                            }
                            if (showStats && statLine != null) {
                                canvas.drawText(statLine, 12f, textPaint.getTextSize() + 6f, textPaint);
                                canvas.drawText(statLine2, 12f, textPaint.getTextSize() * 2f + 10f, textPaint);
                            }
                            lastDrawNanos = frameStartNanos;
                        }
                    } catch (IllegalArgumentException | IllegalStateException e) {
                        // The surface went away between the check and the lock (normal when the app is paused).
                        if (!mIsDestroyed && mSession == session) throw e;
                    } finally {
                        if (canvas != null) {
                            try { surface.unlockCanvasAndPost(canvas); } catch (IllegalArgumentException | IllegalStateException ignored) { }
                        }
                    }
                    blitNs += System.nanoTime() - afterJni;
                }

                long now = System.nanoTime();
                if (showStats && now - statStart >= 3_000_000_000L) {
                    double secs = (now - statStart) / NANOS;
                    double pollRate = polls / secs;
                    double frameRate = newFrames / secs;
                    if (gpuMode) {
                        long sw = GpuBridge.swapCount();
                        frameRate = (sw - lastGpuSwaps) / secs;
                        lastGpuSwaps = sw;
                    }
                    double bridgeCpuPerFrame = bridgeCpuNs / 1e6 / Math.max(1, newFrames);
                    statLine = String.format(Locale.US, (gpuMode ? "GPU game %.1f fps" : "game %.1f fps") + " | poll %.0f/s | bridge %.2f ms/poll",
                            frameRate, pollRate, bridgeWallNs / 1e6 / Math.max(1, polls));
                    statLine2 = String.format(Locale.US, "bridge CPU %.1f ms/s (%.2f ms/frame) | blit %.2f ms/frame | %dx%d",
                            bridgeCpuNs / 1e6 / secs, bridgeCpuPerFrame,
                            blitNs / 1e6 / Math.max(1, newFrames), AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT);
                    Logger.appendToLog("[perf] " + statLine + " | " + statLine2);
                    statStart = now; bridgeWallNs = 0; bridgeCpuNs = 0; blitNs = 0; polls = 0; newFrames = 0;
                }

                // frame rate limiting: keep a steady schedule instead of "sleep for whatever is left", so the
                // time the work takes does not shift the rhythm from frame to frame.
                // When the game has produced no new frame for a while (menus, loading, idle), slow the poll down
                // so we stop paying for a full-screen read + compare at full rate for a picture that is not
                // changing. The next real frame resets the poll rate immediately.
                long pollIntervalNanos = idlePolls > 20 ? Math.max(50_000_000L, frameTimeNanos) : frameTimeNanos;
                if (gpuMode) pollIntervalNanos = 250_000_000L; // the GPU view draws the game; this view only shows the stats
                nextDeadline += pollIntervalNanos;
                long sleepTime = nextDeadline - now;
                if (sleepTime > 0) {
                    try {
                        Thread.sleep(sleepTime / 1000000, (int) (sleepTime % 1000000));
                    } catch (InterruptedException e) {
                        // woken up because the surface changed; the loop condition decides what happens next
                    }
                } else if (sleepTime < -4 * pollIntervalNanos) {
                    nextDeadline = now; // fell far behind (a stall): do not burst to catch up
                }
            }
        } catch (Throwable throwable) {
            if (!mIsDestroyed && mSession == session) Tools.showError(getContext(), throwable);
        } finally {
            rgbArrayBitmap.recycle();
            surface.release();
        }
    }

    /** Make the view fit the proper aspect ratio of the surface */
    private void refreshSize(){
        ViewGroup.LayoutParams layoutParams = getLayoutParams();


        /** Note: In the future this is a good way to stretch the aspect ratio too. Like for
         * 16:9 widescreen in SD mode like mudkip osrs videos */
        if(getHeight() < getWidth()){
            layoutParams.width = AWT_CANVAS_WIDTH * getHeight() / AWT_CANVAS_HEIGHT;
        }else{
            layoutParams.height = AWT_CANVAS_HEIGHT * getWidth() / AWT_CANVAS_WIDTH;
        }

        setLayoutParams(layoutParams);
    }

}
