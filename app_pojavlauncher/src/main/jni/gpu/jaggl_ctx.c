#ifndef _GNU_SOURCE
#define _GNU_SOURCE
#endif
// Context, surface and native-memory glue for the client's jaggl/jaclib natives on Android.
// The client's GL calls (jaggl_gen.c) go to libgl4es, which translates desktop OpenGL to GLES2 on the
// EGL context created here. The window comes from a SurfaceView in the launcher (GpuBridge.nativeSetSurface).
#include <stdlib.h>
#include <string.h>
#include <errno.h>
#include <sys/syscall.h>
#include <unistd.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <dlfcn.h>
#include <pthread.h>
#include <stdio.h>
#include <sched.h>
#include <stdio.h>
#include "jaggl_common.h"
#include "jaggl_rt.h"

#define TAG "JagglBridge"
#define LOGI(...) do { __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__); printf("[gpu] " __VA_ARGS__); printf("\n"); fflush(stdout); } while (0)
#define LOGE(...) do { __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__); printf("[gpu] ERROR " __VA_ARGS__); printf("\n"); fflush(stdout); } while (0)

/* ---- minimal EGL declarations (resolved with dlsym so no EGL headers/link order issues) ---- */
typedef void *EGLDisplay, *EGLContext, *EGLSurface, *EGLConfig, *EGLNativeWindowType;
typedef int32_t EGLint;
typedef unsigned int EGLBoolean, EGLenum;
#define EGL_NO_DISPLAY ((EGLDisplay)0)
#define EGL_NO_CONTEXT ((EGLContext)0)
#define EGL_NO_SURFACE ((EGLSurface)0)
#define EGL_NONE 0x3038
#define EGL_RED_SIZE 0x3024
#define EGL_GREEN_SIZE 0x3023
#define EGL_BLUE_SIZE 0x3022
#define EGL_ALPHA_SIZE 0x3021
#define EGL_DEPTH_SIZE 0x3025
#define EGL_STENCIL_SIZE 0x3026
#define EGL_SURFACE_TYPE 0x3033
#define EGL_WINDOW_BIT 0x0004
#define EGL_PBUFFER_BIT 0x0001
#define EGL_RENDERABLE_TYPE 0x3040
#define EGL_OPENGL_ES2_BIT 0x0004
#define EGL_OPENGL_ES3_BIT 0x0040
#define EGL_CONTEXT_CLIENT_VERSION 0x3098
#define EGL_OPENGL_ES_API 0x30A0
#define EGL_NATIVE_VISUAL_ID 0x302E
#define EGL_WIDTH 0x3057
#define EGL_HEIGHT 0x3056

static EGLDisplay (*p_eglGetDisplay)(void *);
static EGLBoolean (*p_eglInitialize)(EGLDisplay, EGLint *, EGLint *);
static EGLBoolean (*p_eglChooseConfig)(EGLDisplay, const EGLint *, EGLConfig *, EGLint, EGLint *);
static EGLBoolean (*p_eglGetConfigAttrib)(EGLDisplay, EGLConfig, EGLint, EGLint *);
static EGLBoolean (*p_eglBindAPI)(EGLenum);
static EGLContext (*p_eglCreateContext)(EGLDisplay, EGLConfig, EGLContext, const EGLint *);
static EGLSurface (*p_eglCreateWindowSurface)(EGLDisplay, EGLConfig, EGLNativeWindowType, const EGLint *);
static EGLSurface (*p_eglCreatePbufferSurface)(EGLDisplay, EGLConfig, const EGLint *);
static EGLBoolean (*p_eglMakeCurrent)(EGLDisplay, EGLSurface, EGLSurface, EGLContext);
static EGLBoolean (*p_eglSwapBuffers)(EGLDisplay, EGLSurface);
static EGLBoolean (*p_eglSwapInterval)(EGLDisplay, EGLint);
static EGLBoolean (*p_eglDestroySurface)(EGLDisplay, EGLSurface);
static EGLBoolean (*p_eglDestroyContext)(EGLDisplay, EGLContext);
static EGLint (*p_eglGetError)(void);
static void *(*p_eglGetProcAddress)(const char *);
static EGLBoolean (*p_eglQuerySurface)(EGLDisplay, EGLSurface, EGLint, EGLint *);

static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static ANativeWindow *g_window;          // set by the launcher's SurfaceView
static EGLDisplay g_dpy;
static EGLConfig g_cfg;
static EGLContext g_ctx;
static EGLSurface g_surf;
static void *g_gl4es;
static int g_swapCalls;
static volatile long long g_swaps;
unsigned long long jg_gl_ns, jg_draw_ns, jg_calls, jg_draws;
static unsigned long long g_swapNs, g_statStart, g_statSwaps;
static unsigned long long g_cpu0, g_rcpu0, g_rbusy0, g_wsync0, g_wswap0, g_wfull0, g_syncs0, g_cmds0, g_wfence0, g_fences0;
static int g_es = 2;

/* Small logical GL state cache. Calls are issued from one game/render thread today.
 * A cache miss always forwards to gl4es; object deletion invalidates bindings so reused
 * GL names cannot be mistaken for the previous object's state. */
typedef struct { int key, value, valid; } JagglStatePair;
static int g_activeTexture = 0x84C0; /* GL_TEXTURE0 is the OpenGL default */
static int g_activeTextureValid = 1;
static int g_program, g_programValid;
/* Small direct-mapped uniform cache. Values are compared bit-for-bit so -0,
 * NaNs, and exact float payloads preserve GL's update semantics. Collisions
 * only reduce cache hits; they never suppress a required GL update. */
