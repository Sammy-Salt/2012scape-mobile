#ifndef JAGGL_COMMON_H
#define JAGGL_COMMON_H
#include <jni.h>
#include <stdint.h>
#include <string.h>
#include <stdlib.h>

/* Resolve a GL function from libgl4es (once per call site, thread safe enough: pointer writes are atomic). */
void *jaggl_glsym(const char *name);
/* Returns a malloc'd copy of a GLSL source with identifiers that are reserved in GLSL ES renamed, or NULL if nothing changed. */
char *jaggl_fix_shader(const char *src);

/* GL state cache: return nonzero when the corresponding call must reach gl4es. */
int jaggl_cache_active_texture(int texture);
int jaggl_cache_bind_texture(int target, int texture);
int jaggl_cache_bind_buffer(int target, int buffer);
int jaggl_cache_use_program(int program);
int jaggl_cache_uniform(int location, int type, const uint32_t *values, int count);
int jaggl_cache_bind_framebuffer(int target, int framebuffer);
int jaggl_cache_bind_renderbuffer(int target, int renderbuffer);
void jaggl_cache_reset(void);
void jaggl_cache_invalidate_bindings(void);
void jaggl_cache_invalidate_uniforms(void);
extern unsigned long long jg_skipped;

#define GLFN(NAME, RET, ARGS) \
	static RET (*volatile fn) ARGS; \
	if (!fn) fn = (RET (*) ARGS) jaggl_glsym(#NAME)


/* Per-frame accounting of time spent inside GL calls (printed every 3 s by the swap hook in jaggl_ctx.c). */
#include <time.h>
extern unsigned long long jg_gl_ns, jg_draw_ns, jg_calls, jg_draws;
void jg_record_call(unsigned int id, const char *name, unsigned long long ns, int is_draw);
void jg_report_call_profile(void);
static inline unsigned long long jg_now(void) {
	struct timespec ts; clock_gettime(CLOCK_MONOTONIC, &ts);
	return (unsigned long long)ts.tv_sec * 1000000000ull + ts.tv_nsec;
}
#ifndef JG_ENABLE_GL_TIMING
#define JG_ENABLE_GL_TIMING 0
#endif
#if JG_ENABLE_GL_TIMING
#define JG_TICK_START unsigned long long t0 = jg_now()
#define JG_TICK_END(IS_DRAW) do { unsigned long long d_ = jg_now() - t0; jg_gl_ns += d_; jg_calls++; if (IS_DRAW) { jg_draw_ns += d_; jg_draws++; } jg_record_call(__COUNTER__, __func__, d_, (IS_DRAW)); } while (0)
#else
#define JG_TICK_START
#define JG_TICK_END(IS_DRAW) do { jg_calls++; if (IS_DRAW) jg_draws++; } while (0)
#endif

#endif
