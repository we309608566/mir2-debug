#include <jni.h>
#include <GLES2/gl2.h>
#include <algorithm>
#include <cmath>

namespace {
int g_width = 800;
int g_height = 600;
int g_view_x = 0;
int g_view_y = 0;
int g_view_w = 800;
int g_view_h = 600;

void fill(float x, float y, float w, float h, float r, float g, float b) {
    const int left = g_view_x + static_cast<int>(std::lround(x * g_view_w / 800.0f));
    const int right = g_view_x + static_cast<int>(std::lround((x + w) * g_view_w / 800.0f));
    const int bottom = g_view_y + g_view_h -
        static_cast<int>(std::lround((y + h) * g_view_h / 600.0f));
    const int top = g_view_y + g_view_h -
        static_cast<int>(std::lround(y * g_view_h / 600.0f));
    glEnable(GL_SCISSOR_TEST);
    glScissor(left, bottom, std::max(1, right - left), std::max(1, top - bottom));
    glClearColor(r, g, b, 1.0f);
    glClear(GL_COLOR_BUFFER_BIT);
}

void frame(float x, float y, float w, float h) {
    fill(x, y, w, 3, 0.72f, 0.56f, 0.30f);
    fill(x, y + h - 3, w, 3, 0.72f, 0.56f, 0.30f);
    fill(x, y, 3, h, 0.72f, 0.56f, 0.30f);
    fill(x + w - 3, y, 3, h, 0.72f, 0.56f, 0.30f);
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeInit(JNIEnv*, jobject, jint width, jint height) {
    g_width = std::max(1, static_cast<int>(width));
    g_height = std::max(1, static_cast<int>(height));
}

extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeResize(JNIEnv*, jobject, jint width, jint height) {
    g_width = std::max(1, static_cast<int>(width));
    g_height = std::max(1, static_cast<int>(height));
    const float scale = std::min(g_width / 800.0f, g_height / 600.0f);
    g_view_w = std::max(1, static_cast<int>(std::lround(800.0f * scale)));
    g_view_h = std::max(1, static_cast<int>(std::lround(600.0f * scale)));
    g_view_x = (g_width - g_view_w) / 2;
    g_view_y = (g_height - g_view_h) / 2;
    glViewport(0, 0, g_width, g_height);
}

extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeRender(JNIEnv*, jobject) {
    glDisable(GL_SCISSOR_TEST);
    glClearColor(0.025f, 0.018f, 0.015f, 1.0f);
    glClear(GL_COLOR_BUFFER_BIT);

    // Fixed 800x600 logical canvas: native-rendered login-scene layout scaffold.
    fill(0, 0, 800, 600, 0.105f, 0.070f, 0.047f);
    fill(8, 8, 784, 584, 0.20f, 0.13f, 0.075f);
    frame(8, 8, 784, 584);

    // Stone gate / columns, deliberately procedural until verified WIL frames are bound.
    fill(46, 40, 112, 520, 0.30f, 0.24f, 0.17f);
    fill(54, 48, 96, 504, 0.39f, 0.31f, 0.22f);
    frame(46, 40, 112, 520);
    fill(642, 40, 112, 520, 0.30f, 0.24f, 0.17f);
    fill(650, 48, 96, 504, 0.39f, 0.31f, 0.22f);
    frame(642, 40, 112, 520);

    // Login panel and input/button hit areas; later replaced by original indexed assets.
    fill(238, 176, 324, 250, 0.105f, 0.071f, 0.050f);
    fill(244, 182, 312, 238, 0.24f, 0.17f, 0.105f);
    frame(238, 176, 324, 250);
    fill(286, 244, 228, 38, 0.075f, 0.055f, 0.042f);
    frame(286, 244, 228, 38);
    fill(286, 300, 228, 38, 0.075f, 0.055f, 0.042f);
    frame(286, 300, 228, 38);
    fill(334, 354, 132, 42, 0.43f, 0.24f, 0.105f);
    frame(334, 354, 132, 42);

    glDisable(GL_SCISSOR_TEST);
}
