#define _GNU_SOURCE
// Render thread for the GPU path (setting "GL on its own thread"). Off unless the launcher passes -Ddarkan.glthread=true.
//
// The game thread keeps calling the same JNI wrappers. When the render thread is on, the GL function pointers the wrappers
// use are the generated proxies in jaggl_proxy.c: a proxy copies its arguments (and any array / string data they point at)
// into a command buffer and returns at once; this thread then runs the real gl4es call. Calls that return a value or fill
// in memory the game reads (glGen*, glGet*, glReadPixels, glMapBuffer ...) are "sync": the game thread waits until the
// render thread has run everything before them and the call itself, so the result is exactly what a direct call gives.
// The command stream is executed strictly in order, so GL sees the same calls in the same order as without this thread.
#include <pthread.h>
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include <time.h>
#include <sched.h>
#include "jaggl_common.h"
#include "jaggl_rt.h"

#define CHUNK_BYTES (128 * 1024)
#define MAX_CHUNKS 48                       // 6 MB of commands in flight at most; the game thread waits beyond that
#define SYNC_FLAG 0x80000000u

typedef struct Chunk { struct Chunk *next; size_t used, cap; int oversize; char data[]; } Chunk;

volatile int jg_rt_on;
uint64_t jg_rt_ret;
int (*jg_rt_special)(unsigned id, char *rec, uint64_t *ret);
void (*jg_rt_log)(const char *msg);
int jg_bound_array, jg_bound_elem;

static pthread_mutex_t m = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t cv_cons = PTHREAD_COND_INITIALIZER;    // the render thread waits here for work
static pthread_cond_t cv_prod = PTHREAD_COND_INITIALIZER;    // the game thread waits here (chunks, sync results, frames)
static Chunk *q_head, *q_tail, *free_list, *cur;
static int n_chunks;
static pthread_t thr;
static int thr_started;
static unsigned long long sync_seq, done_seq;
static unsigned long long frames_submitted, frames_done;
static int stop_flag, thr_exited;
static unsigned long long cmd_seq;                  /* records allocated (producer) */
static unsigned long long exec_cmds;        /* records executed (published per chunk) */

/* statistics (producer side counters are only touched by the game thread; the render thread ones by itself) */
unsigned long long jg_rt_fences, jg_rt_wait_fence_ns, jg_rt_wait_sync_ns, jg_rt_wait_swap_ns, jg_rt_wait_full_ns, jg_rt_syncs, jg_rt_cmds;
static volatile unsigned long long cons_busy_ns, cons_cpu_ns;
static volatile int cons_cpu_id;
int jg_rt_render_cpu_id(void) { return cons_cpu_id; }
static unsigned long long sync_by_id[512];

static inline unsigned long long now_ns(void) { return jg_now(); }
static unsigned long long cpu_ns(void) {
	struct timespec ts; clock_gettime(CLOCK_THREAD_CPUTIME_ID, &ts);
	return (unsigned long long)ts.tv_sec * 1000000000ull + ts.tv_nsec;
}
unsigned long long jg_thread_cpu_ns(void) { return cpu_ns(); }
unsigned long long jg_rt_render_busy_ns(void) { return cons_busy_ns; }
unsigned long long jg_rt_render_cpu_ns(void) { return cons_cpu_ns; }

extern void (*const jg_ex_table[])(char *, uint64_t *);
extern const char *const jg_fn_names[];
extern const unsigned jg_fn_count;

static Chunk *chunk_new(size_t cap, int oversize) {
	Chunk *c = malloc(sizeof(Chunk) + cap);
	if (!c) return NULL;
	c->next = NULL; c->used = 0; c->cap = cap; c->oversize = oversize;
	return c;
}

/* producer: hand the open chunk to the render thread */
static void submit_cur(void) {
	if (!cur || cur->used == 0) return;
	pthread_mutex_lock(&m);
	cur->next = NULL;
	if (q_tail) q_tail->next = cur; else q_head = cur;
	q_tail = cur;
	pthread_cond_signal(&cv_cons);
	pthread_mutex_unlock(&m);
	cur = NULL;
}

