package com.dongyimanhuang.engine

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.RectF
import android.widget.ImageView
import java.util.concurrent.Executors
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.graphics.Typeface
import android.widget.EditText
import android.widget.ScrollView
import android.text.InputType
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.net.Uri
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
    private var cameraZoom = 1.0f
    private var runMode = false
    private lateinit var gameStage: FrameLayout
    private lateinit var flowLayer: FrameLayout
    private val flowHandler = Handler(Looper.getMainLooper())
    private var flowGeneration = 0
    private var currentFlowScene = "region"
    private var resourcePermissionReady = false
    private val wilDecodeExecutor = Executors.newSingleThreadExecutor()
    private val wilBitmapCache = HashMap<String, Bitmap>()
    private var activeWilArtwork: Pair<String, Int>? = null
    private var activeWilImageView: ImageView? = null
    private var activeWilArtworkGeneration = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "东夷蛮荒 Android client 0.1.5 (versionCode 6)")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        surface = EngineSurface(this)
        gameStage = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(5, 7, 6))
            addView(surface, FrameLayout.LayoutParams(-1, -1))
        }
        val stage = gameStage

// Removed temporary scene-test label from the gameplay surface.

        val joystick = VirtualJoystick(this) { x, y ->
            surface.queueEvent { nativeSetMoveVector(x, y) }
        }
        stage.addView(
            joystick,
            FrameLayout.LayoutParams(dp(132), dp(132), Gravity.BOTTOM or Gravity.START).apply {
                leftMargin = dp(14)
                bottomMargin = dp(14)
            }
        )

