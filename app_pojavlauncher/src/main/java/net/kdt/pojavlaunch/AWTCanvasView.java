package net.kdt.pojavlaunch;

import android.content.*;
import android.graphics.*;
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
    public static void configureForDisplay(int displayW, int displayH, int width) {
        int w = Math.max(displayW, displayH), h = Math.min(displayW, displayH);
        if (w <= 0 || h <= 0) return;
        int cw = width <= 0 ? Math.min(1920, w) & ~1 : width;
        AWT_CANVAS_WIDTH = cw;
        AWT_CANVAS_HEIGHT = Math.max(480, (int) Math.round((double) cw * h / w) & ~1);
    }
    private static final double NANOS = 1000000000.0;
    private boolean mIsDestroyed = false;
    private final LinkedList<Long> mTimes = new LinkedList<Long>(){{add(System.nanoTime());}};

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
        new Thread(this, "AndroidAWTRenderer").start();
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        mIsDestroyed = true;
        return true;
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {
        getSurfaceTexture().setDefaultBufferSize(AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT);
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture texture) {
        getSurfaceTexture().setDefaultBufferSize(AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT);
    }

    @Override
    public void run() {
        Canvas canvas;
        Surface surface = new Surface(getSurfaceTexture());
        Bitmap rgbArrayBitmap = Bitmap.createBitmap(AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint();
        paint.setAntiAlias(false);
        paint.setDither(false);
        paint.setFilterBitmap(false);
        long frameEndNanos;
        long frameStartNanos;
        long sleepTime;
        long sleepMillis;
        int sleepNanos;
        final int[] rgbArray = new int[AWT_CANVAS_WIDTH * AWT_CANVAS_HEIGHT]; // reused for every frame
        // define the frame rate limit
        final long frameTimeNanos = (long)(NANOS / Math.max(5, Math.min(240, fpsCap)));
        long frameDuration;
        long lastDrawNanos = 0;

        try {
            while (!mIsDestroyed && surface.isValid()) {
                frameStartNanos = System.nanoTime();
                int state = JREUtils.renderAWTScreenFrame(rgbArray);
                // Menus and idle moments leave the picture unchanged: skip the redraw. The view keeps its last
                // image, but repaint now and then anyway in case the surface lost it.
                if (state == 2 || (state == 1 && frameStartNanos - lastDrawNanos > 1_000_000_000L)) {
                    canvas = surface.lockCanvas(null);
                    rgbArrayBitmap.setPixels(rgbArray, 0, AWT_CANVAS_WIDTH, 0, 0, AWT_CANVAS_WIDTH, AWT_CANVAS_HEIGHT);
                    canvas.drawBitmap(rgbArrayBitmap, 0, 0, paint);
                    surface.unlockCanvasAndPost(canvas);
                    lastDrawNanos = frameStartNanos;
                }

                // frame rate limiting
                frameEndNanos = System.nanoTime();
                frameDuration = frameEndNanos - frameStartNanos;
                if (frameDuration < frameTimeNanos) {
                    sleepTime = frameTimeNanos - frameDuration;
                    sleepMillis = sleepTime / 1000000;
                    sleepNanos = (int)(sleepTime - sleepMillis * 1000000);
                    try {
                        Thread.sleep(sleepMillis, sleepNanos);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        } catch (Throwable throwable) {
            Tools.showError(getContext(), throwable);
        }
        rgbArrayBitmap.recycle();
        surface.release();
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
