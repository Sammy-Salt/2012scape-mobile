LOCAL_PATH := $(call my-dir)
HERE_PATH := $(LOCAL_PATH)

# include $(HERE_PATH)/crash_dump/libbase/Android.mk
# include $(HERE_PATH)/crash_dump/libbacktrace/Android.mk
# include $(HERE_PATH)/crash_dump/debuggerd/Android.mk


LOCAL_PATH := $(HERE_PATH)

include $(CLEAR_VARS)
LOCAL_MODULE := angle_gles2
LOCAL_SRC_FILES := tinywrapper/angle-gles/$(TARGET_ARCH_ABI)/libGLESv2_angle.so
include $(PREBUILT_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := tinywrapper
LOCAL_SHARED_LIBRARIES := angle_gles2
LOCAL_SRC_FILES := tinywrapper/main.c tinywrapper/string_utils.c
LOCAL_C_INCLUDES := $(LOCAL_PATH)/tinywrapper
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE     := xhook
        LOCAL_SRC_FILES  := xhook/xhook.c \
                    xhook/xh_core.c \
                    xhook/xh_elf.c \
                    xhook/xh_jni.c \
                    xhook/xh_log.c \
                    xhook/xh_util.c \
                    xhook/xh_version.c
        LOCAL_C_INCLUDES := $(LOCAL_PATH)/xhook
LOCAL_CFLAGS     := -Wall -Wextra -Werror -fvisibility=hidden
LOCAL_CONLYFLAGS := -std=c11
LOCAL_LDLIBS     := -llog
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
# Link GLESv2 for test
LOCAL_LDLIBS := -ldl -llog -landroid
# -lGLESv2
LOCAL_MODULE := pojavexec
# LOCAL_CFLAGS += -DDEBUG
# -DGLES_TEST
LOCAL_SRC_FILES := \
    bigcoreaffinity.c \
    egl_bridge.c \
    ctxbridges/gl_bridge.c \
    ctxbridges/egl_loader.c \
    ctxbridges/osmesa_loader.c \
    environ/environ.c \
    input_bridge_v3.c \
    jre_launcher.c \
    utils.c
include $(BUILD_SHARED_LIBRARY)

# gl4es built from upstream ptitSeb/gl4es (commit pinned in .github/workflows/android.yml and scripts/fetch-gl4es.sh),
# used only by the GPU drawing path (libjaggl.so loads libgl4es_gpu.so). The prebuilt libgl4es_114.so stays for everything else.
GL4ES_UP := $(LOCAL_PATH)/gl4es_up
ifneq ($(wildcard $(GL4ES_UP)/src/gl/gl4es.c),)
include $(CLEAR_VARS)
LOCAL_MODULE := gl4es_gpu
LOCAL_C_INCLUDES := $(GL4ES_UP)/include $(GL4ES_UP)/src
LOCAL_SRC_FILES := \
    gpu/gl4es_log.c \
    gl4es_up/src/gl/arbconverter.c \
    gl4es_up/src/gl/accum.c \
    gl4es_up/src/glx/utils.c \
    gl4es_up/src/glx/glx_stubs.c \
    gl4es_up/src/gl/arbgenerator.c \
    gl4es_up/src/gl/arbhelper.c \
    gl4es_up/src/gl/arbparser.c \
    gl4es_up/src/gl/array.c \
    gl4es_up/src/gl/blend.c \
    gl4es_up/src/gl/blit.c \
    gl4es_up/src/gl/buffers.c \
    gl4es_up/src/gl/build_info.c \
    gl4es_up/src/gl/debug.c \
    gl4es_up/src/gl/decompress.c \
    gl4es_up/src/gl/depth.c \
    gl4es_up/src/gl/directstate.c \
    gl4es_up/src/gl/drawing.c \
    gl4es_up/src/gl/enable.c \
    gl4es_up/src/gl/envvars.c \
    gl4es_up/src/gl/eval.c \
    gl4es_up/src/gl/face.c \
    gl4es_up/src/gl/fog.c \
    gl4es_up/src/gl/fpe.c \
    gl4es_up/src/gl/fpe_cache.c \
    gl4es_up/src/gl/fpe_shader.c \
    gl4es_up/src/gl/framebuffers.c \
    gl4es_up/src/gl/gl_lookup.c \
    gl4es_up/src/gl/getter.c \
    gl4es_up/src/gl/gl4es.c \
    gl4es_up/src/gl/glstate.c \
    gl4es_up/src/gl/hint.c \
    gl4es_up/src/gl/init.c \
    gl4es_up/src/gl/light.c \
    gl4es_up/src/gl/line.c \
    gl4es_up/src/gl/list.c \
    gl4es_up/src/gl/listdraw.c \
    gl4es_up/src/gl/listrl.c \
    gl4es_up/src/gl/loader.c \
    gl4es_up/src/gl/logs.c \
    gl4es_up/src/gl/matrix.c \
    gl4es_up/src/gl/matvec.c \
    gl4es_up/src/gl/oldprogram.c \
    gl4es_up/src/gl/pixel.c \
    gl4es_up/src/gl/planes.c \
    gl4es_up/src/gl/pointsprite.c \
    gl4es_up/src/gl/preproc.c \
    gl4es_up/src/gl/program.c \
    gl4es_up/src/gl/queries.c \
    gl4es_up/src/gl/raster.c \
    gl4es_up/src/gl/render.c \
    gl4es_up/src/gl/samplers.c \
    gl4es_up/src/gl/shader.c \
    gl4es_up/src/gl/shaderconv.c \
    gl4es_up/src/gl/shader_hacks.c \
    gl4es_up/src/gl/stack.c \
    gl4es_up/src/gl/stencil.c \
    gl4es_up/src/gl/string_utils.c \
    gl4es_up/src/gl/stubs.c \
    gl4es_up/src/gl/texenv.c \
    gl4es_up/src/gl/texgen.c \
    gl4es_up/src/gl/texture.c \
    gl4es_up/src/gl/texture_compressed.c \
    gl4es_up/src/gl/texture_params.c \
    gl4es_up/src/gl/texture_read.c \
    gl4es_up/src/gl/texture_3d.c \
    gl4es_up/src/gl/uniform.c \
    gl4es_up/src/gl/vertexattrib.c \
    gl4es_up/src/gl/wrap/gl4eswraps.c \
    gl4es_up/src/gl/wrap/gles.c \
    gl4es_up/src/gl/wrap/glstub.c \
    gl4es_up/src/gl/math/matheval.c \
    gl4es_up/src/glx/hardext.c \
    gl4es_up/src/glx/glx.c \
    gl4es_up/src/glx/lookup.c \
    gl4es_up/src/glx/gbm.c \
    gl4es_up/src/glx/streaming.c
LOCAL_CFLAGS += -std=gnu99 -O3 -DNDEBUG -fno-stack-protector -funwind-tables -fvisibility=hidden -include $(LOCAL_PATH)/gpu/gl4es_log.h
LOCAL_CFLAGS += -DANDROID -DNOX11 -DNO_GBM -DDEFAULT_ES=2
LOCAL_CFLAGS += -Wno-typedef-redefinition -Wno-dangling-else -Wno-implicit-function-declaration -Wno-int-conversion
LOCAL_LDLIBS := -llog -ldl -lm
include $(BUILD_SHARED_LIBRARY)
endif

include $(CLEAR_VARS)
LOCAL_MODULE := jaggl
# explicit optimisation: the CI builds assembleDebug, where ndk-build would otherwise compile this hot code with -O0
LOCAL_CFLAGS += -O3 -DNDEBUG -fno-stack-protector
LOCAL_LDLIBS := -ldl -llog -landroid
LOCAL_SRC_FILES := \
    gpu/jaggl_ctx.c \
    gpu/jaggl_rt.c \
    gpu/jaggl_proxy.c \
    gpu/jaggl_gen.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := istdio
LOCAL_SHARED_LIBRARIES := xhook
LOCAL_SRC_FILES := \
    stdio_is.c
LOCAL_C_INCLUDES := $(LOCAL_PATH)/xhook
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := pojavexec_awt
LOCAL_SRC_FILES := \
    awt_bridge.c
include $(BUILD_SHARED_LIBRARY)

# Helper to get current thread
# include $(CLEAR_VARS)
# LOCAL_MODULE := thread64helper
# LOCAL_SRC_FILES := thread_helper.cpp
# include $(BUILD_SHARED_LIBRARY)

# fake lib for linker
include $(CLEAR_VARS)
LOCAL_MODULE := awt_headless
include $(BUILD_SHARED_LIBRARY)

# libawt_xawt without X11, used to get Caciocavallo working
LOCAL_PATH := $(HERE_PATH)/awt_xawt
include $(CLEAR_VARS)
LOCAL_MODULE := awt_xawt
# LOCAL_CFLAGS += -DHEADLESS
LOCAL_EXPORT_C_INCLUDES := $(LOCAL_PATH)
LOCAL_SHARED_LIBRARIES := awt_headless
LOCAL_SRC_FILES := xawt_fake.c
include $(BUILD_SHARED_LIBRARY)

# delete fake libs after linked
$(info $(shell (rm $(HERE_PATH)/../jniLibs/*/libawt_headless.so)))

