// Headless EGL/GLESv3 offscreen rendering for Linux server (Mesa surfaceless / PBuffer) + libjpeg-turbo encoding.
// All glOffscreen* methods MUST be called on a single dedicated GL thread on the JVM side.
#ifndef __ANDROID__

#include <jni.h>
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <jpeglib.h>

#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <mutex>
#include <vector>

#include "Viewport.hpp"

extern "C" int gladLoaderLoadEGL(void *display);

#ifndef EGL_PLATFORM_SURFACELESS_MESA
#define EGL_PLATFORM_SURFACELESS_MESA 0x31DD
#endif

#ifndef EGL_OPENGL_ES3_BIT_KHR
#define EGL_OPENGL_ES3_BIT_KHR 0x0040
#endif

namespace {

std::mutex g_gl_mutex;
EGLDisplay g_dpy  = EGL_NO_DISPLAY;
EGLConfig  g_cfg  = nullptr;
EGLContext g_ctx  = EGL_NO_CONTEXT;
EGLSurface g_surf = EGL_NO_SURFACE;
int        g_w    = 0;
int        g_h    = 0;

std::vector<unsigned char> g_rgba;
std::vector<unsigned char> g_rgb;

EGLDisplay open_headless_display()
{
    // Prefer Mesa surfaceless platform when running in Docker without X11/Wayland
    auto pfn_get_platform = reinterpret_cast<PFNEGLGETPLATFORMDISPLAYEXTPROC>(
        eglGetProcAddress("eglGetPlatformDisplayEXT"));
    if (pfn_get_platform) {
        EGLDisplay dpy = pfn_get_platform(EGL_PLATFORM_SURFACELESS_MESA, EGL_DEFAULT_DISPLAY, nullptr);
        if (dpy != EGL_NO_DISPLAY && eglInitialize(dpy, nullptr, nullptr))
            return dpy;
    }
    EGLDisplay dpy = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (dpy != EGL_NO_DISPLAY && eglInitialize(dpy, nullptr, nullptr))
        return dpy;
    return EGL_NO_DISPLAY;
}

bool choose_pbuffer_config(EGLDisplay dpy, EGLConfig &out_cfg)
{
    const EGLint candidates[][17] = {
        {
            EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            EGL_DEPTH_SIZE, 24,
            EGL_STENCIL_SIZE, 8,
            EGL_NONE
        },
        {
            EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            EGL_DEPTH_SIZE, 24,
            EGL_NONE
        },
        {
            EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            EGL_DEPTH_SIZE, 16,
            EGL_NONE
        },
    };
    for (const auto &attrs : candidates) {
        EGLint n = 0;
        if (eglChooseConfig(dpy, attrs, &out_cfg, 1, &n) && n >= 1)
            return true;
    }
    return false;
}

bool create_pbuffer_surface(int w, int h)
{
    const EGLint pb[] = { EGL_WIDTH, w, EGL_HEIGHT, h, EGL_NONE };
    EGLSurface surf = eglCreatePbufferSurface(g_dpy, g_cfg, pb);
    if (surf == EGL_NO_SURFACE) {
        std::fprintf(stderr, "[E/orcacore-gl] eglCreatePbufferSurface(%dx%d) failed: 0x%x\n", w, h, eglGetError());
        return false;
    }
    if (!eglMakeCurrent(g_dpy, surf, surf, g_ctx)) {
        std::fprintf(stderr, "[E/orcacore-gl] eglMakeCurrent(%dx%d) failed: 0x%x\n", w, h, eglGetError());
        eglDestroySurface(g_dpy, surf);
        return false;
    }
    if (g_surf != EGL_NO_SURFACE) {
        eglDestroySurface(g_dpy, g_surf);
    }
    g_surf = surf;
    g_w    = w;
    g_h    = h;
    return true;
}

void destroy_egl_locked()
{
    if (g_dpy != EGL_NO_DISPLAY) {
        eglMakeCurrent(g_dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (g_surf != EGL_NO_SURFACE) {
            eglDestroySurface(g_dpy, g_surf);
            g_surf = EGL_NO_SURFACE;
        }
        if (g_ctx != EGL_NO_CONTEXT) {
            eglDestroyContext(g_dpy, g_ctx);
            g_ctx = EGL_NO_CONTEXT;
        }
        eglTerminate(g_dpy);
        g_dpy = EGL_NO_DISPLAY;
    }
    g_cfg = nullptr;
    g_w   = 0;
    g_h   = 0;
}

} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_org_orcaport_mobile_engine_Native_glOffscreenInit(JNIEnv *, jclass, jint width, jint height)
{
    std::lock_guard<std::mutex> lock(g_gl_mutex);
    const int w = std::clamp<int>(width, 64, 2560);
    const int h = std::clamp<int>(height, 64, 2560);

    destroy_egl_locked();

    g_dpy = open_headless_display();
    if (g_dpy == EGL_NO_DISPLAY) {
        std::fprintf(stderr, "[E/orcacore-gl] open_headless_display failed (0x%x)\n", eglGetError());
        return JNI_FALSE;
    }
    eglBindAPI(EGL_OPENGL_ES_API);
    if (!choose_pbuffer_config(g_dpy, g_cfg)) {
        std::fprintf(stderr, "[E/orcacore-gl] choose_pbuffer_config failed (0x%x)\n", eglGetError());
        destroy_egl_locked();
        return JNI_FALSE;
    }
    const EGLint ctx_attrs[] = { EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE };
    g_ctx = eglCreateContext(g_dpy, g_cfg, EGL_NO_CONTEXT, ctx_attrs);
    if (g_ctx == EGL_NO_CONTEXT) {
        std::fprintf(stderr, "[E/orcacore-gl] eglCreateContext failed (0x%x)\n", eglGetError());
        destroy_egl_locked();
        return JNI_FALSE;
    }
    if (!create_pbuffer_surface(w, h)) {
        destroy_egl_locked();
        return JNI_FALSE;
    }

    const char *vendor   = reinterpret_cast<const char *>(glGetString(GL_VENDOR));
    const char *renderer = reinterpret_cast<const char *>(glGetString(GL_RENDERER));
    const char *version  = reinterpret_cast<const char *>(glGetString(GL_VERSION));
    std::fprintf(stderr, "[I/orcacore-gl] Headless EGL ready %dx%d | %s | %s | %s\n",
                 w, h, vendor ? vendor : "?", renderer ? renderer : "?", version ? version : "?");

    // Initialize GLAD's EGL function table so libvgcode's gladLoaderLoadGLES2() can resolve eglGetProcAddress.
    const int glad_egl = gladLoaderLoadEGL(g_dpy);
    std::fprintf(stderr, "[I/orcacore-gl] gladLoaderLoadEGL -> %d\n", glad_egl);

    orca::Viewport::get().gl_created();
    orca::Viewport::get().resize(w, h);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_org_orcaport_mobile_engine_Native_glOffscreenResize(JNIEnv *, jclass, jint width, jint height)
{
    std::lock_guard<std::mutex> lock(g_gl_mutex);
    if (g_dpy == EGL_NO_DISPLAY || g_ctx == EGL_NO_CONTEXT)
        return JNI_FALSE;

    const int w = std::clamp<int>(width, 64, 2560);
    const int h = std::clamp<int>(height, 64, 2560);
    if (w != g_w || h != g_h) {
        if (!create_pbuffer_surface(w, h))
            return JNI_FALSE;
    } else {
        if (!eglMakeCurrent(g_dpy, g_surf, g_surf, g_ctx))
            return JNI_FALSE;
    }
    orca::Viewport::get().resize(w, h);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_org_orcaport_mobile_engine_Native_glOffscreenReadJpeg(JNIEnv *env, jclass, jint quality)
{
    std::lock_guard<std::mutex> lock(g_gl_mutex);
    if (g_dpy == EGL_NO_DISPLAY || g_ctx == EGL_NO_CONTEXT || g_surf == EGL_NO_SURFACE || g_w <= 0 || g_h <= 0)
        return nullptr;

    if (!eglMakeCurrent(g_dpy, g_surf, g_surf, g_ctx))
        return nullptr;

    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    glFinish();

    const size_t rgba_size = static_cast<size_t>(g_w) * static_cast<size_t>(g_h) * 4;
    if (g_rgba.size() < rgba_size) g_rgba.resize(rgba_size);
    glPixelStorei(GL_PACK_ALIGNMENT, 1);
    glReadPixels(0, 0, g_w, g_h, GL_RGBA, GL_UNSIGNED_BYTE, g_rgba.data());

    const size_t row_rgb = static_cast<size_t>(g_w) * 3;
    if (g_rgb.size() < row_rgb) g_rgb.resize(row_rgb);

    struct jpeg_compress_struct cinfo {};
    struct jpeg_error_mgr jerr {};
    unsigned char *out_buf = nullptr;
    unsigned long  out_len = 0;

    cinfo.err = jpeg_std_error(&jerr);
    jpeg_create_compress(&cinfo);
    jpeg_mem_dest(&cinfo, &out_buf, &out_len);

    cinfo.image_width      = static_cast<JDIMENSION>(g_w);
    cinfo.image_height     = static_cast<JDIMENSION>(g_h);
    cinfo.input_components = 3;
    cinfo.in_color_space   = JCS_RGB;

    jpeg_set_defaults(&cinfo);
    jpeg_set_quality(&cinfo, std::clamp<int>(quality, 30, 98), TRUE);
    jpeg_start_compress(&cinfo, TRUE);

    // Flip vertically: OpenGL reads bottom-up, JPEG writes top-down
    while (cinfo.next_scanline < cinfo.image_height) {
        const int src_y = g_h - 1 - static_cast<int>(cinfo.next_scanline);
        const unsigned char *src = g_rgba.data() + static_cast<size_t>(src_y) * static_cast<size_t>(g_w) * 4;
        for (int x = 0; x < g_w; ++x) {
            g_rgb[static_cast<size_t>(x) * 3 + 0] = src[static_cast<size_t>(x) * 4 + 0];
            g_rgb[static_cast<size_t>(x) * 3 + 1] = src[static_cast<size_t>(x) * 4 + 1];
            g_rgb[static_cast<size_t>(x) * 3 + 2] = src[static_cast<size_t>(x) * 4 + 2];
        }
        JSAMPROW row_ptr[1] = { g_rgb.data() };
        jpeg_write_scanlines(&cinfo, row_ptr, 1);
    }

    jpeg_finish_compress(&cinfo);
    jpeg_destroy_compress(&cinfo);

    jbyteArray arr = nullptr;
    if (out_buf && out_len > 0) {
        arr = env->NewByteArray(static_cast<jsize>(out_len));
        if (arr) {
            env->SetByteArrayRegion(arr, 0, static_cast<jsize>(out_len), reinterpret_cast<const jbyte *>(out_buf));
        }
    }
    if (out_buf) std::free(out_buf);
    return arr;
}

extern "C" JNIEXPORT void JNICALL
Java_org_orcaport_mobile_engine_Native_glOffscreenShutdown(JNIEnv *, jclass)
{
    std::lock_guard<std::mutex> lock(g_gl_mutex);
    destroy_egl_locked();
}

#endif // !__ANDROID__