static Chunk *get_chunk(size_t need) {
	size_t cap = CHUNK_BYTES;
	int over = 0;
	if (need > cap) { cap = need; over = 1; }
	Chunk *c = NULL;
	unsigned long long t0 = 0; int waited = 0;
	pthread_mutex_lock(&m);
	for (;;) {
		if (!over && free_list) { c = free_list; free_list = c->next; break; }
		if (n_chunks < MAX_CHUNKS || over) { n_chunks++; pthread_mutex_unlock(&m); c = chunk_new(cap, over); pthread_mutex_lock(&m); break; }
		if (!waited) { waited = 1; t0 = now_ns(); }
		pthread_cond_wait(&cv_prod, &m);
	}
	pthread_mutex_unlock(&m);
	if (waited) jg_rt_wait_full_ns += now_ns() - t0;
	if (c) { c->used = 0; c->next = NULL; }
	return c;
}

/* Reserve a record: 8 byte header, nwords argument words, then blob bytes. Returns the record start. */
char *jg_rt_alloc(unsigned id, unsigned nwords, size_t blob, char **blob_out) {
	size_t total = 8 + (size_t)nwords * 8 + ((blob + 7) & ~(size_t)7);
	if (!cur || cur->used + total > cur->cap) {
		submit_cur();
		cur = get_chunk(total);
		if (!cur) abort();
	}
	char *rec = cur->data + cur->used;
	cur->used += total;
	((uint32_t *)rec)[0] = id;
	((uint32_t *)rec)[1] = (uint32_t)total;
	if (blob_out) *blob_out = rec + 8 + (size_t)nwords * 8;
	jg_rt_cmds++; cmd_seq++;
	return rec;
}

/* Run the record just allocated and wait for it (and everything before it). The result is in jg_rt_ret. */
void jg_rt_sync(char *rec) {
	((uint32_t *)rec)[0] |= SYNC_FLAG;
	unsigned id = ((uint32_t *)rec)[0] & ~(SYNC_FLAG | JG_RAW_FLAG);
	if (id < 512) sync_by_id[id]++;
	jg_rt_syncs++;
	submit_cur();
	unsigned long long t0 = now_ns();
	pthread_mutex_lock(&m);
	unsigned long long my = ++sync_seq;
	/* the record is already queued; wake the render thread and wait for its sequence number */
	while (done_seq < my) pthread_cond_wait(&cv_prod, &m);
	pthread_mutex_unlock(&m);
	jg_rt_wait_sync_ns += now_ns() - t0;
}

/* Records are marked in order; make sure the sync counter the render thread advances matches: it advances once per flagged record. */

static void run_chunk(Chunk *c) {
	size_t off = 0; unsigned long long n = 0;
	while (off < c->used) {
		n++;
		char *rec = c->data + off;
		uint32_t id = ((uint32_t *)rec)[0], size = ((uint32_t *)rec)[1];
		int sync = (id & SYNC_FLAG) != 0;
		id &= ~(SYNC_FLAG | JG_RAW_FLAG);
		uint64_t ret = 0;
		int stop = 0;
		if (id >= 0x7000) {
			if (jg_rt_special) stop = jg_rt_special(id, rec, &ret);
		} else if (id < jg_fn_count) {
			jg_ex_table[id](rec, &ret);
		}
		if (sync) {
			pthread_mutex_lock(&m);
			jg_rt_ret = ret;
			done_seq++;
			pthread_cond_broadcast(&cv_prod);
			pthread_mutex_unlock(&m);
		}
		__atomic_fetch_add(&exec_cmds, 1, __ATOMIC_RELEASE);
		if (stop) { stop_flag = 1; return; }
		off += size;
	}
	(void)n;
}

