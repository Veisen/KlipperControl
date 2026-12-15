#pragma once
#include <cstring>

#ifndef PROP_VALUE_MAX
#define PROP_VALUE_MAX 92
#endif

static inline int __system_property_get(const char *name, char *value)
{
    if (!value) return 0;
    if (name && std::strcmp(name, "ro.build.version.release") == 0) {
        std::strcpy(value, "Linux");
        return 5;
    }
    value[0] = '\0';
    return 0;
}
