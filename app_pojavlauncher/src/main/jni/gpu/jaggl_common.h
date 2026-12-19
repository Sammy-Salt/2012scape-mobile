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

#define GLFN(NAME, RET, ARGS) \
	static RET (*volatile fn) ARGS; \
	if (!fn) fn = (RET (*) ARGS) jaggl_glsym(#NAME)

#endif