extern int jg_rt_pin_cpu;
static void *render_main(void *arg) {
	if (jg_rt_pin_cpu >= 0) { cpu_set_t set; CPU_ZERO(&set); CPU_SET(jg_rt_pin_cpu, &set); sched_setaffinity(0, sizeof set, &set); }
	if (jg_rt_special) jg_rt_special(0x7002, NULL, NULL);       // make the GL context current on this thread
	for (;;) {
		pthread_mutex_lock(&m);
		while (!q_head) pthread_cond_wait(&cv_cons, &m);
		Chunk *c = q_head;
		q_head = c->next;
		if (!q_head) q_tail = NULL;
		pthread_mutex_unlock(&m);
		unsigned long long t0 = now_ns();
		run_chunk(c);
		cons_busy_ns += now_ns() - t0;
		cons_cpu_ns = cpu_ns(); cons_cpu_id = sched_getcpu();
		pthread_mutex_lock(&m);
		if (c->oversize) { free(c); n_chunks--; } else { c->next = free_list; free_list = c; }
		pthread_cond_broadcast(&cv_prod);
		pthread_mutex_unlock(&m);
		if (stop_flag) { pthread_mutex_lock(&m); thr_exited = 1; pthread_cond_broadcast(&cv_prod); pthread_mutex_unlock(&m); return NULL; }
	}
}

/* Start the render thread. The caller (game thread) must already have released the GL context. Returns 1 when running. */
int jg_rt_start(void) {
	if (jg_rt_on) return 1;
	jg_map_clear(); cmd_seq = 0; exec_cmds = 0;
	stop_flag = 0; thr_exited = 0; sync_seq = done_seq = 0; frames_submitted = frames_done = 0;
	if (pthread_create(&thr, NULL, render_main, NULL) != 0) return 0;
	thr_started = 1;
	jg_rt_on = 1;
	return 1;
}

/* Run everything queued, make the render thread give the context back and end it. The caller makes the context current again. */
void jg_rt_stop(void) {
	if (!jg_rt_on) return;
	char *rec = jg_rt_alloc(0x7003, 0, 0, NULL);       // STOP: releases the context on the render thread
	(void)rec;
	submit_cur();
	/* never hang the game on a render thread that does not answer: wait up to 3 s, then abandon it */
	struct timespec dl; clock_gettime(CLOCK_REALTIME, &dl); dl.tv_sec += 3;
	pthread_mutex_lock(&m);
	while (!thr_exited) { if (pthread_cond_timedwait(&cv_prod, &m, &dl) != 0) break; }
	int exited = thr_exited;
	pthread_mutex_unlock(&m);
	if (exited) pthread_join(thr, NULL); else { pthread_detach(thr); if (jg_rt_log) jg_rt_log("render thread did not stop within 3 s; abandoned"); }
	thr_started = 0;
	jg_rt_on = 0;
	pthread_mutex_lock(&m);
	while (q_head) { Chunk *c = q_head; q_head = c->next; free(c); n_chunks--; }
	q_tail = NULL;
	pthread_mutex_unlock(&m);
	cur = NULL;
}

/* Called by the render thread's SWAP record when the frame has been presented. */
void jg_rt_frame_done(void) {
	pthread_mutex_lock(&m);
	frames_done++;
	pthread_cond_broadcast(&cv_prod);
	pthread_mutex_unlock(&m);
}

/* Game thread, at the end of its frame: queue the swap and wait until the frame BEFORE this one has been presented
 * (so the game thread runs at most one frame ahead of the screen). */
void jg_rt_end_frame(void) {
	char *rec = jg_rt_alloc(0x7001, 0, 0, NULL);
	(void)rec;
	submit_cur();
	unsigned long long t0 = now_ns();
	pthread_mutex_lock(&m);
	unsigned long long want = ++frames_submitted;
	while (frames_done + 1 < want) pthread_cond_wait(&cv_prod, &m);
	pthread_mutex_unlock(&m);
	jg_rt_wait_swap_ns += now_ns() - t0;
}