#define JG_UNIFORM_CACHE_SIZE 512
typedef struct {
	int program, location, type, count, valid;
	uint32_t value[4];
} JagglUniformEntry;
static JagglUniformEntry g_uniformCache[JG_UNIFORM_CACHE_SIZE];

static int g_cache_initialized;
static JagglStatePair g_textureBindings[32][5];
static JagglStatePair g_bufferBindings[16];
static JagglStatePair g_framebufferBindings[4];
static JagglStatePair g_renderbufferBindings[2];
unsigned long long jg_skipped;

/* Per-wrapper GL profile. __COUNTER__ assigns each generated JNI wrapper a stable
 * slot at compile time, avoiding string hashing or table lookup on every GL call. */
#define JG_PROFILE_SLOTS 512
typedef struct { const char *name; unsigned long long ns, calls; } JagglCallProfile;
static JagglCallProfile g_callProfile[JG_PROFILE_SLOTS];

void jg_record_call(unsigned int id, const char *name, unsigned long long ns, int is_draw) {
	if (id >= JG_PROFILE_SLOTS) return;
	JagglCallProfile *p = &g_callProfile[id];
	if (!p->name) p->name = name;
	p->ns += ns;
	p->calls++;
}

void jg_report_call_profile(void) {
	unsigned int best[8];
	for (int k = 0; k < 8; k++) {
		best[k] = JG_PROFILE_SLOTS;
		for (unsigned int i = 0; i < JG_PROFILE_SLOTS; i++) {
			if (!g_callProfile[i].calls) continue;
			int used = 0;
			for (int j = 0; j < k; j++) if (best[j] == i) used = 1;
			if (used) continue;
			if (best[k] == JG_PROFILE_SLOTS || g_callProfile[i].ns > g_callProfile[best[k]].ns) best[k] = i;
		}
	}
	for (int k = 0; k < 8; k++) {
		unsigned int i = best[k];
		if (i == JG_PROFILE_SLOTS) break;
		LOGI("glprof: %s | %.3f ms | %llu calls", g_callProfile[i].name, g_callProfile[i].ns / 1e6, g_callProfile[i].calls);
	}
	memset(g_callProfile, 0, sizeof(g_callProfile));
}

static int state_pair_check(JagglStatePair *pairs, int count, int key, int value) {
	int free_slot = -1;
	for (int i = 0; i < count; i++) {
		if (pairs[i].valid && pairs[i].key == key) {
			if (pairs[i].value == value) return 0;
			pairs[i].value = value;
			return 1;
		}
		if (!pairs[i].valid && free_slot < 0) free_slot = i;
	}
	if (free_slot >= 0) {
		pairs[free_slot].key = key;
		pairs[free_slot].value = value;
		pairs[free_slot].valid = 1;
	}
	/* Unknown targets are never cached, so correctness wins over cache coverage. */
	return 1;
}

static int texture_target_slot(int target) {
	switch (target) {
		case 0x0DE0: return 0; /* GL_TEXTURE_1D */
		case 0x0DE1: return 1; /* GL_TEXTURE_2D */
		case 0x806F: return 2; /* GL_TEXTURE_3D */
		case 0x8513: return 3; /* GL_TEXTURE_CUBE_MAP */
		case 0x84F5: return 4; /* GL_TEXTURE_RECTANGLE */
		default: return -1;
	}
}

void jaggl_cache_invalidate_uniforms(void) {
	memset(g_uniformCache, 0, sizeof(g_uniformCache));
}

void jaggl_cache_invalidate_bindings(void) {
	for (int u = 0; u < 32; u++)
		for (int t = 0; t < 5; t++) g_textureBindings[u][t].valid = 0;
	for (int i = 0; i < 16; i++) g_bufferBindings[i].valid = 0;
	for (int i = 0; i < 4; i++) g_framebufferBindings[i].valid = 0;
	for (int i = 0; i < 2; i++) g_renderbufferBindings[i].valid = 0;
	g_programValid = 0;
	jaggl_cache_invalidate_uniforms();
}

void jaggl_cache_reset(void) {
	g_activeTexture = 0x84C0;
	g_activeTextureValid = 1;
	jaggl_cache_invalidate_bindings();
	jg_skipped = 0;
}

int jaggl_cache_active_texture(int texture) {
	if (g_activeTextureValid && g_activeTexture == texture) return 0;
	g_activeTexture = texture;
	g_activeTextureValid = 1;
	return 1;
}

int jaggl_cache_bind_texture(int target, int texture) {
	int unit = g_activeTexture - 0x84C0;
	int slot = texture_target_slot(target);
	if (unit < 0 || unit >= 32 || slot < 0) return 1;
	JagglStatePair *p = &g_textureBindings[unit][slot];
	if (p->valid && p->value == texture) return 0;
	p->value = texture; p->valid = 1;
	return 1;
}

int jaggl_cache_bind_buffer(int target, int buffer) {
	return state_pair_check(g_bufferBindings, 16, target, buffer);
}

int jaggl_cache_use_program(int program) {
	if (g_programValid && g_program == program) return 0;
	g_program = program; g_programValid = 1;
	return 1;
}

