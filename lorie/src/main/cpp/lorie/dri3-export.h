#pragma once

// XDesk: the pure rules of DRI3 export (a pixmap handed to a client as a dma-buf), shared by every drawing
// mode (glamor today, EXA later) and free of X and Android headers so lorie/tests/dri3-export.c runs on the host.

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <stdlib.h>

#ifndef DRM_FORMAT_ARGB8888
#define DRM_FORMAT_ARGB8888 0x34325241u   // 'A' 'R' '2' '4'
#endif
#ifndef DRM_FORMAT_XRGB8888
#define DRM_FORMAT_XRGB8888 0x34325258u   // 'X' 'R' '2' '4'
#endif
#ifndef DRM_FORMAT_MOD_LINEAR
#define DRM_FORMAT_MOD_LINEAR 0ULL
#endif

/** Bytes per pixel of every exported format (both are 32 bit). */
#define LORIE_DRI3_EXPORT_BYTES_PER_PIXEL 4u

/** The DRM formats DRI3 advertises (get_formats): one per exportable depth. The single source of that list. */
static const uint32_t LORIE_DRI3_EXPORT_FORMATS[] = { DRM_FORMAT_ARGB8888, DRM_FORMAT_XRGB8888 };
#define LORIE_DRI3_EXPORT_NUM_FORMATS (sizeof(LORIE_DRI3_EXPORT_FORMATS) / sizeof(LORIE_DRI3_EXPORT_FORMATS[0]))

/**
 * The DRM format a pixmap of the given depth is exported as: ARGB8888 for depth 32, XRGB8888 for depth 24.
 * Any other depth (or a bpp that is not 32) can not be exported.
 */
static inline bool lorieDri3ExportFormat(uint8_t depth, uint8_t bpp, uint32_t *fourcc) {
    if (bpp != 32)
        return false;
    switch (depth) {
        case 32: *fourcc = DRM_FORMAT_ARGB8888; return true;
        case 24: *fourcc = DRM_FORMAT_XRGB8888; return true;
        default: return false;
    }
}

/**
 * The modifiers a drawable of the given depth can be exported with: LINEAR for depth 24 and 32, none otherwise.
 * Returns false (nothing to advertise) when the format does not match the depth's format, or on allocation
 * failure; on success the caller owns the malloc'd list.
 */
static inline bool lorieDri3ExportModifiers(uint8_t depth, uint32_t format, uint32_t *numModifiers, uint64_t **modifiers) {
    uint32_t expected;

    if (!lorieDri3ExportFormat(depth, 32, &expected) || expected != format)
        return false;
    // The DRI3 core frees what get_drawable_modifiers returns (dri3_get_supported_modifiers), so heap memory
    *modifiers = malloc(sizeof(**modifiers));
    if (!*modifiers)
        return false;
    (*modifiers)[0] = DRM_FORMAT_MOD_LINEAR;
    *numModifiers = 1;
    return true;
}

/**
 * Whether rows of the given stride in bytes can hold an image of the given width: a row must hold the width
 * and the stride must keep rows 4 byte aligned. The buffer's own height and stride, as the allocator described
 * them, are what the client is told; the file offset of a dma-buf is shared, so its size is never probed.
 */
static inline bool lorieDri3ExportStrideValid(uint32_t width, uint32_t height, uint32_t strideBytes) {
    return width > 0 && height > 0 && strideBytes % LORIE_DRI3_EXPORT_BYTES_PER_PIXEL == 0 &&
           strideBytes >= (uint64_t) width * LORIE_DRI3_EXPORT_BYTES_PER_PIXEL;
}

/**
 * The prefix of Android's native_handle_t (the NDK does not expose it): `data` holds numFds file descriptors
 * followed by numInts integers.
 */
struct lorie_native_handle {
    int version;    // sizeof(native_handle_t), 12
    int numFds;
    int numInts;
    int data[];
};
#define LORIE_NATIVE_HANDLE_VERSION 12

/**
 * The first file descriptor of a gralloc buffer's native handle, the buffer's dma-buf. Fails for a handle
 * of another layout or without file descriptors.
 */
static inline bool lorieNativeHandleDmaBufFd(const struct lorie_native_handle *handle, int *fd) {
    if (!handle || handle->version != LORIE_NATIVE_HANDLE_VERSION || handle->numFds < 1 || handle->numInts < 0 ||
        handle->data[0] < 0)
        return false;
    *fd = handle->data[0];
    return true;
}