/* the 3 s report: which calls forced the game thread to wait */
void jg_rt_report_syncs(double frames) {
	unsigned best[3] = { 512, 512, 512 };
	for (int k = 0; k < 3; k++) {
		for (unsigned i = 0; i < 512; i++) {
			if (!sync_by_id[i]) continue;
			int used = 0; for (int j = 0; j < k; j++) if (best[j] == i) used = 1;
			if (used) continue;
			if (best[k] == 512 || sync_by_id[i] > sync_by_id[best[k]]) best[k] = i;
		}
	}
	char buf[256]; int n = 0; buf[0] = 0;
	for (int k = 0; k < 3; k++) {
		if (best[k] == 512) break;
		const char *nm = best[k] < jg_fn_count ? jg_fn_names[best[k]] : "?";
		n += snprintf(buf + n, sizeof buf - n, "%s%s x%.1f", k ? ", " : "", nm, sync_by_id[best[k]] / frames);
	}
	if (n && jg_rt_log) jg_rt_log(buf);
	memset(sync_by_id, 0, sizeof sync_by_id);
}

/* ---- unpack state, to size texture uploads ---- */
static int ps_align = 4, ps_rowlen, ps_skip_rows, ps_skip_pix, ps_img_height, ps_skip_img;
void jg_pixelstore(int pname, int param) {
	switch (pname) {
	case 0x0CF5: ps_align = param; break;
	case 0x0CF2: ps_rowlen = param; break;
	case 0x0CF3: ps_skip_rows = param; break;
	case 0x0CF4: ps_skip_pix = param; break;
	case 0x806E: ps_img_height = param; break;
	case 0x806D: ps_skip_img = param; break;
	default: break;
	}
}

/* Bytes GL reads for an upload of w*h*d pixels, or (size_t)-1 when this bridge is not sure (the call then runs as a sync call). */
size_t jg_pixbytes(int w, int h, int d, int format, int type) {
	if (ps_rowlen || ps_skip_rows || ps_skip_pix || ps_img_height || ps_skip_img) return (size_t)-1;
	if (w < 0 || h < 0 || d < 0 || (ps_align != 1 && ps_align != 2 && ps_align != 4 && ps_align != 8)) return (size_t)-1;
	int comps;
	switch (format) {
	case 0x1903: case 0x1906: case 0x1909: case 0x1902: comps = 1; break;       // RED ALPHA LUMINANCE DEPTH
	case 0x190A: comps = 2; break;                                              // LUMINANCE_ALPHA
	case 0x1907: case 0x80E0: comps = 3; break;                                 // RGB BGR
	case 0x1908: case 0x80E1: comps = 4; break;                                 // RGBA BGRA
	default: return (size_t)-1;
	}
	size_t bpp;
	switch (type) {
	case 0x1401: case 0x1400: bpp = (size_t)comps; break;                       // (UNSIGNED_)BYTE
	case 0x1403: case 0x1402: bpp = (size_t)comps * 2; break;                   // (UNSIGNED_)SHORT
	case 0x1405: case 0x1404: case 0x1406: bpp = (size_t)comps * 4; break;      // (UNSIGNED_)INT, FLOAT
	case 0x8363: case 0x8033: case 0x8034: case 0x8364: case 0x8365: case 0x8366: bpp = 2; break;   // packed 16 bit
	case 0x8035: case 0x8036: case 0x8367: case 0x8368: bpp = 4; break;   // packed 32 bit
	default: return (size_t)-1;
	}
	if (!bpp) return (size_t)-1;
	size_t row = (size_t)w * bpp;
	row = (row + ps_align - 1) / ps_align * ps_align;
	return row * (size_t)h * (size_t)d;
}