int jaggl_cache_uniform(int location, int type, const uint32_t *values, int count) {
	if (!g_programValid || g_program == 0 || location < 0 || count < 1 || count > 4)
		return 0;
	unsigned int h = ((unsigned int)g_program * 0x9e3779b1u) ^
		((unsigned int)location * 0x85ebca6bu) ^ ((unsigned int)type * 0xc2b2ae35u);
	JagglUniformEntry *e = &g_uniformCache[h & (JG_UNIFORM_CACHE_SIZE - 1)];
	if (e->valid && e->program == g_program && e->location == location &&
		e->type == type && e->count == count &&
		memcmp(e->value, values, (size_t)count * sizeof(uint32_t)) == 0) {
		jg_skipped++;
		return 1;
	}
	e->program = g_program;
	e->location = location;
	e->type = type;
	e->count = count;
	memcpy(e->value, values, (size_t)count * sizeof(uint32_t));
	e->valid = 1;
	return 0;
}

int jaggl_cache_bind_framebuffer(int target, int framebuffer) {
	return state_pair_check(g_framebufferBindings, 4, target, framebuffer);
}

int jaggl_cache_bind_renderbuffer(int target, int renderbuffer) {
	return state_pair_check(g_renderbufferBindings, 2, target, renderbuffer);
}

static int load_egl(void) {
	if (p_eglGetDisplay) return 1;
	void *h = dlopen("libEGL.so", RTLD_NOW | RTLD_GLOBAL);
	if (!h) { LOGE("dlopen libEGL failed: %s", dlerror()); return 0; }
#define L(n) p_##n = dlsym(h, #n); if (!p_##n) { LOGE("missing " #n); return 0; }
	L(eglGetDisplay) L(eglInitialize) L(eglChooseConfig) L(eglGetConfigAttrib) L(eglBindAPI) L(eglCreateContext)
	L(eglCreateWindowSurface) L(eglCreatePbufferSurface) L(eglMakeCurrent) L(eglSwapBuffers) L(eglSwapInterval)
	L(eglDestroySurface) L(eglDestroyContext) L(eglGetError) L(eglGetProcAddress) L(eglQuerySurface)
#undef L
	return 1;
}

static void *open_gl4es(void) {
	if (g_gl4es) return g_gl4es;
	// gl4es reads its settings from the environment when it is first loaded
	// gl4es must be told the same GLES version as the EGL context we create (it emits different shader code for ES 2 and 3)
	setenv("LIBGL_ES", "2", 0);
	setenv("LIBGL_NOBANNER", "1", 0);
	const char *dir = getenv("POJAV_NATIVEDIR");
	char path[1024];
	setenv("LIBGL_LOGSHADERERROR", "1", 0);
	// our own build of upstream gl4es first (the bundled libgl4es_114.so is a modified fork), then the bundled one
	void *h = dlopen("libgl4es_gpu.so", RTLD_NOW | RTLD_GLOBAL);
	if (!h && dir) { snprintf(path, sizeof path, "%s/libgl4es_gpu.so", dir); h = dlopen(path, RTLD_NOW | RTLD_GLOBAL); }
	const char *which = "libgl4es_gpu.so";
	if (!h) {
		LOGE("libgl4es_gpu.so not loadable (%s), using libgl4es_114.so", dlerror());
		which = "libgl4es_114.so";
		h = dlopen("libgl4es_114.so", RTLD_NOW | RTLD_GLOBAL);
		if (!h && dir) { snprintf(path, sizeof path, "%s/libgl4es_114.so", dir); h = dlopen(path, RTLD_NOW | RTLD_GLOBAL); }
	}
	if (!h) { LOGE("cannot load gl4es: %s", dlerror()); return NULL; }
	LOGI("gl4es: %s", which);
	void (*setgpa)(void *) = dlsym(h, "set_getprocaddress");
	if (setgpa) setgpa((void *)p_eglGetProcAddress);
	g_gl4es = h;
	LOGI("gl4es loaded");
	return h;
}

void *jaggl_real_glsym(const char *name) {
	void *h = open_gl4es();
	void *f = h ? dlsym(h, name) : NULL;
	if (!f) LOGE("GL function not available: %s", name);
	return f;
}

/* The wrappers get the render-thread proxies (jaggl_proxy.c); with the render thread off a proxy just calls gl4es. */
void *jaggl_glsym(const char *name) {
	void *p = jg_proxy_lookup(name);
	return p ? p : jaggl_real_glsym(name);
}

/* ---- render thread glue (see jaggl_rt.c) ---- */
/* scheduler view of the calling thread: run-queue delay (runnable but waiting for a core) and context switches */
static void sched_read(unsigned long long *delay_ns, long *vol, long *invol) {
	*delay_ns = 0; *vol = 0; *invol = 0;
	FILE *f = fopen("/proc/thread-self/schedstat", "r");
	if (f) { unsigned long long a = 0, b = 0, c = 0; if (fscanf(f, "%llu %llu %llu", &a, &b, &c) >= 2) *delay_ns = b; fclose(f); }
	f = fopen("/proc/thread-self/status", "r");
	if (f) {
		char line[128];
		while (fgets(line, sizeof line, f)) {
			if (!strncmp(line, "voluntary_ctxt_switches:", 24)) *vol = atol(line + 24);
			else if (!strncmp(line, "nonvoluntary_ctxt_switches:", 27)) *invol = atol(line + 27);
		}
		fclose(f);
	}
}
static unsigned long long g_sd0; static long g_sv0, g_si0, g_shm0, g_fm0; static unsigned long long g_shb0;
static int cpu_khz(int cpu) {
	char path[96]; int v = 0;
	if (cpu < 0) return 0;
	snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpufreq/scaling_cur_freq", cpu);
	FILE *f = fopen(path, "r");
	if (f) { if (fscanf(f, "%d", &v) != 1) v = 0; fclose(f); }
	return v;
}

