package com.mir2.android

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.MotionEvent
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.EditText
import android.widget.Toast
import android.graphics.Color
import android.text.InputType
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class NativeGameRenderer(
    private val assetRoot: String,
    private val onAssetStatus: (Boolean) -> Unit
) : GLSurfaceView.Renderer {
    external fun nativeInit(width: Int, height: Int)
    external fun nativeResize(width: Int, height: Int)
    external fun nativeLoadWilFrame(path: String, frameIndex: Int, slot: Int, x: Int, y: Int): Boolean
    external fun nativeHitTest(screenX: Float, screenY: Float): Int
    external fun nativeRender()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        nativeInit(800, 600)
        val bgPath = File(assetRoot, "ChrSel.wil").absolutePath
        val uiPath = File(assetRoot, "Prguse.wil").absolutePath
        val backgroundLoaded = nativeLoadWilFrame(bgPath, 22, 0, 0, 0)
        val panelLoaded = nativeLoadWilFrame(uiPath, 60, 1, 252, 173)
        onAssetStatus(backgroundLoaded && panelLoaded)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        nativeResize(width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        nativeRender()
    }

    companion object {
        init { System.loadLibrary("mir2engine") }
    }
}

class NativeGameActivity : Activity() {
    private lateinit var surface: GLSurfaceView
    private lateinit var status: TextView
    private lateinit var userInput: EditText
    private lateinit var passInput: EditText
    private lateinit var renderer: NativeGameRenderer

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

        val assetRoot = intent.getStringExtra("asset_root") ?: "/storage/emulated/0/mir2"
        renderer = NativeGameRenderer(assetRoot) { loaded ->
            runOnUiThread {
                status.text = if (loaded) "ChrSel[22] 登录背景 + Prguse[60] 登录面板已加载"
                else "登录素材加载失败：请检查 data 目录内 ChrSel.wil/wix、Prguse.wil/wix"
            }
        }
        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }

        val root = FrameLayout(this)
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        userInput = makeInput(false).apply {
            imeOptions = EditorInfo.IME_ACTION_NEXT
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_NEXT) { passInput.requestFocus(); true } else false
            }
        }
        passInput = makeInput(true).apply {
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE) { submitLogin(); true } else false
            }
        }
        root.addView(userInput)
        root.addView(passInput)

        status = TextView(this).apply {
            text = "正在读取十周年客户端登录素材…"
            textSize = 12f
            setTextColor(Color.rgb(245, 210, 145))
            setShadowLayer(4f, 1f, 1f, Color.BLACK)
            setPadding(18, 12, 18, 12)
            gravity = Gravity.TOP or Gravity.START
        }
        root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.TOP or Gravity.START))

        surface.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                when (renderer.nativeHitTest(event.x, event.y)) {
                    3 -> submitLogin()
                    4 -> Toast.makeText(this, "注册界面正在接入原版控件", Toast.LENGTH_SHORT).show()
                    5 -> Toast.makeText(this, "修改密码界面正在接入原版控件", Toast.LENGTH_SHORT).show()
                    6 -> finish()
                }
            }
            true
        }
        setContentView(root)
        surface.post { positionLoginInputs() }
    }

    private fun makeInput(password: Boolean): EditText = EditText(this).apply {
        setSingleLine(true)
        textSize = 10f
        setTextColor(Color.rgb(242, 222, 178))
        setHintTextColor(Color.TRANSPARENT)
        setBackgroundColor(Color.TRANSPARENT)
        setPadding(2, 0, 2, 0)
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
    }

    private fun positionLoginInputs() {
        if (!::surface.isInitialized || surface.width <= 0 || surface.height <= 0) return
        val scale = min(surface.width / 800f, surface.height / 600f)
        val offsetX = (surface.width - 800f * scale) / 2f
        val offsetY = (surface.height - 600f * scale) / 2f
        fun place(view: EditText, x: Int, y: Int, w: Int, h: Int) {
            val params = FrameLayout.LayoutParams((w * scale).roundToInt().coerceAtLeast(1),
                (h * scale).roundToInt().coerceAtLeast(1))
            params.leftMargin = (offsetX + x * scale).roundToInt()
            params.topMargin = (offsetY + y * scale).roundToInt()
            view.layoutParams = params
        }
        // Prguse[60] is 296x254 at (252,173); fields use Delphi-relative hit areas.
        place(userInput, 252 + 96, 173 + 85, 140, 17)
        place(passInput, 252 + 96, 173 + 117, 141, 17)
    }

    private fun submitLogin() {
        val account = userInput.text.toString().trim()
        val password = passInput.text.toString()
        if (account.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "请输入账号和密码", Toast.LENGTH_SHORT).show()
            if (account.isEmpty()) userInput.requestFocus() else passInput.requestFocus()
            return
        }
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(passInput.windowToken, 0)
        status.text = "本地 Mock 登录请求已提交 · 真实网关协议尚未接入"
        AlertDialog.Builder(this)
            .setTitle("单机登录")
            .setMessage("账号输入已接收。当前版本只完成登录界面与本地输入验证，下一步接入模拟鉴权、选服和角色选择。")
            .setPositiveButton("知道了", null)
            .show()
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
