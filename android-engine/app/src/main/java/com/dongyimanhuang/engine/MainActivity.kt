package com.dongyimanhuang.engine

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.net.Uri
import android.util.AttributeSet
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

class MainActivity : Activity() {
    private lateinit var surface: EngineSurface

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        surface = EngineSurface(this)
        val stage = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(5, 7, 6))
            addView(surface, FrameLayout.LayoutParams(-1, -1))
        }

        val status = TextView(this).apply {
            text = "东夷蛮荒 · 角色移动测试"
            setTextColor(Color.WHITE)
            textSize = 10f
            setPadding(dp(8), dp(5), dp(8), dp(5))
            setBackgroundColor(0x99090d0b.toInt())
        }
        stage.addView(status, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))

        val joystick = VirtualJoystick(this) { x, y ->
            surface.queueEvent { nativeSetMoveVector(x, y) }
        }
        val controlSize = dp(132)
        stage.addView(
            joystick,
            FrameLayout.LayoutParams(controlSize, controlSize, Gravity.BOTTOM or Gravity.START).apply {
                leftMargin = dp(14)
                bottomMargin = dp(14)
            }
        )

        val tvFrame = TvFrameLayout(this).apply {
            setPadding(dp(11), dp(11), dp(11), dp(11))
            background = GradientDrawable().apply {
                setColor(Color.rgb(23, 25, 23))
                setStroke(dp(5), Color.rgb(91, 82, 65))
                cornerRadius = dp(18).toFloat()
            }
            addView(stage, FrameLayout.LayoutParams(-1, -1))
        }

        val root = FrameLayout(this)
        root.addView(tvFrame, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        setContentView(root)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to open all-files access settings", e)
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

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

    override fun onPause() {
        if (::surface.isInitialized) {
            surface.queueEvent { nativeSetMoveVector(0f, 0f) }
            surface.onPause()
        }
        super.onPause()
    }

    private class EngineSurface(activity: Activity) : GLSurfaceView(activity) {
        init {
            setEGLContextClientVersion(2)
            preserveEGLContextOnPause = true
            setRenderer(NativeSceneRenderer())
            renderMode = RENDERMODE_CONTINUOUSLY
        }
    }

    private class NativeSceneRenderer : GLSurfaceView.Renderer {
        override fun onSurfaceCreated(
            gl: javax.microedition.khronos.opengles.GL10?,
            config: javax.microedition.khronos.egl.EGLConfig?
        ) {
            nativeSurfaceCreated()
        }

        override fun onSurfaceChanged(
            gl: javax.microedition.khronos.opengles.GL10?,
            width: Int,
            height: Int
        ) {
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
        @JvmStatic private external fun nativeSetMoveVector(x: Float, y: Float)
        @JvmStatic private external fun nativeSurfaceCreated()
        @JvmStatic private external fun nativeSurfaceChanged(width: Int, height: Int)
        @JvmStatic private external fun nativeRenderFrame()
    }
}

/** Fixed 4:3 game viewport surrounded by a visible, TV-like bezel. */
private class TvFrameLayout(context: Context) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxW = MeasureSpec.getSize(widthMeasureSpec)
        val maxH = MeasureSpec.getSize(heightMeasureSpec)
        val desiredW = min(maxW, maxH * 4 / 3)
        val desiredH = desiredW * 3 / 4
        setMeasuredDimension(desiredW, desiredH)
        val childW = (desiredW - paddingLeft - paddingRight).coerceAtLeast(0)
        val childH = (desiredH - paddingTop - paddingBottom).coerceAtLeast(0)
        for (i in 0 until childCount) {
            getChildAt(i).measure(
                MeasureSpec.makeMeasureSpec(childW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(childH, MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        for (i in 0 until childCount) {
            getChildAt(i).layout(
                paddingLeft,
                paddingTop,
                right - left - paddingRight,
                bottom - top - paddingBottom
            )
        }
    }
}

/** Eight-way analog touch control; input is translated to the original 0..7 direction order. */
private class VirtualJoystick(
    context: Context,
    private val onDirection: (Float, Float) -> Unit
) : View(context) {
    private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x773a403b
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xaaaeb5a8.toInt()
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 2f
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xccd0c5a8.toInt()
        style = Paint.Style.FILL
    }
    private var knobX = 0f
    private var knobY = 0f
    private var active = false

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) * 0.43f
        canvas.drawCircle(cx, cy, radius, outerPaint)
        canvas.drawCircle(cx, cy, radius, ringPaint)
        val knobRadius = radius * 0.42f
        val maxTravel = radius * 0.55f
        canvas.drawCircle(cx + knobX * maxTravel, cy + knobY * maxTravel, knobRadius, knobPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) * 0.43f
        val maxTravel = radius * 0.55f
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                var nx = ((event.x - cx) / maxTravel).coerceIn(-1f, 1f)
                var ny = ((event.y - cy) / maxTravel).coerceIn(-1f, 1f)
                val length = sqrt(nx * nx + ny * ny)
                if (length < 0.20f) {
                    nx = 0f
                    ny = 0f
                } else {
                    // Quantize to the eight compass directions, matching DR_UP=0 ... DR_UPLEFT=7.
                    nx = if (abs(nx) < 0.35f) 0f else if (nx > 0f) 1f else -1f
                    ny = if (abs(ny) < 0.35f) 0f else if (ny > 0f) 1f else -1f
                    if (nx == 0f && ny == 0f) {
                        if (abs(event.x - cx) >= abs(event.y - cy)) nx = if (event.x >= cx) 1f else -1f
                        else ny = if (event.y >= cy) 1f else -1f
                    }
                }
                knobX = ((event.x - cx) / maxTravel).coerceIn(-1f, 1f)
                knobY = ((event.y - cy) / maxTravel).coerceIn(-1f, 1f)
                active = true
                onDirection(nx, ny)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                knobX = 0f
                knobY = 0f
                active = false
                onDirection(0f, 0f)
                invalidate()
                performClick()
                return true
            }
        }
        return active
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