/* ---- async glMapBufferARB ----
 * gl4es emulates mapping: glMapBuffer hands out the buffer's own malloc'd copy (buff->data) and glUnmapBuffer uploads all of it.
 * So the pointer never changes until the buffer is re-specified or deleted. The first map of a buffer is a normal sync call and
 * we remember the pointer; later maps only QUEUE the real map call (so gl4es' "mapped" flag is right when the queued unmap runs)
 * and return the remembered pointer at once. The one hazard is the game writing into that memory while an earlier queued
 * unmap/BufferData/BufferSubData of the same buffer has not run yet: each buffer remembers the sequence number of its last such
 * call, and a map waits until the render thread has executed past it (normally long done: it was last frame). */
typedef struct { int id; void *ptr; unsigned long long pending; void *shadow; size_t size; } MapEnt;
#define MAP_SLOTS 65536     /* direct-mapped by buffer id; ids past the table size used to evict each other (log 123831: sizes lost, shadows rebuilt) */
static int used_slots[MAP_SLOTS]; static int n_used;
static MapEnt mapt[MAP_SLOTS];
/* ---- shadow buffers (setting "Buffer writes without waiting", -Ddarkan.shadowmap=true) ----
 * With a shadow the game thread never touches gl4es' memory: the first map of a buffer copies its contents into a private
 * malloc'd shadow, every map returns the shadow at once (no fence, no queued map call), and glUnmapBufferARB queues one
 * glBufferSubData(whole buffer) whose data is copied from the shadow into the command stream. glBufferSubData on a shadowed
 * buffer is applied to the shadow too; glBufferData drops it. Buffers over SHADOW_MAX bytes keep the fenced path. */
int jg_shadow_on;
#define SHADOW_MAX (4u << 20)
unsigned long long jg_map_shadow_maps, jg_map_shadow_bytes, jg_map_fenced_maps;
unsigned long long jg_map_learn_nosize, jg_map_learn_big, jg_map_learn_ok, jg_map_big_max;
static void *retired[64]; static int n_retired;
static void retire(void *p) {            /* freed late: the game could in theory still hold a pointer from a map just before a delete */
	if (!p) return;
	if (n_retired == 64) { free(retired[0]); memmove(retired, retired + 1, 63 * sizeof retired[0]); n_retired--; }
	retired[n_retired++] = p;
}

