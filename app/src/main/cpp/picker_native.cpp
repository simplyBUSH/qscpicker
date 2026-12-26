#include <jni.h>
#include <android/bitmap.h>

#include <algorithm>
#include <cmath>
#include <cstdint>

static inline uint32_t rgba(uint8_t r, uint8_t g, uint8_t b, uint8_t a = 255) {
    return (uint32_t(a) << 24) | (uint32_t(b) << 16) | (uint32_t(g) << 8) | r;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_cpicker_NativePicker_renderLoupe(
    JNIEnv* env, jobject, jobject srcBmp, jobject outBmp, jint cx, jint cy, jint cells
) {
    AndroidBitmapInfo srcInfo{}, outInfo{};
    void *srcRaw = nullptr, *outRaw = nullptr;
    if (AndroidBitmap_getInfo(env, srcBmp, &srcInfo) != ANDROID_BITMAP_RESULT_SUCCESS ||
        AndroidBitmap_getInfo(env, outBmp, &outInfo) != ANDROID_BITMAP_RESULT_SUCCESS ||
        srcInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        outInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        AndroidBitmap_lockPixels(env, srcBmp, &srcRaw) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return static_cast<jint>(0xFF000000u);
    }
    if (AndroidBitmap_lockPixels(env, outBmp, &outRaw) != ANDROID_BITMAP_RESULT_SUCCESS) {
        AndroidBitmap_unlockPixels(env, srcBmp);
        return static_cast<jint>(0xFF000000u);
    }

    const int srcW = static_cast<int>(srcInfo.width);
    const int srcH = static_cast<int>(srcInfo.height);
    const int srcStride = static_cast<int>(srcInfo.stride / 4);
    const int outW = static_cast<int>(outInfo.width);
    const int outH = static_cast<int>(outInfo.height);
    const int outStride = static_cast<int>(outInfo.stride / 4);
    const auto* src = static_cast<const uint32_t*>(srcRaw);
    auto* out = static_cast<uint32_t*>(outRaw);

    auto sample = [&](int x, int y) -> uint32_t {
        if (x < 0 || x >= srcW || y < 0 || y >= srcH) return rgba(24, 24, 24);
        return src[y * srcStride + x];
    };

    const uint32_t centerPx = sample(std::clamp(cx, 0, srcW - 1), std::clamp(cy, 0, srcH - 1));
    const uint8_t cr = centerPx & 0xFF, cg = (centerPx >> 8) & 0xFF, cb = (centerPx >> 16) & 0xFF;
    const uint8_t sep = (0.299f * cr + 0.587f * cg + 0.114f * cb > 140.0f) ? 32 : 245;

    cells = std::max(3, cells | 1);
    const int half = cells / 2;
    const float radius = 0.5f * std::min(outW, outH);
    const float cellSize = (2.0f * radius) / cells;
    const float ringOuter = radius - 2.0f;
    const float ringInner = ringOuter - std::max(10.0f, radius * 0.095f);
    const float gridOuter = ringInner - 2.0f;

    for (int y = 0; y < outH; ++y) {
        uint32_t* row = out + y * outStride;
        const float dy = y + 0.5f - radius;
        for (int x = 0; x < outW; ++x) {
            const float dx = x + 0.5f - radius;
            const float dist = std::hypot(dx, dy);

            if (dist >= radius) {
                row[x] = 0;
            } else if (dist > ringOuter) {
                row[x] = rgba(sep, sep, sep, uint8_t(std::clamp(radius - dist, 0.0f, 1.0f) * 255.0f));
            } else if (dist > ringInner) {
                row[x] = rgba(cr, cg, cb);
            } else if (dist > gridOuter) {
                row[x] = rgba(sep, sep, sep);
            } else {
                const int gx = std::clamp(int(x / cellSize), 0, cells - 1);
                const int gy = std::clamp(int(y / cellSize), 0, cells - 1);
                const float lx = x - gx * cellSize, ly = y - gy * cellSize;

                if (gx == half && gy == half) {
                    const float edge = std::min({lx, cellSize - 1.0f - lx, ly, cellSize - 1.0f - ly});
                    if (edge < 2.0f) { row[x] = rgba(0, 0, 0); continue; }
                    if (edge < 4.0f) { row[x] = rgba(255, 255, 255); continue; }
                }

                uint32_t px = sample(cx + gx - half, cy + gy - half);
                if ((gx != half || gy != half) && (lx < 1.0f || ly < 1.0f)) {
                    uint8_t r = ((px & 0xFF) * 3 + 128) / 4;
                    uint8_t g = (((px >> 8) & 0xFF) * 3 + 128) / 4;
                    uint8_t b = (((px >> 16) & 0xFF) * 3 + 128) / 4;
                    px = rgba(r, g, b);
                }
                row[x] = px | 0xFF000000u;
            }
        }
    }

    AndroidBitmap_unlockPixels(env, outBmp);
    AndroidBitmap_unlockPixels(env, srcBmp);
    return static_cast<jint>(0xFF000000u | (uint32_t(cr) << 16) | (uint32_t(cg) << 8) | cb);
}
