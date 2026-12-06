package com.dongyimanhuang.engine

import android.app.Activity
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Environment
import android.os.Build
import android.provider.Settings
import android.content.Intent
import android.net.Uri
import android.widget.FrameLayout
import android.widget.TextView
import android.view.Gravity
import android.graphics.Color
import android.util.Log
import android.view.View

class MainActivity : Activity() {
    private lateinit var surface: EngineSurface

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        surface = EngineSurface(this)
        val root = FrameLayout(this)
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        val status = TextView(this).apply {
            text = "MIR2 ANDROID ENGINE  |  GLES2  |  waiting for actor resource"
            setTextColor(Color.WHITE)
            textSize = 11f
            setPadding(12, 8, 12, 8)
            setBackgroundColor(0x66000000)
        }
        root.addView(status, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))
        setContentView(root)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                Log.w(TAG, "Unable to open all-files access settings", e)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::surface.isInitialized) {
            surface.onResume()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
                surface.queueEvent {
                    nativeSetResourceRoot(Environment.getExternalStorageDirectory().absolutePath + "/mir2")
                }
            }
        }
    }
    override fun onPause() { if (::surface.isInitialized) surface.onPause(); super.onPause() }

    private class EngineSurface(activity: Activity) : GLSurfaceView(activity) {
        init {
            setEGLContextClientVersion(2)
            preserveEGLContextOnPause = true
            setRenderer(NativeSceneRenderer())
            renderMode = RENDERMODE_CONTINUOUSLY
        }
    }

    private class NativeSceneRenderer : GLSurfaceView.Renderer {
        override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
            nativeSurfaceCreated()
        }
        override fun onSurfaceChanged(gl: javax.microedition.khronos.opengles.GL10?, width: Int, height: Int) {
            nativeSurfaceChanged(width, height)
        }
        override fun onDrawFrame(gl: javax.microedition.khronos.opengles.GL10?) {
            nativeRenderFrame()
        }
    }

    companion object {
        private const val TAG = "Mir2Engine"
        init { System.loadLibrary("mir2engine") }
        @JvmStatic private external fun nativeSetResourceRoot(path: String)
        @JvmStatic private external fun nativeSurfaceCreated()
        @JvmStatic private external fun nativeSurfaceChanged(width: Int, height: Int)
        @JvmStatic private external fun nativeRenderFrame()
    }
}
