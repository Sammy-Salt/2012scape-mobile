// Included into every gl4es source file of the GPU build: its printf() messages go to the game log, but only the first
// few hundred (a repeating shader error used to flood the log until the interesting lines were gone).
#ifndef GL4ES_LOG_H
#define GL4ES_LOG_H
#include <stdio.h>
int jaggl_limited_printf(const char *fmt, ...);
#define printf(...) jaggl_limited_printf(__VA_ARGS__)
#endif
