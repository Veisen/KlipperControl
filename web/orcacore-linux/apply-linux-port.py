#!/usr/bin/env python3
"""
Idempotently adapts /work/orcaslicer-src and /work/orcaslicer-android/mobile/core
so liborcacore.so compiles natively on Linux (x86_64 / arm64) without Android NDK.
"""
import os
import shutil
import sys

ORCA_SRC = sys.argv[1]
ANDROID_PORT = sys.argv[2]
HARNESS_DIR = sys.argv[3]


def patch_file(path, replacements):
    with open(path, "r", encoding="utf-8") as f:
        text = f.read()
    orig = text
    for old, new in replacements:
        if new in text:
            continue
        if old not in text:
            raise RuntimeError(f"Expected snippet not found in {path}:\n{old}")
        text = text.replace(old, new, 1)
    if text != orig:
        with open(path, "w", encoding="utf-8") as f:
            f.write(text)
        print(f"Patched: {path}")
    else:
        print(f"Already patched: {path}")


# 1. Root CMakeLists.txt
patch_file(
    os.path.join(ORCA_SRC, "CMakeLists.txt"),
    [
        (
            "if (ANDROID)\n    # Our dependency prefix.",
            "if (ANDROID OR ORCA_MOBILE_CORE)\n    # Our dependency prefix.",
        ),
        (
            '    add_compile_options("-Wno-error=#warnings")',
            '    if (ANDROID)\n        add_compile_options("-Wno-error=#warnings")\n    endif ()',
        ),
        (
            "if (NOT ANDROID)\nfind_package(OpenGL REQUIRED)\nendif ()",
            "if (NOT ANDROID AND NOT ORCA_MOBILE_CORE)\nfind_package(OpenGL REQUIRED)\nendif ()",
        ),
        (
            "if (NOT ANDROID)\nfind_package(glfw3 REQUIRED)\nendif ()",
            "if (NOT ANDROID AND NOT ORCA_MOBILE_CORE)\nfind_package(glfw3 REQUIRED)\nendif ()",
        ),
        (
            "if (NOT ANDROID)\n# Use bundled Python from deps instead of system Python",
            "if (NOT ANDROID AND NOT ORCA_MOBILE_CORE)\n# Use bundled Python from deps instead of system Python",
        ),
        (
            "if (ANDROID)\n    # CPython for Android",
            "if (ORCA_MOBILE_CORE AND NOT ANDROID)\n    find_package(Python3 REQUIRED COMPONENTS Interpreter Development.Embed)\nendif ()\n\nif (ANDROID)\n    # CPython for Android",
        ),
        (
            "    find_package(DBus REQUIRED)\n    include_directories(SYSTEM ${DBUS_INCLUDE_DIRS})",
            "    if (NOT ORCA_MOBILE_CORE)\n        find_package(DBus REQUIRED)\n        include_directories(SYSTEM ${DBUS_INCLUDE_DIRS})\n    endif ()",
        ),
        (
            "if (ANDROID AND ORCA_MOBILE_CORE)\n    add_subdirectory(",
            "if (ORCA_MOBILE_CORE)\n    add_subdirectory(",
        ),
        (
            'add_subdirectory("${CMAKE_CURRENT_SOURCE_DIR}/../mobile/core" "${CMAKE_BINARY_DIR}/mobile-core")',
            f'add_subdirectory("{os.path.join(ANDROID_PORT, "mobile", "core").replace(os.sep, "/")}" "${{CMAKE_BINARY_DIR}}/mobile-core")',
        ),
    ],
)

# 2. src/CMakeLists.txt
patch_file(
    os.path.join(ORCA_SRC, "src", "CMakeLists.txt"),
    [
        (
            "if (ANDROID)\n    # Android: libslic3r (+ libslic3r_gui when SLIC3R_GUI) only.",
            "if (ANDROID OR ORCA_MOBILE_CORE)\n    # Mobile/Web core: libslic3r (+ mobile/core) only.",
        ),
    ],
)