/* ---- optional CPU pinning (setting "Run the game and GL threads on the fast cores", -Ddarkan.pincpu=true) ----
 * The phone has 2 fast cores and 6 slow ones; the logs show the game thread hopping onto slow cores. Fast = highest cpuinfo_max_freq. */
static int g_pin, g_pinned;
int jg_rt_pin_cpu = -1;
static int pick_fast(int *fast1, int *fast2) {
	long maxf[16]; long best = 0; int n = 0;
	for (int i = 0; i < 16; i++) {
		char path[96]; snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", i);
		FILE *f = fopen(path, "r"); maxf[i] = 0;
		if (f) { if (fscanf(f, "%ld", &maxf[i]) != 1) maxf[i] = 0; fclose(f); n++; }
		if (maxf[i] > best) best = maxf[i];
	}
	int a = -1, b = -1;
	for (int i = 15; i >= 0; i--) if (maxf[i] == best && best > 0) { if (a < 0) a = i; else if (b < 0) b = i; }
	long minf = best;
	for (int i = 0; i < 16; i++) if (maxf[i] > 0 && maxf[i] < minf) minf = maxf[i];
	if (a < 0 || minf == best) return 0;           /* all cores alike: nothing to pin to */
	*fast1 = a; *fast2 = b;
	return 1;
}
static void pin_self(int cpu) {
	cpu_set_t set; CPU_ZERO(&set); CPU_SET(cpu, &set);
	int r = sched_setaffinity(0, sizeof set, &set);
	LOGI("cpu pinning: sched_setaffinity(cpu%d) returned %d errno %d, now on cpu%d", cpu, r, r ? errno : 0, sched_getcpu());
}
static int g_pin_a = -1, g_pin_tid;
static void pin_game_thread_once(void) {
	if (!g_pin) return;
	int tid = (int)syscall(SYS_gettid);
	if (g_pinned && tid == g_pin_tid) return;   /* the thread calling swap can change (loading screen -> game thread): pin whichever calls now */
	int first = !g_pinned;
	g_pinned = 1; g_pin_tid = tid;
	int a, b = -1;
	if (first) {
		if (!pick_fast(&a, &b)) { LOGI("cpu pinning: no fast/slow core split found, not pinning"); g_pin = 0; return; }
		g_pin_a = a; jg_rt_pin_cpu = b;
	}
	pin_self(g_pin_a);
	LOGI("cpu pinning: swap thread tid %d -> cpu%d, render thread -> cpu%d", tid, g_pin_a, jg_rt_pin_cpu);
}

static int g_want_rt, g_rt_disabled, g_rt_ctx_ok;
static volatile unsigned long long g_rt_swapNs;

static int g_rt_ctx_error, g_rt_release_error;
static int rt_special(unsigned id, char *rec, uint64_t *ret) {
	switch (id) {
	case 0x7001: {   /* present the frame */
		unsigned long long t0 = jg_now();
		EGLBoolean ok = p_eglSwapBuffers(g_dpy, g_surf);
		g_rt_swapNs += jg_now() - t0;
		if (!ok && g_swapCalls++ < 5) LOGE("eglSwapBuffers failed: %04x", p_eglGetError());
		jg_rt_frame_done();
		return 0;
	}
	case 0x7002:
		g_rt_ctx_ok = p_eglMakeCurrent(g_dpy, g_surf, g_surf, g_ctx) ? 1 : 0;
		g_rt_ctx_error = g_rt_ctx_ok ? 0 : p_eglGetError();
		return 0;
	case 0x7003:
		if (!p_eglMakeCurrent(g_dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT))
			g_rt_release_error = p_eglGetError();
		else
			g_rt_release_error = 0;
		return 1;
	case 0x7004: *ret = (uint64_t)g_rt_ctx_ok; return 0;
	}
	return 0;
}
static void rt_log(const char *msg) { LOGI("sync calls per frame (top): %s", msg); }

/* Give the GL context back to the game thread (before any call that touches the context or surface). */
static int rt_restore_game_context(const char *where) {
	if (!g_ctx || !g_surf) return 1;
	if (p_eglMakeCurrent(g_dpy, g_surf, g_surf, g_ctx)) return 1;
	int e = p_eglGetError();
	LOGE("%s: game-thread eglMakeCurrent failed: %04x", where, e);
	return 0;
}
static void rt_halt(void) {
	if (!jg_rt_on) return;
	g_rt_release_error = 0;
	jg_rt_stop();
	if (g_rt_release_error)
		LOGE("render thread: eglMakeCurrent release failed: %04x", g_rt_release_error);
	rt_restore_game_context("render-thread shutdown");
}
void jg_rt_fallback(const char *why) {
	LOGE("render thread switched off: %s", why);
	g_rt_disabled = 1;
	rt_halt();
}
static void rt_try_start(void) {
	jg_rt_special = rt_special; jg_rt_log = rt_log;
	g_rt_ctx_ok = 0;
	g_rt_ctx_error = 0;
	g_rt_release_error = 0;
	if (!p_eglMakeCurrent(g_dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)) {
		int e = p_eglGetError();
		LOGE("render thread: game-thread context release failed: %04x; keeping render thread disabled", e);
		g_rt_disabled = 1;
		return;
	}
	if (!jg_rt_start()) {
		LOGE("render thread: pthread_create failed");
		g_rt_disabled = 1;
		rt_restore_game_context("thread creation fallback");
		return;
	}
	char *rec = jg_rt_alloc(0x7004, 0, 0, NULL);
	jg_rt_sync(rec);
	if (!jg_rt_ret) {
		LOGE("render thread: context acquisition failed on worker (EGL error %04x); disabling worker", g_rt_ctx_error);
		g_rt_disabled = 1;
		rt_halt();
		return;
	}
	LOGI("render thread on: GL calls now run on their own thread");
}