static int bound_for(int target) { return target == 0x8892 ? jg_bound_array : target == 0x8893 ? jg_bound_elem : 0; }
static MapEnt *map_ent(int id, int create) {
	MapEnt *e = &mapt[(unsigned)id & (MAP_SLOTS - 1)];
	if (e->id == id) return e;
	if (!create) return NULL;
	retire(e->shadow);
	if (!e->id) used_slots[n_used++] = (int)((unsigned)id & (MAP_SLOTS - 1));
	e->id = id; e->ptr = NULL; e->pending = 0; e->shadow = NULL; e->size = 0;
	return e;
}
/* forget pointers and shadows (buffers were deleted / thread restarted) but keep the remembered buffer sizes */
void jg_map_clear(void) {
	for (int k = 0; k < n_used; k++) { MapEnt *m = &mapt[used_slots[k]]; retire(m->shadow); m->shadow = NULL; m->ptr = NULL; m->pending = 0; }
}
void jg_map_touch(int target, int drop_ptr) {
	if (!jg_rt_on) return;
	int id = bound_for(target);
	if (!id) return;
	MapEnt *e = map_ent(id, 0);
	if (!e) return;
	e->pending = cmd_seq;
	if (drop_ptr) e->ptr = NULL;
}
/* glBufferData(target, size, data): remember the size, drop pointer and shadow */
void jg_map_bufdata(int target, int size) {
	int id = bound_for(target);
	if (!id) return;
	MapEnt *e = map_ent(id, 1);
	retire(e->shadow); e->shadow = NULL; e->ptr = NULL;
	e->size = size > 0 ? (size_t)size : 0;
	e->pending = jg_rt_on ? cmd_seq : 0;
}
/* glBufferSubData(target, off, size, data): keep a shadow in step with it */
void jg_map_subdata(int target, int off, int size, const void *data) {
	if (!jg_rt_on) return;
	int id = bound_for(target);
	if (!id) return;
	MapEnt *e = map_ent(id, 0);
	if (!e) return;
	if (e->shadow) {
		if (data && off >= 0 && size > 0 && (size_t)off + (size_t)size <= e->size) memcpy((char *)e->shadow + off, data, (size_t)size);
		else { retire(e->shadow); e->shadow = NULL; e->ptr = NULL; }   /* unusual call: fall back to a fresh sync map */
	}
	e->pending = cmd_seq;
}
/* after the first (sync) map: build the shadow, give the real mapping back, and return the pointer the game should use */
void *jg_map_learn(int target, void *ptr, unsigned unmap_id) {
	int id = bound_for(target);
	if (!id || !ptr) return ptr;
	MapEnt *e = map_ent(id, 1);
	if (!e->size) jg_map_learn_nosize++;
	else if (e->size > SHADOW_MAX) { jg_map_learn_big++; if (e->size > jg_map_big_max) jg_map_big_max = e->size; }
	if (jg_shadow_on && e->size > 0 && e->size <= SHADOW_MAX) {
		jg_map_learn_ok++;
		void *sh = malloc(e->size);
		if (sh) {
			memcpy(sh, ptr, e->size);          /* the render thread is idle here: the sync map just finished */
			e->shadow = sh; e->ptr = NULL; e->pending = 0;
			char *rec = jg_rt_alloc(unmap_id, 1, 0, NULL); uint64_t *w = (uint64_t *)(rec + 8);
			w[0] = 0; memcpy(&w[0], &target, sizeof target);       /* real unmap: gl4es' mapped flag must not stay set */
			return sh;
		}
	}
	e->ptr = ptr; e->pending = 0;
	return ptr;
}
/* glUnmapBufferARB on a shadowed buffer: queue a whole-buffer glBufferSubData from the shadow. Returns 1 if handled. */
int jg_map_unmap(int target, unsigned subdata_id) {
	if (!jg_rt_on) return 0;
	int id = bound_for(target);
	if (!id) return 0;
	MapEnt *e = map_ent(id, 0);
	if (!e || !e->shadow) return 0;
	char *blob; char *rec = jg_rt_alloc(subdata_id, 4, e->size, &blob); uint64_t *w = (uint64_t *)(rec + 8);
	int32_t off = 0, sz = (int32_t)e->size;
	w[0] = 0; memcpy(&w[0], &target, sizeof target);
	w[1] = 0; memcpy(&w[1], &off, sizeof off);
	w[2] = 0; memcpy(&w[2], &sz, sizeof sz);
	memcpy(blob, e->shadow, e->size);
	w[3] = (uint64_t)(blob - rec);
	jg_map_shadow_bytes += e->size;
	return 1;
}
int jg_map_async(unsigned fnid, int target, int access, void **out) {
	int id = bound_for(target);
	if (!id) return 0;
	MapEnt *e = map_ent(id, 0);
	if (e && e->shadow) { *out = e->shadow; jg_map_shadow_maps++; return 1; }
	if (!e || !e->ptr) return 0;
	jg_map_fenced_maps++;
	if (e->pending > __atomic_load_n(&exec_cmds, __ATOMIC_ACQUIRE)) {
		submit_cur();
		unsigned long long t0 = now_ns();
		unsigned spins = 0;
		while (e->pending > __atomic_load_n(&exec_cmds, __ATOMIC_ACQUIRE)) {
			if (++spins < 200) sched_yield(); else { struct timespec ts = { 0, 100000 }; nanosleep(&ts, NULL); }
		}
		jg_rt_wait_fence_ns += now_ns() - t0;
		jg_rt_fences++;
	}
	char *rec = jg_rt_alloc(fnid, 2, 0, NULL);
	uint64_t *w = (uint64_t *)(rec + 8);
	int32_t a = target, b = access;
	w[0] = 0; memcpy(&w[0], &a, 4); w[1] = 0; memcpy(&w[1], &b, 4);
	*out = e->ptr;
	return 1;
}