# 3. src/libslic3r/CMakeLists.txt (allow ORCA_DEPS_PREFIX on Linux too)
patch_file(
    os.path.join(ORCA_SRC, "src", "libslic3r", "CMakeLists.txt"),
    [
        (
            "if (ANDROID AND ORCA_DEPS_PREFIX)",
            "if (ORCA_DEPS_PREFIX)",
        ),
    ],
)

# 4. src/libvgcode/CMakeLists.txt & src/libvgcode/src/OpenGLUtils.cpp
patch_file(
    os.path.join(ORCA_SRC, "src", "libvgcode", "CMakeLists.txt"),
    [
        (
            "if (ANDROID)\n    # the application's single GLES loader",
            "if (ANDROID OR ORCA_MOBILE_CORE)\n    # the application's single GLES loader",
        ),
        (
            "if (ANDROID)\n    target_link_libraries(libvgcode PUBLIC glad)",
            "if (ANDROID OR ORCA_MOBILE_CORE)\n    target_link_libraries(libvgcode PUBLIC glad)",
        ),
    ],
)

patch_file(
    os.path.join(ORCA_SRC, "src", "libvgcode", "src", "OpenGLUtils.cpp"),
    [
        (
            "#ifdef __ANDROID__\n#include <EGL/egl.h>\n#endif",
            "#if defined(__ANDROID__) || defined(ORCA_MOBILE_CORE)\n#include <EGL/egl.h>\n#endif",
        ),
        (
            "#ifdef __ANDROID__\n    // Same loader as the application",
            "#if defined(__ANDROID__) || defined(ORCA_MOBILE_CORE)\n    // Same loader as the application",
        ),
        (
            "#endif // __ANDROID__",
            "#endif // __ANDROID__ || ORCA_MOBILE_CORE",
        ),
        (
            "#if defined(__ANDROID__)\n    // the loader is shared with the application",
            "#if defined(__ANDROID__) || defined(ORCA_MOBILE_CORE)\n    // the loader is shared with the application",
        ),
    ],
)

# 4a. src/libvgcode/src/ShadersES.hpp (match sampler2D precision between VS highp and FS)
patch_file(
    os.path.join(ORCA_SRC, "src", "libvgcode", "src", "ShadersES.hpp"),
    [
        (
            '"uniform lowp sampler2D position_tex;\\n"\n"uniform lowp sampler2D height_width_angle_tex;\\n"\n"const vec3 UP = vec3(0, 0, 1);\\n"',
            '"uniform sampler2D position_tex;\\n"\n"uniform sampler2D height_width_angle_tex;\\n"\n"const vec3 UP = vec3(0, 0, 1);\\n"',
        ),
    ],
)

# 4b. deps/CMakeLists.txt (skip DataChannel / GLFW / wxWidgets / python3 / wxInspector when ORCA_MOBILE_CORE)
patch_file(
    os.path.join(ORCA_SRC, "deps", "CMakeLists.txt"),
    [
        (
            "include(DataChannel/DataChannel.cmake)\nset(DATACHANNEL_PKG dep_DataChannel)",
            "set(DATACHANNEL_PKG \"\")\nif (NOT ORCA_MOBILE_CORE)\n    include(DataChannel/DataChannel.cmake)\n    set(DATACHANNEL_PKG dep_DataChannel)\nendif ()",
        ),
        (
            "if (NOT ANDROID)\ninclude(GLFW/GLFW.cmake)\nendif ()",
            "if (NOT ANDROID AND NOT ORCA_MOBILE_CORE)\ninclude(GLFW/GLFW.cmake)\nendif ()",
        ),
        (
            "if (NOT ANDROID)\ninclude(wxWidgets/wxWidgets.cmake)\nendif ()\nif (NOT FLATPAK AND NOT ANDROID)",
            "if (NOT ANDROID AND NOT ORCA_MOBILE_CORE)\ninclude(wxWidgets/wxWidgets.cmake)\nendif ()\nif (NOT FLATPAK AND NOT ANDROID AND NOT ORCA_MOBILE_CORE)",
        ),
        (
            "if (NOT ANDROID)\ninclude(python3/python3.cmake)\ninclude(wxInspector/wxInspector.cmake)\nendif ()\n\nset(GLFW_PKG dep_GLFW)\nset(HOSTONLY_PKGS dep_python3 dep_wxInspector dep_FFMPEG)\nif (ANDROID)\n    set(GLFW_PKG \"\")\n    set(HOSTONLY_PKGS dep_FFMPEG)\nendif ()",
            "if (NOT ANDROID AND NOT ORCA_MOBILE_CORE)\ninclude(python3/python3.cmake)\ninclude(wxInspector/wxInspector.cmake)\nendif ()\n\nset(GLFW_PKG dep_GLFW)\nset(HOSTONLY_PKGS dep_python3 dep_wxInspector dep_FFMPEG)\nif (ANDROID OR ORCA_MOBILE_CORE)\n    set(GLFW_PKG \"\")\n    set(HOSTONLY_PKGS \"\")\nendif ()",
        ),
    ],
)

