#include <jni.h>
#include <GLES2/gl2.h>
#include <android/log.h>
#include <algorithm>

#define LOG_TAG "Mir2NativeEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace {
GLuint program = 0;
GLint positionLocation = -1;
GLint colorLocation = -1;
int viewportWidth = 1;
int viewportHeight = 1;

const char* vertexShaderSource =
    "attribute vec2 aPosition; void main(){ gl_Position=vec4(aPosition,0.0,1.0); }";
const char* fragmentShaderSource =
    "precision mediump float; uniform vec4 uColor; void main(){ gl_FragColor=uColor; }";

GLuint compileShader(GLenum type, const char* source) {
    GLuint shader = glCreateShader(type);
    glShaderSource(shader, 1, &source, nullptr);
    glCompileShader(shader);
    GLint ok = GL_FALSE;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char log[1024] = {};
        glGetShaderInfoLog(shader, sizeof(log), nullptr, log);
        LOGI("Shader compile failed: %s", log);
        glDeleteShader(shader);
        return 0;
    }
    return shader;
}

void drawRect(float left, float top, float right, float bottom,
              float red, float green, float blue, float alpha) {
    const GLfloat vertices[] = { left,top, right,top, left,bottom, right,bottom };
    glUseProgram(program);
    glEnableVertexAttribArray(static_cast<GLuint>(positionLocation));
    glVertexAttribPointer(static_cast<GLuint>(positionLocation), 2, GL_FLOAT, GL_FALSE, 0, vertices);
    glUniform4f(colorLocation, red, green, blue, alpha);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    glDisableVertexAttribArray(static_cast<GLuint>(positionLocation));
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSurfaceCreated(JNIEnv*, jclass) {
    GLuint vs = compileShader(GL_VERTEX_SHADER, vertexShaderSource);
    GLuint fs = compileShader(GL_FRAGMENT_SHADER, fragmentShaderSource);
    program = glCreateProgram();
    glAttachShader(program, vs);
    glAttachShader(program, fs);
    glBindAttribLocation(program, 0, "aPosition");
    glLinkProgram(program);
    glDeleteShader(vs);
    glDeleteShader(fs);
    positionLocation = glGetAttribLocation(program, "aPosition");
    colorLocation = glGetUniformLocation(program, "uColor");
    glDisable(GL_DEPTH_TEST);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    LOGI("MIR2 render core initialized: OpenGL ES 2.0");
}

extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSurfaceChanged(JNIEnv*, jclass, jint width, jint height) {
    viewportWidth = std::max(1, static_cast<int>(width));
    viewportHeight = std::max(1, static_cast<int>(height));
    glViewport(0, 0, viewportWidth, viewportHeight);
}

extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeRenderFrame(JNIEnv*, jclass) {
    glClearColor(0.055f, 0.075f, 0.065f, 1.0f);
    glClear(GL_COLOR_BUFFER_BIT);

    // Engine smoke scene only: a stable scene canvas and an actor anchor.
    // Real WIL/WIX actor pixels are the next integration step.
    drawRect(-0.72f, -0.68f, 0.72f, 0.68f, 0.12f, 0.16f, 0.13f, 1.0f);
    drawRect(-0.18f, -0.48f, 0.18f, 0.40f, 0.72f, 0.55f, 0.30f, 1.0f);
    drawRect(-0.28f, 0.02f, 0.28f, 0.40f, 0.82f, 0.69f, 0.48f, 1.0f);
}
