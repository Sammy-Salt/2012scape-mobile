#ifndef JAGGL_RT_H
#define JAGGL_RT_H
#include <stdint.h>
#include <stddef.h>
#include <string.h>

#define JG_RAW_FLAG 0x40000000u      /* record holds raw pointers (sync calls) instead of copied data */

extern volatile int jg_rt_on;
extern uint64_t jg_rt_ret;
char *jg_rt_alloc(unsigned id, unsigned nwords, size_t blob, char **blob_out);
void jg_rt_sync(char *rec);
int jg_rt_start(void);
void jg_rt_stop(void);
void jg_rt_end_frame(void);
void jg_rt_frame_done(void);
void jg_rt_report_syncs(double frames);
void jg_rt_fallback(const char *why);                /* jaggl_ctx.c: stop the render thread for good, log why */
void *jaggl_real_glsym(const char *name);            /* raw gl4es function */
void *jg_proxy_lookup(const char *name);             /* generated */

extern int jg_bound_array, jg_bound_elem;
void jg_pixelstore(int pname, int param);
size_t jg_pixbytes(int w, int h, int d, int format, int type);   /* (size_t)-1 when unknown */

extern unsigned long long jg_rt_fences, jg_rt_wait_fence_ns;
int jg_rt_render_cpu_id(void);
extern unsigned long long jg_rt_wait_sync_ns, jg_rt_wait_swap_ns, jg_rt_wait_full_ns, jg_rt_syncs, jg_rt_cmds;
extern int (*jg_rt_special)(unsigned id, char *rec, uint64_t *ret);
extern void (*jg_rt_log)(const char *msg);
unsigned long long jg_thread_cpu_ns(void);
unsigned long long jg_rt_render_busy_ns(void);
unsigned long long jg_rt_render_cpu_ns(void);
/* async glMapBufferARB (see jaggl_rt.c) */
int jg_map_async(unsigned fnid, int target, int access, void **out);
void *jg_map_learn(int target, void *ptr, unsigned unmap_id);
void jg_map_bufdata(int target, int size);
void jg_map_subdata(int target, int off, int size, const void *data);
int jg_map_unmap(int target, unsigned subdata_id);
extern int jg_shadow_on;
extern unsigned long long jg_map_learn_nosize, jg_map_learn_big, jg_map_learn_ok, jg_map_big_max;
extern unsigned long long jg_map_shadow_maps, jg_map_shadow_bytes, jg_map_fenced_maps;
void jg_map_touch(int target, int drop_ptr);
void jg_map_clear(void);
#endif