# 5. Copy Linux HeadlessGl.cpp + android/log.h shim into mobile/core
core_dir = os.path.join(ANDROID_PORT, "mobile", "core")
shutil.copy2(
    os.path.join(HARNESS_DIR, "src", "HeadlessGl.cpp"),
    os.path.join(core_dir, "src", "HeadlessGl.cpp"),
)
shim_android_dir = os.path.join(core_dir, "shim-linux", "android")
os.makedirs(shim_android_dir, exist_ok=True)
shutil.copy2(
    os.path.join(HARNESS_DIR, "shim", "android", "log.h"),
    os.path.join(shim_android_dir, "log.h"),
)
shim_sys_dir = os.path.join(core_dir, "shim-linux", "sys")
os.makedirs(shim_sys_dir, exist_ok=True)
shutil.copy2(
    os.path.join(HARNESS_DIR, "shim", "sys", "system_properties.h"),
    os.path.join(shim_sys_dir, "system_properties.h"),
)
print("Copied HeadlessGl.cpp, shim-linux/android/log.h, and shim-linux/sys/system_properties.h")

# 6. mobile/core/CMakeLists.txt
patch_file(
    os.path.join(core_dir, "CMakeLists.txt"),
    [
        (
            "list(GET CMAKE_PREFIX_PATH 0 _deps_prefix)\nfile(GLOB _python_include \"${_deps_prefix}/libpython/include/python3*\")\ntarget_include_directories(orcacore SYSTEM PRIVATE \"${ORCA_SRC}/deps_src/pybind11/include\" ${_python_include})",
            """list(GET CMAKE_PREFIX_PATH 0 _deps_prefix)
if (ANDROID)
    file(GLOB _python_include "${_deps_prefix}/libpython/include/python3*")
else ()
    find_path(_orca_jni_inc NAMES jni.h PATHS "$ENV{JAVA_HOME}/include" /usr/lib/jvm/default-java/include /usr/include)
    find_path(_orca_jni_md_inc NAMES jni_md.h PATHS "${_orca_jni_inc}/linux" "$ENV{JAVA_HOME}/include/linux")
    target_include_directories(orcacore PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/shim-linux")
    target_include_directories(orcacore SYSTEM PRIVATE ${_orca_jni_inc} ${_orca_jni_md_inc})
    set(_python_include "${Python3_INCLUDE_DIRS}")
endif ()
target_include_directories(orcacore SYSTEM PRIVATE "${ORCA_SRC}/deps_src/pybind11/include" ${_python_include})""",
        ),
        (
            """target_link_libraries(orcacore PRIVATE "${_deps_prefix}/libpython/lib/libpython3.14.so")
find_package(OpenSSL REQUIRED)
target_link_libraries(orcacore PRIVATE OpenSSL::SSL OpenSSL::Crypto imguizmo imgui libslic3r libslic3r_cgal libvgcode glad cereal::cereal miniz md4c-html libcurl
                      EGL GLESv3 android log jnigraphics ${CMAKE_DL_LIBS})
target_compile_definitions(orcacore PRIVATE ORCA_MOBILE_CORE=1 PYBIND11_HAS_SUBINTERPRETER_SUPPORT=0)
add_dependencies(orcacore orcacore_extracted orcacore_git_hash)
# keep only the JNI entry points exported
target_link_options(orcacore PRIVATE "-Wl,--gc-sections" "-Wl,--exclude-libs,ALL" "-Wl,--error-limit=0")

# the plugin terminal's python executable (tools/python_launcher.c), installed by Android from lib/<abi>
add_executable(python3_exe tools/python_launcher.c)
set_target_properties(python3_exe PROPERTIES OUTPUT_NAME "libpython3_exe" SUFFIX ".so")
target_include_directories(python3_exe SYSTEM PRIVATE ${_python_include})
target_link_libraries(python3_exe PRIVATE "${_deps_prefix}/libpython/lib/libpython3.14.so")
target_link_options(python3_exe PRIVATE "LINKER:-rpath,$ORIGIN")
# the plugin system's package installer (tools/uv_shim.c): upstream's "uv pip install" run with the bundled pip
add_executable(uv_exe tools/uv_shim.c)
set_target_properties(uv_exe PROPERTIES OUTPUT_NAME "libuv_exe" SUFFIX ".so")""",
            """if (ANDROID)
    target_link_libraries(orcacore PRIVATE "${_deps_prefix}/libpython/lib/libpython3.14.so")
else ()
    target_link_libraries(orcacore PRIVATE Python3::Python)
endif ()
find_package(OpenSSL REQUIRED)
if (ANDROID)
    set(_orca_platform_libs EGL GLESv3 android log jnigraphics ${CMAKE_DL_LIBS})
else ()
    find_package(JPEG REQUIRED)
    set(_orca_platform_libs EGL GLESv2 JPEG::JPEG fontconfig ${CMAKE_DL_LIBS})
endif ()
target_link_libraries(orcacore PRIVATE OpenSSL::SSL OpenSSL::Crypto imguizmo imgui libslic3r libslic3r_cgal libvgcode glad cereal::cereal miniz md4c-html libcurl
                      ${_orca_platform_libs})
target_compile_definitions(orcacore PRIVATE ORCA_MOBILE_CORE=1 PYBIND11_HAS_SUBINTERPRETER_SUPPORT=0)
add_dependencies(orcacore orcacore_extracted orcacore_git_hash)
# keep only the JNI entry points exported
if (ANDROID)
    target_link_options(orcacore PRIVATE "-Wl,--gc-sections" "-Wl,--exclude-libs,ALL" "-Wl,--error-limit=0")
else ()
    target_link_options(orcacore PRIVATE "-Wl,--gc-sections" "-Wl,--exclude-libs,ALL")
endif ()

if (ANDROID)
# the plugin terminal's python executable (tools/python_launcher.c), installed by Android from lib/<abi>
add_executable(python3_exe tools/python_launcher.c)
set_target_properties(python3_exe PROPERTIES OUTPUT_NAME "libpython3_exe" SUFFIX ".so")
target_include_directories(python3_exe SYSTEM PRIVATE ${_python_include})
target_link_libraries(python3_exe PRIVATE "${_deps_prefix}/libpython/lib/libpython3.14.so")
target_link_options(python3_exe PRIVATE "LINKER:-rpath,$ORIGIN")
# the plugin system's package installer (tools/uv_shim.c): upstream's "uv pip install" run with the bundled pip
add_executable(uv_exe tools/uv_shim.c)
set_target_properties(uv_exe PROPERTIES OUTPUT_NAME "libuv_exe" SUFFIX ".so")
endif ()""",
        ),
    ],
)

