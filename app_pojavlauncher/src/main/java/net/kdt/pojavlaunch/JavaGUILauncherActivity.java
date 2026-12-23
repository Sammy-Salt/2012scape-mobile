package net.kdt.pojavlaunch;

import static net.kdt.pojavlaunch.MainActivity.fullyExit;
import static net.kdt.pojavlaunch.Tools.currentDisplayMetrics;

import static java.security.AccessController.getContext;

import android.annotation.SuppressLint;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.os.Bundle;
import android.app.AlertDialog;
import android.util.Log;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;

import com.kdt.LoggerView;

import net.kdt.pojavlaunch.customcontrols.keyboard.AwtCharSender;
import net.kdt.pojavlaunch.customcontrols.keyboard.TouchCharInput;
import net.kdt.pojavlaunch.multirt.MultiRTUtils;
import net.kdt.pojavlaunch.multirt.Runtime;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.JREUtils;
import net.kdt.pojavlaunch.utils.KeyEncoder;
import net.kdt.pojavlaunch.utils.MathUtils;

import org.lwjgl.glfw.CallbackBridge;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class JavaGUILauncherActivity extends BaseActivity implements View.OnTouchListener {

    private static final String DARKAN_RUNTIME_NAME = "Internal-17";
    static final String EXTRA_SINGLE_PLAYER = "singleplayer";
    private boolean mSinglePlayer;
    private int posLogCount = 0;

    private AWTCanvasView mTextureView;
    private boolean mGpu;
    private LoggerView mLoggerView;
    private TouchCharInput mTouchCharInput;

    private LinearLayout mTouchPad;
    private ImageView mMousePointerImageView;
    private GestureDetector mGestureDetector;

    private GestureDetector longPressDetector;
    private boolean cameraMode = false;
    float prevX = 0, prevY = 0;
    private long lastPress = 0;
    private ScaleGestureDetector scaleGestureDetector;
    private boolean rcState = false;
    private boolean mSkipDetectMod;
    private static boolean mIsVirtualMouseEnabled;
    private volatile boolean mLeftHeld; // a LEFT CLICK button is held: finger drags move the pointer, not the camera

    /** Button size, opacity and side, exactly as chosen in Settings (defaults leave everything as designed). */
    private void applyHudSettings(final View column, final View clicks) {
        final float scale = ScapeSettings.hudScale(this);
        final float alpha = ScapeSettings.hudAlpha(this);
        final boolean left = ScapeSettings.hudOnLeft(this);
        column.setAlpha(alpha);
        clicks.setAlpha(alpha);
        if (left) {
            // The click buttons move to the left edge, next to the column of tool buttons.
            android.widget.FrameLayout.LayoutParams lp = (android.widget.FrameLayout.LayoutParams) clicks.getLayoutParams();
            lp.gravity = android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL;
            lp.setMarginStart(Math.round(112 * getResources().getDisplayMetrics().density * scale));
            lp.setMarginEnd(0);
            clicks.setLayoutParams(lp);
        }
        if (scale != 1f) {
            column.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                v.setPivotX(0f);
                v.setPivotY((b - t) / 2f);
                v.setScaleX(scale);
                v.setScaleY(scale);
            });
            clicks.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                v.setPivotX(left ? 0f : (r - l));
                v.setPivotY((b - t) / 2f);
                v.setScaleX(scale);
                v.setScaleY(scale);
            });
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mSinglePlayer = getIntent().getBooleanExtra(EXTRA_SINGLE_PLAYER, false);
        AWTCanvasView.uiScalePercent = ScapeSettings.uiScalePercent(this);
        AWTCanvasView.configureForDisplay(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels,
                ScapeSettings.renderWidth(this));
        AWTCanvasView.fpsCap = ScapeSettings.fpsCap(this);
        AWTCanvasView.showStats = ScapeSettings.showStats(this);
        if (mSinglePlayer) {
            // The game window fills the whole virtual screen (SPMain pushes the title bar
            // off-screen), and the client resizes itself to fit, so use the phone's own shape.
            AWTCanvasView.AWT_CANVAS_HEIGHT = Math.max(540, AWTCanvasView.AWT_CANVAS_HEIGHT);
        }
        setContentView(R.layout.activity_java_gui_launcher);

        try {
            File latestLogFile = new File(Tools.DIR_GAME_HOME, "latestlog.txt");
            if (!latestLogFile.exists() && !latestLogFile.createNewFile())
                throw new IOException("Failed to create a new log file");
            Logger.begin(latestLogFile.getAbsolutePath());
        }catch (IOException e) {
            Tools.showError(this, e, true);
        }
        MainActivity.GLOBAL_CLIPBOARD = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        mTouchCharInput = findViewById(R.id.awt_touch_char);
        mTouchCharInput.setCharacterSender(new AwtCharSender());

        setupHud();

        mTouchPad = findViewById(R.id.main_touchpad);
        mLoggerView = findViewById(R.id.launcherLoggerView);
        mMousePointerImageView = findViewById(R.id.main_mouse_pointer);
        mTextureView = findViewById(R.id.installmod_surfaceview);
        mGpu = mSinglePlayer && ScapeSettings.gpuRenderer(this) && GpuBridge.load();
        if (mGpu) setupGpuView();
        scaleGestureDetector = new ScaleGestureDetector(this, new ScaleListener());
        mGestureDetector = new GestureDetector(this, new SingleTapConfirm());
        mTouchPad.setFocusable(false);
        mTouchPad.setVisibility(View.GONE);

        mMousePointerImageView.post(() -> {
            ViewGroup.LayoutParams params = mMousePointerImageView.getLayoutParams();
            params.width = (int) (36 / 100f * LauncherPreferences.PREF_MOUSESCALE);
            params.height = (int) (54 / 100f * LauncherPreferences.PREF_MOUSESCALE);
            if(LauncherPreferences.PREF_VIRTUAL_MOUSE_START)
                toggleVirtualMouse();
        });

        mTouchPad.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                // MotionEvent reports input details from the touch screen
                // and other input controls. In this case, you are only
                // interested in events where the touch position changed.
                // int index = event.getActionIndex();
                int action = event.getActionMasked();
                float mouseSpeed = LauncherPreferences.PREF_MOUSESPEED;

                float x = event.getX();
                float y = event.getY();
                float mouseX, mouseY;

                // Scale the mouse speed
                mouseX = mMousePointerImageView.getX();
                mouseY = mMousePointerImageView.getY();

                if (mGestureDetector.onTouchEvent(event)) {
                    sendScaledMousePosition(mouseX,mouseY);
                    tapClick();
                } else {
                    if (action == MotionEvent.ACTION_MOVE) { // 2
                        mouseX = Math.max(0, Math.min(currentDisplayMetrics.widthPixels, mouseX + (x - prevX) * mouseSpeed));
                        mouseY = Math.max(0, Math.min(currentDisplayMetrics.heightPixels, mouseY + (y - prevY) * mouseSpeed));
                        placeMouseAt(mouseX, mouseY);
                        sendScaledMousePosition(mouseX, mouseY);
                    }
                    // Check if there are two fingers on the screen
                    if (action == MotionEvent.ACTION_POINTER_DOWN) {
                        if (event.getPointerCount() == 2) {
                            // Right-click event when a second finger touches the screen
                            // Simulating right-click by sending GLFW_MOUSE_BUTTON_RIGHT event
                            rightClick();
                        }
                    }
                }

                prevY = y;
                prevX = x;
                return true;
            }
        });

        mTextureView.setOnTouchListener((v, event) -> {
            scaleGestureDetector.onTouchEvent(event);
            longPressDetector.onTouchEvent(event);
            float x = event.getX();
            float y = event.getY();
            if (mGestureDetector.onTouchEvent(event)) {
                // Use raw screen coordinates and the view's actual screen origin. This avoids
                // mixing TextureView-local touch coordinates with parent-relative view offsets.
                sendTouchMousePosition(event, true);
                tapClick();
                return true;
            }

            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragStartX = x;
                    dragStartY = y;
                    break;
                case MotionEvent.ACTION_UP: // 1
                case MotionEvent.ACTION_CANCEL: // 3
                case MotionEvent.ACTION_POINTER_UP: // 6
                    endCameraDrag();
                    break;
                case MotionEvent.ACTION_MOVE: // 2
                    sendTouchMousePosition(event, false);
                    // One finger dragging on the game rotates the camera, like holding the
                    // middle mouse button and moving the mouse.
                    if (!mTouchCameraDown && !mLeftHeld && event.getPointerCount() == 1
                            && Math.hypot(x - dragStartX, y - dragStartY) > 14) {
                        mTouchCameraDown = true;
                        AWTInputBridge.sendMousePress(MIDDLE_BUTTON, true);
                    }
                    break;
            }

            prevY = y;
            prevX = x;
            return true;
        });

        longPressDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public void onLongPress(MotionEvent e) {
                // Hold = right click at the finger
                sendTouchMousePosition(e, false);
                rightClick();
                super.onLongPress(e);
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                return super.onSingleTapUp(e);
            }
        });

        try {

            placeMouseAt(CallbackBridge.physicalWidth / 2f, CallbackBridge.physicalHeight / 2f);

            String jreName = DARKAN_RUNTIME_NAME;
            final Runtime runtime = MultiRTUtils.forceReread(jreName);
            if (runtime.versionString == null) {
                throw new IllegalStateException("Java 17 runtime is not installed: " + jreName);
            }

            mSkipDetectMod = false;
            if (mSkipDetectMod) {
                new Thread(() -> launchJavaRuntime(runtime, ""), "JREMainThread").start();
                return;
            }

            // No skip detection
            openLogOutput(null);
            new Thread(() -> {
                try {
                    final int exit = launchJavaRuntime(runtime, "");
                    Logger.appendToLog(getString(R.string.toast_optifine_success));
                    if (exit != 0) return;
                    runOnUiThread(() -> {
                        Toast.makeText(JavaGUILauncherActivity.this, R.string.toast_optifine_success, Toast.LENGTH_SHORT).show();
                        fullyExit();
                    });

                } catch (Throwable e) {
                    Logger.appendToLog("Install failed:");
                    Logger.appendToLog(Log.getStackTraceString(e));
                    Tools.showError(JavaGUILauncherActivity.this, e);
                }
            }, "Installer").start();
        } catch (Throwable th) {
            Tools.showError(this, th, true);
        }
    }

    private void panCamera(float dx, float dy) throws InterruptedException {
        //Log.i("downthecrop-pan","dx: " +dx + " dy: " + dy);
        final float threshold = 8.0f; // adjust this value as needed to control the sensitivity of the panning

        // Check horizontal panning
        if(dx > threshold) {
            // Finger moved to the right, pan camera to the right
            AWTInputBridge.sendKey((char)AWTInputEvent.VK_RIGHT, AWTInputEvent.VK_RIGHT);
        } else if(dx < -threshold) {
            AWTInputBridge.sendKey((char)AWTInputEvent.VK_LEFT, AWTInputEvent.VK_LEFT);
        }

        // Check vertical panning
        if(dy > threshold) {
            // Finger moved down, pan camera up
            AWTInputBridge.sendKey((char)AWTInputEvent.VK_UP, AWTInputEvent.VK_UP);
        } else if(dy < -threshold) {
            // Finger moved up, pan camera down
            AWTInputBridge.sendKey((char)AWTInputEvent.VK_DOWN, AWTInputEvent.VK_DOWN);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        final int uiOptions = View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;
        final View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility(uiOptions);
    }

    public static class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            float scaleFactor = detector.getScaleFactor();
            if (scaleFactor > 1) { //Send F4 To Zoom Out
                AWTInputBridge.sendKey((char)AWTInputEvent.VK_F3, AWTInputEvent.VK_F3);
            } else { //116 F3 To Zoom In
                AWTInputBridge.sendKey((char)AWTInputEvent.VK_F4,AWTInputEvent.VK_F4);
            }
            return true;
        }

        @Override
        public boolean onScaleBegin(ScaleGestureDetector detector) {
            return true;
        }

        @Override
        public void onScaleEnd(ScaleGestureDetector detector) {

        }
    }

    @Override
    public boolean onTouch(View v, MotionEvent e) {
        return false; // on-screen buttons are set up in setupHud()
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if(event.getAction() == KeyEvent.ACTION_DOWN){
            KeyEncoder.sendAndroidKey(event.getKeyCode(),(char)event.getUnicodeChar());
        }
        return true;
    }

    @Override
    public void onBackPressed() {
        new AlertDialog.Builder(this)
                .setMessage("Quit the game?")
                .setPositiveButton("Quit", (d, w) -> fullyExit())
                .setNegativeButton("Stay", null)
                .show();
    }

    public void placeMouseAt(float x, float y) {
        mMousePointerImageView.setX(x);
        mMousePointerImageView.setY(y);
    }

    private void clearRC(){
        rcState = false;
        View b = findViewById(R.id.btnSec);
        if (b != null) b.setActivated(false);
    }

    private void activateRC(){
        rcState = true;
        View b = findViewById(R.id.btnSec);
        if (b != null) b.setActivated(true);
    }

    /** A tap: left click, or a right click if RIGHT CLICK was armed. */
    private void tapClick() {
        if (rcState) {
            clearRC();
            rightClick();
        } else {
            if (mShiftHeld) { // make sure the game sees shift as held right before the click
                AWTInputBridge.sendKey((char) 0, AWTInputEvent.VK_SHIFT, 1);
            }
            AWTInputBridge.sendMousePress(AWTInputEvent.BUTTON1_DOWN_MASK);
        }
    }

    private void rightClick() {
        AWTInputBridge.sendMousePress(RIGHT_BUTTON);
    }

    private boolean mShiftHeld;
    private boolean mTouchCameraDown;
    private float dragStartX, dragStartY;
    /** Cacio's robot takes the old-style masks for the right/middle buttons (META_MASK / ALT_MASK). */
    private static final int RIGHT_BUTTON = 4;
    private static final int MIDDLE_BUTTON = 8;

    private void endCameraDrag() {
        if (mTouchCameraDown) {
            mTouchCameraDown = false;
            AWTInputBridge.sendMousePress(MIDDLE_BUTTON, false);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupHud() {
        final View kb = findViewById(R.id.btnKeyboard);
        final View mouse = findViewById(R.id.btnMouse);
        final View shift = findViewById(R.id.btnShift);
        final View pri = findViewById(R.id.btnPri);
        final View sec = findViewById(R.id.btnSec);
        final TextView hide = findViewById(R.id.btnHud);
        final View bar = findViewById(R.id.hudBar);
        final View clicks = findViewById(R.id.hudClicks);
        applyHudSettings((View) bar.getParent(), clicks);

        kb.setOnClickListener(v -> toggleKeyboard(v));
        mouse.setOnClickListener(v -> toggleVirtualMouse());
        // This button used to be SHIFT; it is now LEFT CLICK (hold listener set below, same as the round one).

        // LEFT CLICK: press while held so it can also drag
        final View.OnTouchListener holdLeft = (v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    mLeftHeld = true;
                    AWTInputBridge.sendMousePress(AWTInputEvent.BUTTON1_DOWN_MASK, true);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    mLeftHeld = false;
                    AWTInputBridge.sendMousePress(AWTInputEvent.BUTTON1_DOWN_MASK, false);
                    return true;
            }
            return true;
        };
        pri.setOnTouchListener(holdLeft);
        shift.setOnTouchListener(holdLeft); // the HUD button on the left holds too, so it can drag scroll bars
        // RIGHT CLICK: at the pointer in mouse mode; otherwise arms the next tap
        sec.setOnClickListener(v -> {
            if (mIsVirtualMouseEnabled) {
                rightClick();
            } else if (rcState) {
                clearRC();
            } else {
                activateRC();
            }
        });
        hide.setOnClickListener(v -> {
            boolean show = bar.getVisibility() != View.VISIBLE;
            bar.setVisibility(show ? View.VISIBLE : View.GONE);
            clicks.setVisibility(show ? View.VISIBLE : View.GONE);
            hide.setText(show ? "HIDE" : "SHOW");
        });
    }

    /**
     * Convert Android's absolute touch coordinates into the fixed AWT virtual screen.
     * Raw coordinates and getLocationOnScreen() share the same coordinate space, unlike
     * MotionEvent.getX()/getY() and View.getX()/getY(), which are local/parent-relative.
     */
    private void sendTouchMousePosition(MotionEvent event, boolean logTap) {
        int[] viewLocation = new int[2];
        mTextureView.getLocationOnScreen(viewLocation);
        float localX = event.getRawX() - viewLocation[0];
        float localY = event.getRawY() - viewLocation[1];
        localX = androidx.core.math.MathUtils.clamp(localX, 0f, mTextureView.getWidth());
        localY = androidx.core.math.MathUtils.clamp(localY, 0f, mTextureView.getHeight());

        int[] z = zoomedAwt(localX, localY);
        final int cx = z != null ? z[0] : Math.round(localX * AWTCanvasView.AWT_CANVAS_WIDTH / (float) mTextureView.getWidth());
        final int cy = z != null ? z[1] : Math.round(localY * AWTCanvasView.AWT_CANVAS_HEIGHT / (float) mTextureView.getHeight());
        if (mSinglePlayer && logTap) {
            Logger.appendToLog("[TouchTap] raw=" + event.getRawX() + "," + event.getRawY()
                    + " viewScreen=" + viewLocation[0] + "," + viewLocation[1]
                    + " viewSize=" + mTextureView.getWidth() + "x" + mTextureView.getHeight()
                    + " local=" + localX + "," + localY + " game=" + cx + "," + cy
                    + " virtual=" + AWTCanvasView.AWT_CANVAS_WIDTH + "x" + AWTCanvasView.AWT_CANVAS_HEIGHT);
        }
        AWTInputBridge.sendMousePos(cx, cy);
    }

    @SuppressWarnings("SuspiciousNameCombination")
    void sendScaledMousePosition(float x, float y){
        // Clamp positions to the borders of the usable view, then scale them
        x = androidx.core.math.MathUtils.clamp(x, mTextureView.getX(), mTextureView.getX() + mTextureView.getWidth());
        y = androidx.core.math.MathUtils.clamp(y, mTextureView.getY(), mTextureView.getY() + mTextureView.getHeight());

        int[] z = zoomedAwt(x - mTextureView.getX(), y - mTextureView.getY());
        final int cx = z != null ? z[0] : (int) MathUtils.map(x, mTextureView.getX(), mTextureView.getX() + mTextureView.getWidth(), 0, AWTCanvasView.AWT_CANVAS_WIDTH);
        final int cy = z != null ? z[1] : (int) MathUtils.map(y, mTextureView.getY(), mTextureView.getY() + mTextureView.getHeight(), 0, AWTCanvasView.AWT_CANVAS_HEIGHT);
        if (mSinglePlayer && posLogCount++ < 40)
            Logger.appendToLog("[Touch] game pos " + cx + "," + cy + " (view " + mTextureView.getWidth() + "x" + mTextureView.getHeight()
                    + " at " + mTextureView.getX() + "," + mTextureView.getY() + ", screen " + AWTCanvasView.AWT_CANVAS_WIDTH + "x" + AWTCanvasView.AWT_CANVAS_HEIGHT + ")");
        AWTInputBridge.sendMousePos(cx, cy);
    }

    public void openLogOutput(View v) {
        mLoggerView.setVisibility(View.VISIBLE);
    }

    public void toggleVirtualMouse() {
        mIsVirtualMouseEnabled = !mIsVirtualMouseEnabled;
        findViewById(R.id.btnMouse).setActivated(mIsVirtualMouseEnabled);
        mTouchPad.setVisibility(mIsVirtualMouseEnabled ? View.VISIBLE : View.GONE);
        Toast.makeText(this,
                mIsVirtualMouseEnabled ? R.string.control_mouseon : R.string.control_mouseoff,
                Toast.LENGTH_SHORT).show();
    }

    /**
     * GPU drawing: a SurfaceView at the game's resolution sits under the (now transparent) software view, which
     * stays on top only to receive touches. The native bridge draws into this surface.
     */
    private void setupGpuView() {
        final android.view.ViewGroup parent = (android.view.ViewGroup) mTextureView.getParent();
        final android.view.SurfaceView sv = new android.view.SurfaceView(this);
        parent.addView(sv, parent.indexOfChild(mTextureView),
                new androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(
                        (androidx.constraintlayout.widget.ConstraintLayout.LayoutParams) mTextureView.getLayoutParams()));
        AWTCanvasView.gpuMode = true;
        sv.getHolder().setFixedSize(AWTCanvasView.AWT_CANVAS_WIDTH, AWTCanvasView.AWT_CANVAS_HEIGHT);
        startCanvasRectFollower(sv);
        sv.getHolder().addCallback(new android.view.SurfaceHolder.Callback() {
            @Override public void surfaceCreated(android.view.SurfaceHolder h) {
                Logger.appendToLog("[gpu] surface created " + AWTCanvasView.AWT_CANVAS_WIDTH + "x" + AWTCanvasView.AWT_CANVAS_HEIGHT);
                GpuBridge.setSurface(h.getSurface());
            }
            @Override public void surfaceChanged(android.view.SurfaceHolder h, int f, int w, int hh) { }
            @Override public void surfaceDestroyed(android.view.SurfaceHolder h) { GpuBridge.setSurface(null); }
        });
    }

    /**
     * The game positions its canvas inside the (full-screen sized) AWT window: centred in Fixed mode, offset in other
     * screen-sizing modes. The GL surface used to cover the whole window, so the picture sat at the top-left while touches
     * were relative to the canvas. The game side (rs.compat.CanvasRect) writes the canvas rectangle to a file; here the GL
     * surface is resized and moved so it covers exactly that rectangle on the screen.
     */
    private String mRectKey = "";
    private volatile float mZoomK = 1f, mZoomOx, mZoomOy, mZoomS = 1f;
    private volatile int mZoomX, mZoomY, mZoomW, mZoomH;
    /** True when the canvas is shown scaled up: converts view-local pixels to AWT screen coordinates. */
    private int[] zoomedAwt(float localX, float localY) {
        if (mZoomK <= 1f || mZoomW <= 0) return null;
        float ax = mZoomX + (localX - mZoomOx) / (mZoomS * mZoomK);
        float ay = mZoomY + (localY - mZoomOy) / (mZoomS * mZoomK);
        ax = androidx.core.math.MathUtils.clamp(ax, mZoomX, mZoomX + mZoomW - 1);
        ay = androidx.core.math.MathUtils.clamp(ay, mZoomY, mZoomY + mZoomH - 1);
        return new int[]{Math.round(ax), Math.round(ay)};
    }
    private void startCanvasRectFollower(final android.view.SurfaceView sv) {
        final File rectFile = new File(Tools.DIR_DATA, "gpu_canvas_rect.txt");
        rectFile.delete();
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        h.post(new Runnable() {
            @Override public void run() {
                try {
                    if (rectFile.exists() && mTextureView.getWidth() > 0) {
                        String s = Tools.read(rectFile.getAbsolutePath()).trim();
                        String[] p = s.split(" ");
                        if (p.length == 4) {
                            int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]), w = Integer.parseInt(p[2]), hh = Integer.parseInt(p[3]);
                            final String key = s + "|" + mTextureView.getWidth() + "x" + mTextureView.getHeight() + "@" + mTextureView.getX() + "," + mTextureView.getY() + "|" + AWTCanvasView.AWT_CANVAS_WIDTH;
                            if (!key.equals(mRectKey) && w > 0 && hh > 0) {
                                mRectKey = key;
                                final float sx = mTextureView.getWidth() / (float) AWTCanvasView.AWT_CANVAS_WIDTH;
                                final float sy = mTextureView.getHeight() / (float) AWTCanvasView.AWT_CANVAS_HEIGHT;
                                // A canvas smaller than the window (Fixed mode, 765x503) is scaled up to fit, centred.
                                // Same pixels, just displayed larger; touches are mapped back through mZoom*.
                                float k = Math.min(AWTCanvasView.AWT_CANVAS_WIDTH / (float) w, AWTCanvasView.AWT_CANVAS_HEIGHT / (float) hh);
                                if (k < 1.02f) k = 1f;
                                final int pw = Math.max(1, Math.round(w * sx * k)), ph = Math.max(1, Math.round(hh * sy * k));
                                final float tx = k > 1f ? (mTextureView.getWidth() - pw) / 2f : x * sx;
                                final float ty = k > 1f ? (mTextureView.getHeight() - ph) / 2f : y * sy;
                                mZoomK = k; mZoomOx = tx; mZoomOy = ty; mZoomX = x; mZoomY = y; mZoomW = w; mZoomH = hh; mZoomS = sx;
                                Logger.appendToLog("[gpu] game canvas " + w + "x" + hh + " at " + x + "," + y + " -> surface follows it (view " + pw + "x" + ph + ", zoom " + k + ")");
                                sv.getHolder().setFixedSize(w, hh);
                                // Absolute placement inside the parent (no dependence on layout timing): top-left anchored with margins.
                                androidx.constraintlayout.widget.ConstraintLayout.LayoutParams lp =
                                        new androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(pw, ph);
                                lp.startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
                                lp.topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
                                lp.leftMargin = Math.round(mTextureView.getX() + tx);
                                lp.topMargin = Math.round(mTextureView.getY() + ty);
                                sv.setTranslationX(0); sv.setTranslationY(0);
                                sv.setLayoutParams(lp);
                            }
                        }
                    }
                } catch (Throwable ignored) { }
                h.postDelayed(this, 150);
            }
        });
    }

    public int launchJavaRuntime(Runtime runtime, String javaArgs) {
        JREUtils.redirectAndPrintJRELog();
        try {
            if (runtime == null || runtime.versionString == null) {
                throw new IllegalStateException("Selected Java runtime is not installed");
            }

            List<String> javaArgList = new ArrayList<>();
            File gamedir = new File(Tools.DIR_DATA);

            // Enable Caciocavallo
            Tools.getCacioJavaArgs(javaArgList, false);
            Logger.appendToLog("Info: Selected Java runtime: " + runtime.name
                    + " (Java " + runtime.javaVersion + ")");
            // Sound: the game's Java Sound lines stream PCM to AudioBridge (see rs.compat.audio).
            File audioJar = new File(Tools.DIR_DATA, "compat.jar");
            Tools.copyAssetFile(this, "dev/compat.jar", Tools.DIR_DATA, true);
            try {
                long[] audio = AudioBridge.start();
                javaArgList.add("-Drs.audio.port=" + audio[0]);
                javaArgList.add("-Drs.audio.token=" + audio[1]);
                javaArgList.add("-Djavax.sound.sampled.SourceDataLine=rs.compat.audio.AndroidMixerProvider");
            } catch (IOException e) {
                Logger.appendToLog("Warning: sound disabled: " + e);
            }
            if (ScapeSettings.profile(this)) {
                javaArgList.add("-Drs.profile=true");
                javaArgList.add("-XX:+PrintCompilation"); // shows whether the hot drawing methods get fully optimized
            }
            if (ScapeSettings.noFrameSleep(this)) javaArgList.add("-Ddarkan.nosleep=true");
            if (ScapeSettings.showStats(this)) javaArgList.add("-Drs.gcwatch=true"); // diagnostic logging only
            javaArgList.addAll(ScapeSettings.runtimeFlags(this));
            if (mGpu && mSinglePlayer) {
                // wait for the GPU view's window; the client asks for it when its renderer starts
                for (int i = 0; i < 100 && !GpuBridge.hasSurface(); i++) {
                    try { Thread.sleep(50); } catch (InterruptedException ignored) { break; }
                }
                Logger.appendToLog("[gpu] window ready: " + GpuBridge.hasSurface());
                javaArgList.add("-Ddarkan.gpu=true");
                javaArgList.add("-Ddarkan.rectfile=" + new File(Tools.DIR_DATA, "gpu_canvas_rect.txt").getAbsolutePath());
                javaArgList.add("-Ddarkan.gpulib=" + getApplicationInfo().nativeLibraryDir + "/libjaggl.so");
                if (ScapeSettings.glThread(this)) javaArgList.add("-Ddarkan.glthread=true");
                if (ScapeSettings.pinFastCores(this)) javaArgList.add("-Ddarkan.pincpu=true");
                if (ScapeSettings.shadowMap(this)) javaArgList.add("-Ddarkan.shadowmap=true");
            }
            if (mSinglePlayer) {
                // Offline mode: the bundled world server (with bots) and its client in one JVM.
                SinglePlayerSetup.ensureUnpacked(this, Logger::appendToLog);
                ScapeSettings.applyBots(this, SinglePlayerSetup.worldDir());
                SinglePlayerSetup.addLaunchArgs(this, javaArgList, audioJar.getAbsolutePath());
                gamedir = SinglePlayerSetup.worldDir(); // the server reads data/ and plugins/ from here
                Logger.appendToLog("Info: Java arguments: " + Arrays.toString(javaArgList.toArray(new String[0])));
                return JREUtils.launchJavaVM(this, runtime, gamedir, javaArgList, LauncherPreferences.PREF_CUSTOM_JAVA_ARGS);
            }
            File darkanHome = new File(Tools.DIR_GAME_HOME, ".darkanrs");
            if (!darkanHome.isDirectory() && !darkanHome.mkdirs()) {
                throw new IllegalStateException("Cannot create " + darkanHome);
            }
            File clientJar = DarkanClientUpdater.ensureClient(darkanHome);

            // Safe (software) renderer: toolkit 0 needs no native OpenGL library.
            // 1024 MB as before, unless the user chose an amount on the Settings screen.
            int chosenMb = ScapeSettings.chosenMemoryMb(this);
            javaArgList.add("-Xms256m");
            javaArgList.add("-Xmx" + (chosenMb > 0 ? chosenMb : 1024) + "m");
            javaArgList.add("-Dbot.enabled=false");
            javaArgList.add("-Dtoolkit=0");
            // The client bundles glibc LWJGL natives that cannot load on Android (libpthread.so.0), and LWJGL
            // always prefers a copy found on the classpath. So put Pojav's bionic builds in a folder laid out
            // like the jar's resources and place that folder BEFORE the client jar on the classpath.
            // Must be in the app's private storage: Android refuses to load native code from shared storage.
            File nativeCp = new File(Tools.DIR_DATA, "androidnatives");
            String[][] natives = {
                    {"liblwjgl.so", "linux/arm64/org/lwjgl/liblwjgl.so"},
                    {"liblwjgl_opengl.so", "linux/arm64/org/lwjgl/opengl/liblwjgl_opengl.so"},
                    {"liblwjgl_stb.so", "linux/arm64/org/lwjgl/stb/liblwjgl_stb.so"},
            };
            for (String[] n : natives) {
                File src = new File(Tools.NATIVE_LIB_DIR, n[0]);
                File dst = new File(nativeCp, n[1]);
                if (!src.isFile()) {
                    Logger.appendToLog("Warn: missing Android native " + src);
                    continue;
                }
                dst.getParentFile().mkdirs();
                java.nio.file.Files.copy(src.toPath(), dst.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Logger.appendToLog("Info: LWJGL native ready: " + dst);
            }

            // -cp instead of -jar ignores the jar manifest, so repeat its Add-Opens/Add-Exports.
            javaArgList.add("--add-opens=java.desktop/java.awt=ALL-UNNAMED");
            javaArgList.add("--add-exports=java.desktop/sun.awt.X11=ALL-UNNAMED");
            javaArgList.add("-XX:ErrorFile=" + new File(darkanHome, "logs/hs_err_%p.log").getAbsolutePath());
            javaArgList.add("-XX:+ShowCodeDetailsInExceptionMessages");
            // DevMain (inside watchdog.jar) types the saved login into the game's login screen.
            // rs.compat.SPMain wraps it with the phone's input fixes (mouse button, click target, fullscreen).
            File helperJar = new File(Tools.DIR_DATA, "watchdog.jar");
            File compatJar = new File(Tools.DIR_DATA, "compat.jar");
            Tools.copyAssetFile(this, "dev/watchdog.jar", Tools.DIR_DATA, true);
            Tools.copyAssetFile(this, "dev/compat.jar", Tools.DIR_DATA, true);
            new File(darkanHome, "logs").mkdirs();
            javaArgList.add("-Dwatchdog.out=" + new File(darkanHome, "logs/watchdog-threads.txt").getAbsolutePath());
            javaArgList.add("-Ddarkan.login=" + SavedLogin.file().getAbsolutePath());
            javaArgList.add("-Drs.main=DevMain");
            javaArgList.add("-cp");
            javaArgList.add(compatJar.getAbsolutePath() + ":" + nativeCp.getAbsolutePath() + ":" + clientJar.getAbsolutePath() + ":" + helperJar.getAbsolutePath());
            javaArgList.add("rs.compat.SPMain");
            javaArgList.add(DarkanClientUpdater.LOBBY_HOST);
            javaArgList.add(String.valueOf(DarkanClientUpdater.LOBBY_PORT));
            gamedir = darkanHome;

            Logger.appendToLog("Info: Java arguments: " + Arrays.toString(javaArgList.toArray(new String[0])));

            return JREUtils.launchJavaVM(this, runtime,gamedir,javaArgList, LauncherPreferences.PREF_CUSTOM_JAVA_ARGS);
        } catch (Throwable th) {
            Tools.showError(this, th, true);
            return -1;
        }
    }
    public void toggleKeyboard(View view) {
        mTouchCharInput.switchKeyboardState();
    }
}