/* The client's shaders come from a desktop compiler (Cg) and use names such as `output`, which GLSL ES reserves. */
char *jaggl_fix_shader(const char *src) {
	static const char *const bad[] = { "output", "input", NULL };
	size_t n = strlen(src);
	char *out = malloc(n * 2 + 16);
	if (!out) return NULL;
	size_t o = 0; int changed = 0;
	for (size_t i = 0; i < n;) {
		int idc = (src[i] == '_' || (src[i] >= 'a' && src[i] <= 'z') || (src[i] >= 'A' && src[i] <= 'Z'));
		if (!idc) { out[o++] = src[i++]; continue; }
		size_t j = i;
		while (j < n && (src[j] == '_' || (src[j] >= 'a' && src[j] <= 'z') || (src[j] >= 'A' && src[j] <= 'Z') || (src[j] >= '0' && src[j] <= '9'))) j++;
		size_t len = j - i;
		int hit = 0;
		if (i == 0 || (src[i - 1] != '.' && !(src[i - 1] >= '0' && src[i - 1] <= '9')))
			for (int b = 0; bad[b]; b++) if (strlen(bad[b]) == len && !strncmp(src + i, bad[b], len)) hit = 1;
		memcpy(out + o, src + i, len); o += len;
		if (hit) { out[o++] = '_'; out[o++] = 'v'; changed++; }
		i = j;
	}
	out[o] = 0;
	if (!changed) { free(out); return NULL; }
	return out;
}

/* ---- launcher side: hand the SurfaceView's window to the native layer ---- */
JNIEXPORT void JNICALL Java_net_kdt_pojavlaunch_GpuBridge_nativeSetSurface(JNIEnv *env, jclass cls, jobject surface) {
	pthread_mutex_lock(&g_lock);
	if (g_window) { ANativeWindow_release(g_window); g_window = NULL; }
	if (surface) g_window = ANativeWindow_fromSurface(env, surface);
	LOGI("surface %s (%p)", surface ? "set" : "cleared", g_window);
	pthread_mutex_unlock(&g_lock);
}

JNIEXPORT jlong JNICALL Java_net_kdt_pojavlaunch_GpuBridge_nativeSwapCount(JNIEnv *env, jclass cls) {
	return g_swaps;
}

JNIEXPORT jboolean JNICALL Java_net_kdt_pojavlaunch_GpuBridge_nativeHasSurface(JNIEnv *env, jclass cls) {
	return g_window != NULL;
}

/* ---- jaggl.OpenGL context natives ---- */
static int make_surface(void) {
	if (g_surf) { p_eglMakeCurrent(g_dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT); p_eglDestroySurface(g_dpy, g_surf); g_surf = 0; }
	if (g_window) {
		EGLint fmt = 0; p_eglGetConfigAttrib(g_dpy, g_cfg, EGL_NATIVE_VISUAL_ID, &fmt);
		ANativeWindow_setBuffersGeometry(g_window, 0, 0, fmt);
		g_surf = p_eglCreateWindowSurface(g_dpy, g_cfg, g_window, NULL);
	} else {
		const EGLint pb[] = { EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE };
		g_surf = p_eglCreatePbufferSurface(g_dpy, g_cfg, pb);
	}
	if (!g_surf) { LOGE("surface creation failed: %04x", p_eglGetError()); return 0; }
	return 1;
}

