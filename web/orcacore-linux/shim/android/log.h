#pragma once
#include <cstdarg>
#include <cstdio>

enum android_LogPriority {
    ANDROID_LOG_UNKNOWN = 0,
    ANDROID_LOG_DEFAULT,
    ANDROID_LOG_VERBOSE,
    ANDROID_LOG_DEBUG,
    ANDROID_LOG_INFO,
    ANDROID_LOG_WARN,
    ANDROID_LOG_ERROR,
    ANDROID_LOG_FATAL,
    ANDROID_LOG_SILENT
};

static inline int __android_log_write(int prio, const char *tag, const char *text)
{
    const char *lvl = prio >= ANDROID_LOG_ERROR ? "E" : prio == ANDROID_LOG_WARN ? "W" : "I";
    std::fprintf(stderr, "[%s/%s] %s\n", lvl, tag ? tag : "orcacore", text ? text : "");
    return 0;
}

static inline int __android_log_print(int prio, const char *tag, const char *fmt, ...)
{
    const char *lvl = prio >= ANDROID_LOG_ERROR ? "E" : prio == ANDROID_LOG_WARN ? "W" : "I";
    std::fprintf(stderr, "[%s/%s] ", lvl, tag ? tag : "orcacore");
    va_list ap;
    va_start(ap, fmt);
    std::vfprintf(stderr, fmt, ap);
    va_end(ap);
    std::fputc('\n', stderr);
    return 0;
}
