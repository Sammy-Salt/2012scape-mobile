#include <stdarg.h>
#include <stdio.h>
#include <string.h>

#define LIMIT 400
static int g_count;

int jaggl_limited_printf(const char *fmt, ...) {
	int n = __sync_fetch_and_add(&g_count, 1);
	if (n > LIMIT) return 0;
	va_list ap;
	va_start(ap, fmt);
	int r;
	if (n == LIMIT) {
		fputs("[gl4es] further messages suppressed\n", stdout);
		r = 0;
	} else {
		r = vfprintf(stdout, fmt, ap);
	}
	va_end(ap);
	fflush(stdout);
	return r;
}