# 7. mobile/core/src/Jni.cpp (keep stdout/stderr unpiped on Linux server)
patch_file(
    os.path.join(core_dir, "src", "Jni.cpp"),
    [
        (
            """extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *)
{
    g_vm = vm;
    setvbuf(stdout, nullptr, _IOLBF, 0);
    setvbuf(stderr, nullptr, _IONBF, 0);
    if (pipe(g_pipe) == 0) {
        dup2(g_pipe[1], 1); dup2(g_pipe[1], 2);
        pthread_t t; pthread_create(&t, nullptr, log_thread, nullptr); pthread_detach(t);
    }
    return JNI_VERSION_1_6;
}""",
            """extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *)
{
    g_vm = vm;
    setvbuf(stdout, nullptr, _IOLBF, 0);
    setvbuf(stderr, nullptr, _IONBF, 0);
#ifdef __ANDROID__
    if (pipe(g_pipe) == 0) {
        dup2(g_pipe[1], 1); dup2(g_pipe[1], 2);
        pthread_t t; pthread_create(&t, nullptr, log_thread, nullptr); pthread_detach(t);
    }
#endif
    return JNI_VERSION_1_6;
}""",
        ),
    ],
)

# 8. mobile/core/src/Core.cpp (Linux CA bundle)
patch_file(
    os.path.join(core_dir, "src", "Core.cpp"),
    [
        (
            """static void build_ca_bundle(const fs::path &out)
{
    for (const char *d : {"/apex/com.android.conscrypt/cacerts", "/system/etc/security/cacerts"}) {""",
            """static void build_ca_bundle(const fs::path &out)
{
#ifndef __ANDROID__
    for (const char *f : {"/etc/ssl/certs/ca-certificates.crt", "/etc/pki/tls/certs/ca-bundle.crt"}) {
        boost::system::error_code ec;
        if (fs::is_regular_file(f, ec)) {
            ::setenv("SSL_CERT_FILE", f, 1);
            return;
        }
    }
#endif
    for (const char *d : {"/apex/com.android.conscrypt/cacerts", "/system/etc/security/cacerts"}) {""",
        ),
    ],
)

