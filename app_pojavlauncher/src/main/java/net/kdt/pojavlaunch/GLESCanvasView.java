package net.kdt.pojavlaunch;

import android.content.Context;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.util.AttributeSet;

import net.kdt.pojavlaunch.utils.JREUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * GPU-backed presenter for the software-rendered AWT frame.
 *
 * The game still produces an ARGB int[] through Caciocavallo, but Android no longer
 * copies that image into a Bitmap and presents it with Canvas. The frame is uploaded
 * once to a persistent GLES texture, then scaled and composed by the GPU.
 */
public final class GLESCanvasView extends GLSurfaceView implements GLSurfaceView.Renderer {
    private static final float[] QUAD = {
            -1f, -1f, 0f, 1f,
             1f, -1f, 1f, 1f,
            -1f,  1f, 0f, 0f,
             1f,  1f, 1f, 0f
    };

    private final FloatBuffer quad;
    private int program;
    private int texture;
    private int positionHandle;
    private int texCoordHandle;
    private int textureHandle;
    private int[] rgbArray;
    private ByteBuffer uploadBuffer;
    private long nextFrameNanos;
    private boolean hasFrame;
    private long statStart;
    private int statPolls, statFrames;
    private long statBridgeNs;

    public GLESCanvasView(Context context) {
        this(context, null);
    }

    public GLESCanvasView(Context context, AttributeSet attrs) {
        super(context, attrs);
        quad = ByteBuffer.allocateDirect(QUAD.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(QUAD).position(0);
        setEGLContextClientVersion(2);
        setPreserveEGLContextOnPause(true);
        setRenderer(this);
        setRenderMode(RENDERMODE_CONTINUOUSLY);
        setFocusable(true);
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        String vertex = "attribute vec2 aPosition;" +
                "attribute vec2 aTexCoord;" +
                "varying vec2 vTexCoord;" +
                "void main(){ gl_Position=vec4(aPosition,0.0,1.0); vTexCoord=aTexCoord; }";
        // ARGB ints are stored as B,G,R,A bytes on Android's little-endian ARM devices.
        // The swizzle restores the game's intended RGB order in the fragment shader.
        String fragment = "precision mediump float;" +
                "uniform sampler2D uTexture;" +
                "varying vec2 vTexCoord;" +
                "void main(){ vec4 c=texture2D(uTexture,vTexCoord); gl_FragColor=vec4(c.b,c.g,c.r,c.a); }";
        program = linkProgram(vertex, fragment);
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition");
        texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord");
        textureHandle = GLES20.glGetUniformLocation(program, "uTexture");

        int[] ids = new int[1];
        GLES20.glGenTextures(1, ids, 0);
        texture = ids[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
        // Linear filtering avoids the severe blockiness caused by enlarging the virtual
        // 1200px frame to a modern phone display. The game itself remains pixel-faithful.
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        hasFrame = false;
        nextFrameNanos = 0;
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        int gameWidth = Math.max(1, AWTCanvasView.AWT_CANVAS_WIDTH);
        int gameHeight = Math.max(1, AWTCanvasView.AWT_CANVAS_HEIGHT);
        long gameAspectNumerator = (long) gameWidth * height;
        long surfaceAspectNumerator = (long) width * gameHeight;
        int viewportWidth;
        int viewportHeight;
        int viewportLeft;
        int viewportBottom;
        if (gameAspectNumerator > surfaceAspectNumerator) {
            // Game is wider: fit to width and add top/bottom black bars.
            viewportWidth = width;
            viewportHeight = Math.max(1, (int) ((long) width * gameHeight / gameWidth));
            viewportLeft = 0;
            viewportBottom = (height - viewportHeight) / 2;
        } else {
            // Game is taller: fit to height and add left/right black bars.
            viewportHeight = height;
            viewportWidth = Math.max(1, (int) ((long) height * gameWidth / gameHeight));
            viewportLeft = (width - viewportWidth) / 2;
            viewportBottom = 0;
        }
        GLES20.glViewport(viewportLeft, viewportBottom, viewportWidth, viewportHeight);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        long now = System.nanoTime();
        int cap = Math.max(5, Math.min(120, AWTCanvasView.fpsCap));
        long frameNanos = 1_000_000_000L / cap;
        if (nextFrameNanos == 0 || now >= nextFrameNanos) {
            presentFrame();
            nextFrameNanos = now + frameNanos;
        }
        if (!hasFrame) return;

        GLES20.glUseProgram(program);
        quad.position(0);
        GLES20.glEnableVertexAttribArray(positionHandle);
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 16, quad);
        quad.position(2);
        GLES20.glEnableVertexAttribArray(texCoordHandle);
        GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
        GLES20.glUniform1i(textureHandle, 0);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(positionHandle);
        GLES20.glDisableVertexAttribArray(texCoordHandle);
    }

    private void presentFrame() {
        int width = AWTCanvasView.AWT_CANVAS_WIDTH;
        int height = AWTCanvasView.AWT_CANVAS_HEIGHT;
        int count = width * height;
        if (rgbArray == null || rgbArray.length != count) {
            rgbArray = new int[count];
            uploadBuffer = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder());
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            hasFrame = false;
        }
        long t0 = AWTCanvasView.showStats ? System.nanoTime() : 0;
        int state = JREUtils.renderAWTScreenFrame(rgbArray);
        if (AWTCanvasView.showStats) {
            long t1 = System.nanoTime();
            statPolls++; statBridgeNs += t1 - t0;
            if (state == 2) statFrames++;
            if (statStart == 0) statStart = t1;
            if (t1 - statStart >= 3_000_000_000L) {
                double secs = (t1 - statStart) / 1e9;
                Logger.appendToLog(String.format(java.util.Locale.US,
                        "[perf] (GPU presenter) game %.1f fps | poll %.0f/s | bridge %.2f ms/poll | %dx%d",
                        statFrames / secs, statPolls / secs, statBridgeNs / 1e6 / Math.max(1, statPolls), width, height));
                statStart = t1; statPolls = 0; statFrames = 0; statBridgeNs = 0;
            }
        }
        if (state == 2 || !hasFrame) {
            uploadBuffer.asIntBuffer().put(rgbArray);
            uploadBuffer.position(0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, width, height,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, uploadBuffer);
            hasFrame = true;
        }
    }

    private static int compileShader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new IllegalStateException("GLES shader compile failed: " + log);
        }
        return shader;
    }

    private static int linkProgram(String vertex, String fragment) {
        int vs = compileShader(GLES20.GL_VERTEX_SHADER, vertex);
        int fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragment);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, vs);
        GLES20.glAttachShader(p, fs);
        GLES20.glLinkProgram(p);
        int[] status = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0);
        GLES20.glDeleteShader(vs);
        GLES20.glDeleteShader(fs);
        if (status[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(p);
            GLES20.glDeleteProgram(p);
            throw new IllegalStateException("GLES program link failed: " + log);
        }
        return p;
    }
}