JNIEXPORT jlong JNICALL Java_jaggl_OpenGL_init(JNIEnv *env, jobject self, jobject canvas, jint r, jint g, jint b, jint depth, jint stencil, jint samples) {
	rt_halt();
	{
		jclass bc = (*env)->FindClass(env, "java/lang/Boolean");
		jmethodID gb = bc ? (*env)->GetStaticMethodID(env, bc, "getBoolean", "(Ljava/lang/String;)Z") : 0;
		jstring key = (*env)->NewStringUTF(env, "darkan.glthread");
		g_want_rt = gb && key ? (*env)->CallStaticBooleanMethod(env, bc, gb, key) : 0;
		jstring key2 = (*env)->NewStringUTF(env, "darkan.pincpu");
		g_pin = gb && key2 ? (*env)->CallStaticBooleanMethod(env, bc, gb, key2) : 0;
#ifdef __OPTIMIZE__
		LOGI("native build: libjaggl.so compiled with optimisation ON");
#else
		LOGI("native build: libjaggl.so compiled with optimisation OFF");
#endif
		jstring key3 = (*env)->NewStringUTF(env, "darkan.shadowmap");
		jg_shadow_on = gb && key3 ? (*env)->CallStaticBooleanMethod(env, bc, gb, key3) : 0;
		if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
	}
	pthread_mutex_lock(&g_lock);
	jlong result = 0;
	if (!load_egl()) goto done;
	if (!g_window) { LOGE("init: no window from the launcher (GPU view not ready)"); goto done; }
	if (!g_dpy) {
		g_dpy = p_eglGetDisplay(NULL);
		if (!g_dpy || !p_eglInitialize(g_dpy, NULL, NULL)) { LOGE("eglInitialize failed"); g_dpy = 0; goto done; }
	}
	if (!g_ctx) {
		if (!open_gl4es()) goto done;
		{ const char *e = getenv("LIBGL_ES"); g_es = (e && atoi(e) >= 3) ? 3 : 2; }
		LOGI("using GLES %d context", g_es);
		const EGLint rt = g_es >= 3 ? EGL_OPENGL_ES3_BIT : EGL_OPENGL_ES2_BIT;
		const EGLint attr[] = { EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8,
			EGL_DEPTH_SIZE, 24, EGL_STENCIL_SIZE, stencil > 0 ? 8 : 0, EGL_SURFACE_TYPE, EGL_WINDOW_BIT | EGL_PBUFFER_BIT,
			EGL_RENDERABLE_TYPE, rt, EGL_NONE };
		EGLint n = 0;
		if (!p_eglChooseConfig(g_dpy, attr, &g_cfg, 1, &n) || n < 1) {
			const EGLint attr2[] = { EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_DEPTH_SIZE, 16,
				EGL_SURFACE_TYPE, EGL_WINDOW_BIT, EGL_RENDERABLE_TYPE, rt, EGL_NONE };
			if (!p_eglChooseConfig(g_dpy, attr2, &g_cfg, 1, &n) || n < 1) { LOGE("no EGL config"); goto done; }
		}
		p_eglBindAPI(EGL_OPENGL_ES_API);
		const EGLint ca[] = { EGL_CONTEXT_CLIENT_VERSION, g_es, EGL_NONE };
		g_ctx = p_eglCreateContext(g_dpy, g_cfg, EGL_NO_CONTEXT, ca);
		if (!g_ctx) { LOGE("eglCreateContext failed: %04x", p_eglGetError()); goto done; }
	}
	if (!g_surf && !make_surface()) goto done;
	if (!p_eglMakeCurrent(g_dpy, g_surf, g_surf, g_ctx)) { LOGE("eglMakeCurrent failed: %04x", p_eglGetError()); goto done; }
	if (!g_cache_initialized) { jaggl_cache_reset(); g_cache_initialized = 1; }
	if (!open_gl4es()) goto done;
	{
		const char *(*gs)(int) = jaggl_glsym("glGetString");
		if (gs) LOGI("GL_VENDOR=%s GL_RENDERER=%s GL_VERSION=%s", gs(0x1F00), gs(0x1F01), gs(0x1F02));
	}
	result = (jlong)(intptr_t)g_ctx;
done:
	pthread_mutex_unlock(&g_lock);
	return result;
}

