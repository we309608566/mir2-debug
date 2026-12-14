package com.mir2.android

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.opengl.GLSurfaceView
import android.widget.FrameLayout
import android.widget.TextView
import android.graphics.Color
import android.view.Gravity
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class NativeGameRenderer : GLSurfaceView.Renderer {
    external fun nativeInit(width: Int, height: Int)
    external fun nativeResize(width: Int, height: Int)
    external fun nativeRender()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        nativeInit(800, 600)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        nativeResize(width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        nativeRender()
    }

    companion object {
        init {
            System.loadLibrary("mir2engine")
        }
    }
}

class NativeGameActivity : Activity() {
    private lateinit var surface: GLSurfaceView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(NativeGameRenderer())
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        val root = FrameLayout(this)
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        val label = TextView(this).apply {
            text = "东夷蛮荒  ·  原生 C++ 游戏画布"
            textSize = 12f
            setTextColor(Color.rgb(245, 210, 145))
            setShadowLayer(4f, 1f, 1f, Color.BLACK)
            setPadding(18, 12, 18, 12)
            gravity = Gravity.TOP or Gravity.START
        }
        root.addView(label, FrameLayout.LayoutParams(-1, -2, Gravity.TOP or Gravity.START))
        setContentView(root)
    }

    override fun onPause() {
        if (::surface.isInitialized) surface.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::surface.isInitialized) surface.onResume()
    }
}
