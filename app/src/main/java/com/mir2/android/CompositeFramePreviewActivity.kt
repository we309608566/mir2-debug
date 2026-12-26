package com.mir2.android

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.opengl.GLSurfaceView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import android.widget.Toast
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Composite scene preview: reuses the native OpenGL scene canvas and its
 * map-tile/object painter queue. The 24-item batch is 8 directions ×
 * stand/walk/run animation states, not 24 fabricated WIL frame numbers.
 */
class CompositeFramePreviewActivity : Activity() {
    private lateinit var surface: GLSurfaceView
    private lateinit var renderer: NativeGameRenderer
    private lateinit var info: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var group = 0
    private var speedLevel = 1
    private var playing = true
    private var mapReady = false
    private val assetRoot by lazy {
        intent.getStringExtra("asset_root") ?: "/storage/emulated/0/mir2"
    }
    private val intervalMs get() = (720L / speedLevel).coerceAtLeast(90L)
    private val advance = object : Runnable {
        override fun run() {
            if (!playing || isFinishing) return
            selectGroup((group + 1) % 24)
            handler.postDelayed(this, intervalMs)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE

        renderer = NativeGameRenderer(assetRoot, { loaded ->
            runOnUiThread {
                mapReady = loaded
                info.text = if (loaded) "场景地图已载入 · 24 组组合动画待播放"
                else "地图载入失败：请检查 mir2/Map 与 Data 地图素材"
                if (loaded) {
                    surface.queueEvent {
                        renderer.nativeEnterWorld()
                        applyGroupOnGlThread()
                    }
                    if (playing) handler.postDelayed(advance, intervalMs)
                }
            }
        }, compositePreviewMode = true)
        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            preserveEGLContextOnPause = false
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(18, 14, 11)) }
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(12, 8, 12, 8)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.argb(220, 30, 21, 15))
                setStroke(2, Color.rgb(151, 111, 61))
                cornerRadius = 10f
            }
        }
        info = TextView(this).apply {
            text = "正在读取地图并构建组合场景…"
            textSize = 12f
            setTextColor(Color.rgb(255, 218, 150))
            gravity = Gravity.CENTER
            typeface = Typeface.create("serif", Typeface.BOLD)
        }
        panel.addView(info, LinearLayout.LayoutParams(-1, 36))
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        controls.addView(actionButton("上一组") { stopAndSelect((group + 23) % 24) }, weighted())
        controls.addView(actionButton(if (playing) "暂停" else "播放") {
            playing = !playing
            if (playing) handler.post(advance) else handler.removeCallbacks(advance)
            updateInfo()
            (it as Button).text = if (playing) "暂停" else "播放"
        }, weighted())
        controls.addView(actionButton("下一组") { stopAndSelect((group + 1) % 24) }, weighted())
        controls.addView(actionButton("加速 ×$speedLevel") {
            speedLevel = if (speedLevel >= 4) 1 else speedLevel + 1
            (it as Button).text = "加速 ×$speedLevel"
            handler.removeCallbacks(advance)
            if (playing) handler.postDelayed(advance, intervalMs)
            updateInfo()
        }, weighted())
        controls.addView(actionButton("返回") { finish() }, weighted())
        panel.addView(controls, LinearLayout.LayoutParams(-1, 48))
        val params = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        params.setMargins(12, 0, 12, 12)
        root.addView(panel, params)
        setContentView(root)
    }

    private fun weighted() = LinearLayout.LayoutParams(0, 44, 1f).apply { setMargins(3, 0, 3, 0) }
    private fun actionButton(caption: String, action: (View) -> Unit) = Button(this).apply {
        text = caption
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.rgb(255, 224, 165))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.rgb(75, 47, 27))
            setStroke(1, Color.rgb(176, 132, 73))
            cornerRadius = 6f
        }
        setOnClickListener(action)
    }

    private fun stopAndSelect(index: Int) {
        handler.removeCallbacks(advance)
        selectGroup(index)
        if (playing) handler.postDelayed(advance, intervalMs)
    }

    private fun selectGroup(index: Int) {
        group = index.coerceIn(0, 23)
        if (::surface.isInitialized && mapReady) surface.queueEvent { applyGroupOnGlThread() }
        updateInfo()
    }

    private fun applyGroupOnGlThread() {
        val direction = group / 3
        val action = group % 3 // 0 stand, 1 walk, 2 run
        val angle = direction * (Math.PI / 4.0)
        val magnitude = if (action == 0) 0f else 1f
        val x = (cos(angle) * magnitude).toFloat()
        val y = (sin(angle) * magnitude).toFloat()
        renderer.nativeSetMovement(x, y, action == 2)
    }

    private fun updateInfo() {
        if (!::info.isInitialized) return
        val directionNames = listOf("上", "右上", "右", "右下", "下", "左下", "左", "左上")
        val actionNames = listOf("站立", "行走", "跑步")
        info.text = "组合组 ${group + 1}/24  ·  ${directionNames[group / 3]}向${actionNames[group % 3]}  ·  ${if (playing) "自动播放" else "已暂停"}  ·  ${speedLevel}×"
    }

    override fun onResume() {
        super.onResume()
        if (::surface.isInitialized) surface.onResume()
        if (playing && mapReady) handler.postDelayed(advance, intervalMs)
    }

    override fun onPause() {
        handler.removeCallbacks(advance)
        if (::surface.isInitialized) {
            surface.queueEvent { renderer.nativeSetMovement(0f, 0f, false) }
            surface.onPause()
        }
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::surface.isInitialized) surface.queueEvent { renderer.nativeSetMovement(0f, 0f, false) }
        super.onDestroy()
    }
}