JNIEXPORT jboolean JNICALL Java_jaggl_OpenGL_attachPeer(JNIEnv *env, jobject self) {
	rt_halt();
	if (!g_ctx || !g_surf) return JNI_FALSE;
	return p_eglMakeCurrent(g_dpy, g_surf, g_surf, g_ctx) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_jaggl_OpenGL_detachPeer(JNIEnv *env, jobject self) {
	rt_halt();
	if (g_dpy) p_eglMakeCurrent(g_dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
}
JNIEXPORT jboolean JNICALL Java_jaggl_OpenGL_arePbuffersAvailable(JNIEnv *env, jobject self) { return JNI_FALSE; }
JNIEXPORT jlong JNICALL Java_jaggl_OpenGL_createPbuffer(JNIEnv *env, jobject self, jint w, jint h) { return 0; }
JNIEXPORT void JNICALL Java_jaggl_OpenGL_releasePbuffer(JNIEnv *env, jobject self, jlong p) {}
JNIEXPORT void JNICALL Java_jaggl_OpenGL_setPbuffer(JNIEnv *env, jobject self, jlong p) {}
JNIEXPORT jlong JNICALL Java_jaggl_OpenGL_prepareSurface(JNIEnv *env, jobject self, jobject canvas) { return g_surf ? (jlong)(intptr_t)g_surf : 1; }
JNIEXPORT void JNICALL Java_jaggl_OpenGL_releaseSurface(JNIEnv *env, jobject self, jobject canvas, jlong s) {}
JNIEXPORT jboolean JNICALL Java_jaggl_OpenGL_setSurface(JNIEnv *env, jobject self, jlong s) {
	rt_halt();
	if (!g_ctx || !g_surf) return JNI_FALSE;
	return p_eglMakeCurrent(g_dpy, g_surf, g_surf, g_ctx) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_jaggl_OpenGL_surfaceResized(JNIEnv *env, jobject self, jlong s) {}
JNIEXPORT void JNICALL Java_jaggl_OpenGL_setSwapInterval(JNIEnv *env, jobject self, jint i) { if (g_dpy) p_eglSwapInterval(g_dpy, i); }
JNIEXPORT void JNICALL Java_jaggl_OpenGL_swapBuffers(JNIEnv *env, jobject self, jlong s) {
	if (!g_surf) return;
	unsigned long long t0 = jg_now();
	int ok = 1;
	pin_game_thread_once();
	if (g_want_rt && !g_rt_disabled && !jg_rt_on && g_swaps >= 3) rt_try_start();
	if (jg_rt_on) {
		jg_rt_end_frame();            /* queues the swap; waits for the previous frame to be on screen */
	} else {
		ok = p_eglSwapBuffers(g_dpy, g_surf) ? 1 : 0;
	}
	unsigned long long t1 = jg_now();
	g_swapNs += t1 - t0;
	if (ok) {
		g_swaps++;
		if (!g_statStart) {
			g_statStart = t1; g_statSwaps = g_swaps; g_cpu0 = jg_thread_cpu_ns();
			g_rcpu0 = jg_rt_render_cpu_ns(); g_rbusy0 = jg_rt_render_busy_ns(); g_wsync0 = jg_rt_wait_sync_ns; g_wswap0 = jg_rt_wait_swap_ns; g_wfull0 = jg_rt_wait_full_ns;
			g_syncs0 = jg_rt_syncs; g_cmds0 = jg_rt_cmds; g_wfence0 = jg_rt_wait_fence_ns; g_fences0 = jg_rt_fences;
		} else if (t1 - g_statStart >= 3000000000ull) {
			double secs = (t1 - g_statStart) / 1e9, frames = (double)(g_swaps - g_statSwaps);
			double cpu = (jg_thread_cpu_ns() - g_cpu0) / 1e6 / (frames > 0 ? frames : 1);
			if (frames > 0 && jg_rt_on) {
				double wsync = (jg_rt_wait_sync_ns - g_wsync0) / 1e6 / frames, wswap = (jg_rt_wait_swap_ns - g_wswap0) / 1e6 / frames, wfull = (jg_rt_wait_full_ns - g_wfull0) / 1e6 / frames;
				double wfence = (jg_rt_wait_fence_ns - g_wfence0) / 1e6 / frames;
				double wall = secs * 1000.0 / frames;
				int gc = sched_getcpu(), rc = jg_rt_render_cpu_id();
				LOGI("perf: %.1f fps (%.1f ms/frame) | render thread ON | game thread: %.1f ms cpu, waits %.1f ms (syncs %.1f, buffer fence %.1f in %.1f/frame, previous frame %.1f, queue full %.1f), NOT RUNNING/other %.1f ms | render thread: %.1f ms busy, %.1f ms cpu | cpus game %d (%d kHz) render %d (%d kHz) | %.0f queued calls, %.1f sync calls per frame | %.0f draws/frame, %.0f other GL calls/frame | %.0f redundant state calls skipped/frame",
					frames / secs, wall, cpu, wsync + wfence + wswap + wfull, wsync, wfence, (jg_rt_fences - g_fences0) / frames, wswap, wfull,
					wall - cpu - (wsync + wfence + wswap + wfull),
					(jg_rt_render_busy_ns() - g_rbusy0) / 1e6 / frames, (jg_rt_render_cpu_ns() - g_rcpu0) / 1e6 / frames,
					gc, cpu_khz(gc), rc, cpu_khz(rc),
					(jg_rt_cmds - g_cmds0) / frames, (jg_rt_syncs - g_syncs0) / frames, jg_draws / frames, (jg_calls - jg_draws) / frames, (double)jg_skipped / frames);
				jg_rt_report_syncs(frames);
				{ unsigned long long d; long v, iv; sched_read(&d, &v, &iv);
				  LOGI("buffer maps per frame: %.1f from private shadow copies (%.2f MB copied into the queue), %.1f fenced (old path); shadow setting %s",
					(jg_map_shadow_maps - g_shm0) / frames, (jg_map_shadow_bytes - g_shb0) / 1048576.0 / frames, (jg_map_fenced_maps - g_fm0) / frames, jg_shadow_on ? "ON" : "off");
				  LOGI("buffer shadow setup (totals since start): %llu buffers shadowed, %llu not shadowed because size unknown, %llu because larger than 4 MB (largest %llu KB)",
					jg_map_learn_ok, jg_map_learn_nosize, jg_map_learn_big, jg_map_big_max / 1024);
				  LOGI("sched (game thread, per frame): runnable-but-waiting-for-a-core %.2f ms, voluntary switches (blocked/slept) %.1f, involuntary (preempted) %.1f",
					(d - g_sd0) / 1e6 / frames, (v - g_sv0) / frames, (iv - g_si0) / frames); }
			} else if (frames > 0) {
				LOGI("perf: %.1f fps | game thread: %.1f ms cpu/frame | %.0f draws/frame, %.0f other GL calls/frame | %.0f redundant state calls skipped/frame | %.1f ms waiting in swap",
					frames / secs, cpu, jg_draws / frames, (jg_calls - jg_draws) / frames,
					(double)jg_skipped / frames, g_swapNs / 1e6 / frames);
			}
			sched_read(&g_sd0, &g_sv0, &g_si0); g_shm0 = jg_map_shadow_maps; g_shb0 = jg_map_shadow_bytes; g_fm0 = jg_map_fenced_maps;
			jg_gl_ns = jg_draw_ns = jg_calls = jg_draws = jg_skipped = 0; g_swapNs = 0; g_statStart = t1; g_statSwaps = g_swaps; g_cpu0 = jg_thread_cpu_ns();
			g_rcpu0 = jg_rt_render_cpu_ns(); g_rbusy0 = jg_rt_render_busy_ns(); g_wsync0 = jg_rt_wait_sync_ns; g_wswap0 = jg_rt_wait_swap_ns; g_wfull0 = jg_rt_wait_full_ns;
			g_syncs0 = jg_rt_syncs; g_cmds0 = jg_rt_cmds; g_wfence0 = jg_rt_wait_fence_ns; g_fences0 = jg_rt_fences;
		}
		return;
	}
	EGLint e = p_eglGetError();
	if (g_swapCalls++ < 5) LOGE("eglSwapBuffers failed: %04x", e);
}
JNIEXPORT void JNICALL Java_jaggl_OpenGL_release(JNIEnv *env, jobject self) {
	rt_halt();
	if (g_dpy) p_eglMakeCurrent(g_dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
}

/* ---- jaclib memory natives ---- */
JNIEXPORT jlong JNICALL Java_jaclib_memory_DirectBufferHelper_getDirectBufferAddress(JNIEnv *env, jclass c, jobject bb) {
	return (jlong)(intptr_t)(*env)->GetDirectBufferAddress(env, bb);
}
JNIEXPORT void JNICALL Java_jaclib_memory_NativeBuffer_get(JNIEnv *env, jobject self, jlong addr, jbyteArray arr, jint arrOff, jint memOff, jint len) {
	(*env)->SetByteArrayRegion(env, arr, arrOff, len, (const jbyte *)(intptr_t)(addr + memOff));
}
JNIEXPORT void JNICALL Java_jaclib_memory_NativeBuffer_put(JNIEnv *env, jobject self, jlong addr, jbyteArray arr, jint arrOff, jint memOff, jint len) {
	(*env)->GetByteArrayRegion(env, arr, arrOff, len, (jbyte *)(intptr_t)(addr + memOff));
}
JNIEXPORT jint JNICALL Java_jaclib_memory_Stream_floatToRawIntBits(JNIEnv *env, jclass c, jfloat f) {
	union { float f; int32_t i; } u; u.f = f; return u.i;
}
JNIEXPORT jbyte JNICALL Java_jaclib_memory_Stream_getLSB(JNIEnv *env, jclass c, jint i) { return (jbyte)(i & 0xff); }

/* NativeHeap: a table of independently malloc'd buffers; `peer` (long field) holds the table. */
typedef struct { void **buf; int cap; } Heap;
static jfieldID heap_peer(JNIEnv *env, jobject self) {
	static jfieldID f;
	if (!f) f = (*env)->GetFieldID(env, (*env)->GetObjectClass(env, self), "peer", "J");
	return f;
}
static Heap *heap_of(JNIEnv *env, jobject self) { return (Heap *)(intptr_t)(*env)->GetLongField(env, self, heap_peer(env, self)); }

JNIEXPORT void JNICALL Java_jaclib_memory_heap_NativeHeap_allocateHeap(JNIEnv *env, jobject self, jint size) {
	Heap *h = calloc(1, sizeof(Heap));
	h->cap = 64; h->buf = calloc(h->cap, sizeof(void *));
	(*env)->SetLongField(env, self, heap_peer(env, self), (jlong)(intptr_t)h);
}
JNIEXPORT void JNICALL Java_jaclib_memory_heap_NativeHeap_deallocateHeap(JNIEnv *env, jobject self) {
	Heap *h = heap_of(env, self);
	if (!h) return;
	for (int i = 0; i < h->cap; i++) free(h->buf[i]);
	free(h->buf); free(h);
	(*env)->SetLongField(env, self, heap_peer(env, self), 0);
}
JNIEXPORT jint JNICALL Java_jaclib_memory_heap_NativeHeap_allocateBuffer(JNIEnv *env, jobject self, jint size, jboolean zero) {
	Heap *h = heap_of(env, self);
	if (!h) return -1;
	int id = -1;
	for (int i = 0; i < h->cap; i++) if (!h->buf[i]) { id = i; break; }
	if (id < 0) {
		id = h->cap; h->cap *= 2;
		h->buf = realloc(h->buf, h->cap * sizeof(void *));
		memset(h->buf + id, 0, (h->cap - id) * sizeof(void *));
	}
	void *m = NULL;
	if (posix_memalign(&m, 16, size > 0 ? size : 16) != 0) return -1;
	memset(m, 0, size > 0 ? size : 16);
	h->buf[id] = m;
	return id;
}
JNIEXPORT void JNICALL Java_jaclib_memory_heap_NativeHeap_deallocateBuffer(JNIEnv *env, jobject self, jint id) {
	Heap *h = heap_of(env, self);
	if (h && id >= 0 && id < h->cap) { free(h->buf[id]); h->buf[id] = NULL; }
}
JNIEXPORT jlong JNICALL Java_jaclib_memory_heap_NativeHeap_getBufferAddress(JNIEnv *env, jobject self, jint id) {
	Heap *h = heap_of(env, self);
	return (h && id >= 0 && id < h->cap) ? (jlong)(intptr_t)h->buf[id] : 0;
}
JNIEXPORT void JNICALL Java_jaclib_memory_heap_NativeHeap_copy(JNIEnv *env, jobject self, jlong dst, jlong src, jint n) {
	memmove((void *)(intptr_t)dst, (const void *)(intptr_t)src, n);
}
JNIEXPORT void JNICALL Java_jaclib_memory_heap_NativeHeap_put(JNIEnv *env, jobject self, jint id, jbyteArray arr, jint arrOff, jint memOff, jint len) {
	Heap *h = heap_of(env, self);
	if (h && id >= 0 && id < h->cap && h->buf[id]) (*env)->GetByteArrayRegion(env, arr, arrOff, len, (jbyte *)h->buf[id] + memOff);
}
JNIEXPORT void JNICALL Java_jaclib_memory_heap_NativeHeap_get(JNIEnv *env, jobject self, jint id, jbyteArray arr, jint arrOff, jint memOff, jint len) {
	Heap *h = heap_of(env, self);
	if (h && id >= 0 && id < h->cap && h->buf[id]) (*env)->SetByteArrayRegion(env, arr, arrOff, len, (const jbyte *)h->buf[id] + memOff);
}