# 9. mobile/core/src/TextGizmo.cpp (add /usr/share/fonts on Linux)
patch_file(
    os.path.join(core_dir, "src", "TextGizmo.cpp"),
    [
        (
            'std::vector<std::string> dirs{"/system/fonts", "/product/fonts", resources_dir() + "/fonts"};',
            'std::vector<std::string> dirs{"/system/fonts", "/product/fonts", "/usr/share/fonts", resources_dir() + "/fonts"};',
        ),
    ],
)

# 10. mobile/core/src/Thumbnails.cpp (Mesa surfaceless EGL fallback)
patch_file(
    os.path.join(core_dir, "src", "Thumbnails.cpp"),
    [
        (
            """#include <EGL/egl.h>
#include <EGL/eglext.h>""",
            """#include <EGL/egl.h>
#include <EGL/eglext.h>
#ifndef EGL_PLATFORM_SURFACELESS_MESA
#define EGL_PLATFORM_SURFACELESS_MESA 0x31DD
#endif""",
        ),
        (
            """        g_dpy = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        if (g_dpy == EGL_NO_DISPLAY || !eglInitialize(g_dpy, nullptr, nullptr)) { TLOG("no EGL display"); return false; }""",
            """        auto pfn_plat = reinterpret_cast<PFNEGLGETPLATFORMDISPLAYEXTPROC>(eglGetProcAddress("eglGetPlatformDisplayEXT"));
        if (pfn_plat) g_dpy = pfn_plat(EGL_PLATFORM_SURFACELESS_MESA, EGL_DEFAULT_DISPLAY, nullptr);
        if (g_dpy == EGL_NO_DISPLAY || !eglInitialize(g_dpy, nullptr, nullptr)) {
            g_dpy = eglGetDisplay(EGL_DEFAULT_DISPLAY);
            if (g_dpy == EGL_NO_DISPLAY || !eglInitialize(g_dpy, nullptr, nullptr)) { TLOG("no EGL display"); return false; }
        }""",
        ),
    ],
)

# 11. mobile/core/src/Host.cpp (OpenJDK AttachCurrentThread takes void**)
patch_file(
    os.path.join(core_dir, "src", "Host.cpp"),
    [
        (
            "        g_vm->AttachCurrentThread(&e, nullptr);",
            """#ifdef __ANDROID__
        g_vm->AttachCurrentThread(&e, nullptr);
#else
        g_vm->AttachCurrentThread(reinterpret_cast<void **>(&e), nullptr);
#endif""",
        ),
    ],
)