// Temporary on-screen camera zoom panel removed; camera retains its native default scale.

        // Walk/run are explicit modes; the native actor chooses the matching
        // official HA action table rather than merely changing joystick speed.
        val movementModes = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(0x99090d0b.toInt())
                cornerRadius = dp(9).toFloat()
                setStroke(dp(1), 0x887e806f.toInt())
            }
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        lateinit var walkButton: TextView
        lateinit var runButton: TextView
        fun refreshMovementMode() {
            walkButton.setBackgroundColor(if (!runMode) 0xff88734d.toInt() else Color.TRANSPARENT)
            runButton.setBackgroundColor(if (runMode) 0xff88734d.toInt() else Color.TRANSPARENT)
            walkButton.setTextColor(Color.WHITE)
            runButton.setTextColor(Color.WHITE)
        }
        fun modeButton(label: String, running: Boolean): TextView =
            TextView(this).apply {
                text = label
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener {
                    runMode = running
                    surface.queueEvent { nativeSetMovementMode(if (runMode) 1 else 0) }
                    refreshMovementMode()
                }
            }
        walkButton = modeButton("走", false)
        runButton = modeButton("跑", true)
        movementModes.addView(walkButton)
        movementModes.addView(runButton)
        refreshMovementMode()
        stage.addView(
            movementModes,
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
                topMargin = dp(76)
                rightMargin = dp(12)
            }
        )

        stage.visibility = View.GONE
        flowLayer = FrameLayout(this)
        val root = FrameLayout(this).apply {
            addView(stage, FrameLayout.LayoutParams(-1, -1))
            addView(flowLayer, FrameLayout.LayoutParams(-1, -1))
        }
        setContentView(root)
        showFlowScene("region")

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


    private fun stoneButton(label: String, action: () -> Unit, enabled: Boolean = true): TextView =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (enabled) 0xffffedc6.toInt() else 0xff777064.toInt())
            setPadding(dp(16), dp(11), dp(16), dp(11))
            background = GradientDrawable().apply {
                orientation = GradientDrawable.Orientation.TOP_BOTTOM
                colors = if (enabled) intArrayOf(0xff796447.toInt(), 0xff3e3023.toInt()) else intArrayOf(0xff514b40.toInt(), 0xff292721.toInt())
                cornerRadius = dp(5).toFloat()
                setStroke(dp(1), 0xffb59a68.toInt())
            }
            alpha = if (enabled) 1f else 0.55f
            isEnabled = enabled
            setOnClickListener { if (this.isEnabled) action() }
            setOnTouchListener { v, event ->
                if (isEnabled && event.action == MotionEvent.ACTION_DOWN) v.alpha = 0.72f
                else if (event.action == MotionEvent.ACTION_UP || event.action == MotionEvent.ACTION_CANCEL) v.alpha = if (isEnabled) 1f else 0.55f
                false
            }
        }

    private fun showWilArtwork(library: String, imageIndex: Int, generation: Int) {
        activeWilArtwork = library to imageIndex
        activeWilArtworkGeneration = generation
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
            alpha = 0.96f
        }
        activeWilImageView = image
        flowLayer.addView(image, 1, FrameLayout.LayoutParams(-1, -1))
        loadActiveWilArtwork()
    }

    private fun loadActiveWilArtwork() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) return
        val request = activeWilArtwork ?: return
        val target = activeWilImageView ?: return
        val generation = activeWilArtworkGeneration
        val key = request.first.lowercase() + ":" + request.second
        synchronized(wilBitmapCache) {
            wilBitmapCache[key]?.let { bitmap ->
                if (generation == flowGeneration && target.parent === flowLayer) target.setImageBitmap(bitmap)
                return
            }
        }
        wilDecodeExecutor.execute {
            val root = Environment.getExternalStorageDirectory().absolutePath + "/mir2"
            val packed = nativeDecodeWilImage(root, request.first, request.second)
            val bitmap = if (packed != null && packed.size >= 3 && packed[0] > 0 && packed[1] > 0 &&
                packed.size == 2 + packed[0] * packed[1]) {
                Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888)
            } else null
            if (bitmap != null) synchronized(wilBitmapCache) { wilBitmapCache[key] = bitmap }
            runOnUiThread {
                if (bitmap != null && generation == flowGeneration && generation == activeWilArtworkGeneration &&
                    target === activeWilImageView && target.parent === flowLayer) {
                    target.setImageBitmap(bitmap)
                } else if (bitmap == null) {
                    Log.w(TAG, "Original WIL artwork unavailable: ${request.first}[${request.second}]")
                }
            }
        }
    }

    private fun loadWilInto(target: ImageView, library: String, imageIndex: Int, generation: Int) {
        val key = library.lowercase() + ":" + imageIndex
        synchronized(wilBitmapCache) {
            wilBitmapCache[key]?.let { bitmap ->
                if (generation == flowGeneration && target.isAttachedToWindow) target.setImageBitmap(bitmap)
                return
            }
        }
        wilDecodeExecutor.execute {
            val root = Environment.getExternalStorageDirectory().absolutePath + "/mir2"
            val packed = nativeDecodeWilImage(root, library, imageIndex)
            val bitmap = if (packed != null && packed.size >= 3 && packed[0] > 0 && packed[1] > 0 &&
                packed.size == 2 + packed[0] * packed[1]) {
                Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888)
            } else null
            if (bitmap != null) synchronized(wilBitmapCache) { wilBitmapCache[key] = bitmap }
            runOnUiThread {
                if (bitmap != null && generation == flowGeneration && target.isAttachedToWindow) {
                    target.setImageBitmap(bitmap)
                } else if (bitmap == null) {
                    Log.w(TAG, "Original WIL artwork unavailable: $library[$imageIndex]")
                }
            }
        }
    }

    private fun addWilButton(parent: FrameLayout, library: String, imageIndex: Int, label: String,
                             generation: Int, action: () -> Unit) {
        val button = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xffffedc6.toInt())
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { action() }
        }
        parent.addView(button, FrameLayout.LayoutParams(-1, dp(48)))
        if (library == "Prguse") applyWilButtonArtwork(button, imageIndex, generation)
    }

    private fun showGateAnimation(generation: Int) {
        flowLayer.removeAllViews()
        flowLayer.setBackgroundColor(Color.BLACK)
        val base = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        flowLayer.addView(base, FrameLayout.LayoutParams(-1, -1))
        loadWilInto(base, "Prguse", 83, generation)
        val gate = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        flowLayer.addView(gate, FrameLayout.LayoutParams(-1, -1))
        var frame = 0
        val tick = object : Runnable {
            override fun run() {
                if (generation != flowGeneration || !gate.isAttachedToWindow) return
                loadWilInto(gate, "Prguse", 84 + frame, generation)
                frame++
                if (frame < 10) flowHandler.postDelayed(this, 300L)
                else flowHandler.postDelayed({ if (generation == flowGeneration) showFlowScene("character") }, 300L)
            }
        }
        flowHandler.postDelayed(tick, 300L)
    }

    private fun applyWilButtonArtwork(button: TextView, imageIndex: Int, generation: Int) {
        val key = "prguse:$imageIndex"
        fun apply(bitmap: Bitmap) {
            if (generation == flowGeneration && button.isAttachedToWindow) {
                // Original WIL button art contains lettering; do not overlay Android text.
                button.contentDescription = button.text
                button.text = ""
                button.background = BitmapDrawable(resources, bitmap).apply { gravity = Gravity.CENTER }
            }
        }
        synchronized(wilBitmapCache) {
            wilBitmapCache[key]?.let { apply(it); return }
        }
        wilDecodeExecutor.execute {
            val root = Environment.getExternalStorageDirectory().absolutePath + "/mir2"
            val packed = nativeDecodeWilImage(root, "Prguse", imageIndex)
            val bitmap = if (packed != null && packed.size >= 3 && packed[0] > 0 && packed[1] > 0 &&
                packed.size == 2 + packed[0] * packed[1]) {
                Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888)
            } else null
            if (bitmap != null) synchronized(wilBitmapCache) { wilBitmapCache[key] = bitmap }
            runOnUiThread { if (bitmap != null) apply(bitmap) }
        }
    }

    private fun applyWilLoginPanelArtwork(panel: android.widget.LinearLayout, generation: Int) {
        val key = "prguse:60"
        fun apply(bitmap: Bitmap) {
            if (generation == flowGeneration && panel.isAttachedToWindow) {
                panel.background = BitmapDrawable(resources, bitmap).apply { gravity = Gravity.CENTER }
            }
        }
        synchronized(wilBitmapCache) {
            wilBitmapCache[key]?.let { apply(it); return }
        }
        wilDecodeExecutor.execute {
            val root = Environment.getExternalStorageDirectory().absolutePath + "/mir2"
            val packed = nativeDecodeWilImage(root, "Prguse", 60)
            val bitmap = if (packed != null && packed.size >= 3 && packed[0] > 0 && packed[1] > 0 &&
                packed.size == 2 + packed[0] * packed[1]) {
                Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888)
            } else null
            if (bitmap != null) synchronized(wilBitmapCache) { wilBitmapCache[key] = bitmap }
            runOnUiThread { if (bitmap != null) apply(bitmap) }
        }
    }


    // Development-only WIL locator. User-editable IDs avoid assuming legacy indices
    // match the installed 10th-anniversary client resources.
    private fun showResourceLocator(generation: Int) {
        val scroll = ScrollView(this)
        val content = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(18))
            setBackgroundColor(0xff10110f.toInt())
        }
        scroll.addView(content)
        flowLayer.addView(scroll, FrameLayout.LayoutParams(-1, -1))

        fun heading(text: String) {
            content.addView(TextView(this).apply {
                this.text = text
                textSize = 17f
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(0xffe7d8b7.toInt())
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(7), 0, dp(5))
            })
        }
        fun field(value: String, hint: String, numeric: Boolean = true): EditText =
            EditText(this).apply {
                setSingleLine(true)
                textSize = 14f
                setTextColor(Color.WHITE)
                setHintTextColor(0xffa9a9a0.toInt())
                setPadding(dp(9), 0, dp(9), 0)
                setBackgroundColor(0xff292b27.toInt())
                inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
                setText(value)
                this.hint = hint
            }
        fun makeBlock(title: String, description: String, indexDefault: String,
                      animate: Boolean, defaultFrames: String = "10", defaultDelay: String = "250") {
            val card = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(10))
                background = GradientDrawable().apply {
                    setColor(0xff20221e.toInt())
                    cornerRadius = dp(7).toFloat()
                    setStroke(dp(1), 0xff5e5b4e.toInt())
                }
            }
            content.addView(card, android.widget.LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
            })
            card.addView(TextView(this).apply {
                text = title
                textSize = 16f
                setTextColor(0xffffe3ad.toInt())
                typeface = Typeface.DEFAULT_BOLD
            })
            card.addView(TextView(this).apply {
                text = description
                textSize = 11f
                setTextColor(0xffbcb8aa.toInt())
            })
            val library = field("Prguse", "WIL资源库", false)
            val index = field(indexDefault, "素材编号")
            val frameCount = if (animate) field(defaultFrames, "帧数") else null
            val delay = if (animate) field(defaultDelay, "帧间隔毫秒") else null
            fun fieldRow(vararg views: View) {
                val row = android.widget.LinearLayout(this@MainActivity).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                }
                views.forEachIndexed { i, v ->
                    row.addView(v, android.widget.LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                        if (i > 0) marginStart = dp(5)
                    })
                }
                card.addView(row)
            }
            fieldRow(library, index)
            if (animate && frameCount != null && delay != null) fieldRow(frameCount, delay)
            val preview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
                contentDescription = "$title 素材预览"
            }
            card.addView(preview, android.widget.LinearLayout.LayoutParams(-1, dp(170)).apply {
                topMargin = dp(7)
            })
            val status = TextView(this).apply {
                text = "等待预览；输入编号后自动读取原始素材"
                textSize = 11f
                setTextColor(0xffc6c0ae.toInt())
            }
            card.addView(status)
            var animationToken = 0
            fun renderFrame(frameIndex: Int, frameNo: Int, total: Int, interval: Long, token: Int) {
                if (generation != flowGeneration || !preview.isAttachedToWindow || token != animationToken) return
                val root = Environment.getExternalStorageDirectory().absolutePath + "/mir2"
                val lib = library.text.toString().trim().ifBlank { "Prguse" }
                val key = lib.lowercase() + ":" + frameIndex
                val cachedBitmap = synchronized(wilBitmapCache) { wilBitmapCache[key] }
                if (cachedBitmap != null) {
                    preview.setImageBitmap(cachedBitmap)
                    status.text = "$lib[$frameIndex]  |  帧 $frameNo/$total  |  ${cachedBitmap.width}×${cachedBitmap.height}"
                } else {
                    status.text = "正在读取 $lib[$frameIndex] ..."
                    wilDecodeExecutor.execute {
                        val packed = nativeDecodeWilImage(root, lib, frameIndex)
                        val bitmap = if (packed != null && packed.size >= 3 && packed[0] > 0 && packed[1] > 0 &&
                            packed.size == 2 + packed[0] * packed[1]) {
                            Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888)
                        } else null
                        if (bitmap != null) synchronized(wilBitmapCache) { wilBitmapCache[key] = bitmap }
                        runOnUiThread {
                            if (generation == flowGeneration && preview.isAttachedToWindow && token == animationToken) {
                                if (bitmap != null) {
                                    preview.setImageBitmap(bitmap)
                                    status.text = "$lib[$frameIndex]  |  帧 $frameNo/$total  |  ${bitmap.width}×${bitmap.height}"
                                } else {
                                    status.text = "$lib[$frameIndex] 读取失败：检查资源库名称、编号及本地资源"
                                    preview.setImageDrawable(null)
                                }
                            }
                        }
                    }
                }
                if (animate && frameNo < total) {
                    flowHandler.postDelayed({
                        renderFrame(frameIndex + 1, frameNo + 1, total, interval, token)
                    }, interval.coerceAtLeast(50L))
                }
            }
            fun play() {
                animationToken++
                val token = animationToken
                val start = index.text.toString().toIntOrNull()
                val total = if (animate) frameCount?.text.toString().toIntOrNull() else 1
                val interval = if (animate) delay?.text.toString().toLongOrNull() ?: 250L else 0L
                if (start == null || start < 0 || total == null || total < 1 || total > 120) {
                    status.text = "编号需为非负整数；帧数需为 1–120"
                    return
                }
                status.text = "开始预览..."
                renderFrame(start, 1, total, interval, token)
            }
            val playButton = stoneButton(if (animate) "自动播放帧序列" else "预览该素材", { play() })
            card.addView(playButton, android.widget.LinearLayout.LayoutParams(-1, dp(42)).apply {
                topMargin = dp(6)
            })
            play()
        }
        heading("传奇原始素材定位台")
        content.addView(TextView(this).apply {
            text = "开发期工具：按本地 /mir2 资源库和素材编号预览。图片保持原始比例；编号由你确认后再绑定正式界面。"
            textSize = 12f
            setTextColor(0xffc6c0ae.toInt())
        })
        makeBlock("① 石门 / 开门动画", "连续编号逐帧播放；起始编号、帧数、间隔均可修改", "0", true)
        makeBlock("② 石刻 / 面板素材", "单帧预览，用于定位选区石板或其他石刻面板", "0", false)
        makeBlock("③ 功能按钮素材", "单帧预览，用于定位原版功能按钮图", "0", false)
    }

    private fun showFlowScene(scene: String) {
        currentFlowScene = scene
        flowGeneration++
        val generation = flowGeneration
        flowHandler.removeCallbacksAndMessages(null)
        flowLayer.removeAllViews()
        flowLayer.visibility = View.VISIBLE
        flowLayer.setBackgroundColor(Color.BLACK)

        if (scene == "gate") {
            showGateAnimation(generation)
            return
        }
        if (scene == "region") {
            showResourceLocator(generation)
            return
        }

        // Official Delphi scene references: login backdrop is MainImages[83];
        // character selection uses MainImages[65]. MainImages[160] is the
        // centered server-selection stone panel, not a full-screen backdrop.
        val sceneBackgroundIndex = if (scene == "character" || scene == "createCharacter") 65 else 83
        val gateBackground = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
            contentDescription = "传奇原版石门场景背景"
        }
        flowLayer.addView(gateBackground, FrameLayout.LayoutParams(-1, -1))
        loadWilInto(gateBackground, "Prguse", sceneBackgroundIndex, generation)
        if (scene == "region") {
            val serverStonePanel = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "官方选区石质面板"
            }
            flowLayer.addView(serverStonePanel, FrameLayout.LayoutParams(-1, -1))
            loadWilInto(serverStonePanel, "Prguse", 160, generation)
        } else if (scene == "login") {
            val loginPanel = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "官方登录面板"
            }
            flowLayer.addView(loginPanel, FrameLayout.LayoutParams(-1, -1))
            loadWilInto(loginPanel, "Prguse", 60, generation)
        } else if (scene == "register") {
            val registerPanel = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "官方新建账号面板"
            }
            flowLayer.addView(registerPanel, FrameLayout.LayoutParams(-1, -1))
            loadWilInto(registerPanel, "Prguse", 63, generation)
        } else if (scene == "createCharacter") {
            val createPanel = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "官方创建角色面板"
            }
            flowLayer.addView(createPanel, FrameLayout.LayoutParams(-1, -1))
            loadWilInto(createPanel, "Prguse", 73, generation)
        }

        // Formal pre-game scenes render original WIL artwork only until the
        // exact 10th-anniversary button and panel indices are confirmed.
        // Do not overlay Android-drawn labels, forms, buttons or placeholder panels.
    }

    private fun showGameScene() {
        flowLayer.visibility = View.GONE
        gameStage.visibility = View.VISIBLE
        surface.queueEvent {
            nativeSetResourceRoot(Environment.getExternalStorageDirectory().absolutePath + "/mir2")
            nativeSetCameraZoom(cameraZoom)
        }
        Log.i(TAG, "Entered offline single-player resource test scene")
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    override fun onResume() {
        super.onResume()
        if (::surface.isInitialized) {
            surface.onResume()
            surface.queueEvent {
                nativeSetCameraZoom(cameraZoom)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
                    nativeSetResourceRoot(Environment.getExternalStorageDirectory().absolutePath + "/mir2")
                }
            }
            val permissionReady = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
            if (permissionReady) {
                if (!resourcePermissionReady) {
                    resourcePermissionReady = true
                    showFlowScene(currentFlowScene)
                } else {
                    loadActiveWilArtwork()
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

    override fun onDestroy() {
        flowHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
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
        @JvmStatic private external fun nativeDecodeWilImage(root: String, library: String, index: Int): IntArray?
        @JvmStatic private external fun nativeSetMoveVector(x: Float, y: Float)
        @JvmStatic private external fun nativeSetCameraZoom(zoom: Float)
        @JvmStatic private external fun nativeSetMovementMode(mode: Int)
        @JvmStatic private external fun nativeSurfaceCreated()
        @JvmStatic private external fun nativeSurfaceChanged(width: Int, height: Int)
        @JvmStatic private external fun nativeRenderFrame()
    }
}

/** Eight-way analog touch control mapped to the reference client's DR_UP..DR_UPLEFT order. */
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
        val maxTravel = min(width, height) * 0.43f * 0.55f
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                var nx = ((event.x - cx) / maxTravel).coerceIn(-1f, 1f)
                var ny = ((event.y - cy) / maxTravel).coerceIn(-1f, 1f)
                if (sqrt(nx * nx + ny * ny) < 0.20f) {
                    nx = 0f
                    ny = 0f
                } else {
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
