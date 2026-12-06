package com.dongyimanhuang.engine

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.RectF
import android.widget.ImageView
import java.util.concurrent.Executors
import java.io.File
import android.database.Cursor
import android.provider.OpenableColumns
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
    private var wilPickerRole = ""
    private val selectedWilLibraries = mutableMapOf<String, String>()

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


    // Resource binding station: select a complete WIL file, validate its paired WIX,
    // browse the complete indexed image range, then explicitly lock each role.
    private fun showResourceLocator(generation: Int) {
        val prefs = getSharedPreferences("mir2_resource_bindings", Context.MODE_PRIVATE)
        val root = File(Environment.getExternalStorageDirectory(), "mir2")
        // Pin the two user-confirmed original resource libraries as browser defaults.
        // ChrSel.wil: full stone-gate backdrop; Prguse2.wil: server-selection slab/buttons.
        fun pinOfficialLibrary(role: String, fileName: String) {
            if (!root.isDirectory) return
            val wil = root.walkTopDown().firstOrNull { it.isFile && it.name.equals(fileName, true) } ?: return
            val wix = wil.parentFile?.listFiles()?.firstOrNull {
                it.isFile && it.name.equals(wil.nameWithoutExtension + ".wix", true)
            } ?: return
            prefs.edit().putString("$role.library", wil.nameWithoutExtension)
                .putString("$role.path", wil.absolutePath).putBoolean("$role.locked", false).apply()
            Log.i(TAG, "Pinned official browse library: role=$role wil=${wil.absolutePath} wix=${wix.absolutePath}")
        }
        pinOfficialLibrary("gate", "ChrSel.wil")
        pinOfficialLibrary("slab", "Prguse2.wil")
        pinOfficialLibrary("button", "Prguse2.wil")
        val scroll = ScrollView(this)
        val content = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(18))
            setBackgroundColor(0xff10110f.toInt())
        }
        scroll.addView(content)
        flowLayer.addView(scroll, FrameLayout.LayoutParams(-1, -1))

        fun heading(value: String) {
            content.addView(TextView(this).apply {
                text = value; textSize = 17f; gravity = Gravity.CENTER_VERTICAL
                setTextColor(0xffe7d8b7.toInt()); typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(7), 0, dp(5))
            })
        }
        fun makeField(value: String, hint: String): EditText = EditText(this).apply {
            setSingleLine(true); textSize = 14f; setTextColor(Color.WHITE)
            setHintTextColor(0xffa9a9a0.toInt()); setPadding(dp(9), 0, dp(9), 0)
            setBackgroundColor(0xff292b27.toInt()); inputType = InputType.TYPE_CLASS_NUMBER
            setText(value); this.hint = hint
        }
        fun decodeInto(library: String, index: Int, preview: ImageView, status: TextView, token: Int) {
            val packed = nativeDecodeWilImage(root.absolutePath, library, index)
            val bitmap = if (packed != null && packed.size >= 3 && packed[0] > 0 && packed[1] > 0 &&
                packed.size == 2 + packed[0] * packed[1]) {
                Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888)
            } else null
            runOnUiThread {
                if (generation != flowGeneration || !preview.isAttachedToWindow || token != activeWilArtworkGeneration) return@runOnUiThread
                if (bitmap != null) {
                    preview.setImageBitmap(bitmap)
                    status.text = "$library[$index] · ${bitmap.width}×${bitmap.height}"
                } else {
                    preview.setImageDrawable(null)
                    status.text = "读取失败：检查该 WIL/WIX 配对及索引"
                }
            }
        }
        fun createLibraryCard(role: String, title: String, description: String, hasStaticAndAnimation: Boolean = false) {
            val card = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(10))
                background = GradientDrawable().apply {
                    setColor(0xff20221e.toInt()); cornerRadius = dp(7).toFloat()
                    setStroke(dp(1), 0xff5e5b4e.toInt())
                }
            }
            content.addView(card, android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
            card.addView(TextView(this).apply {
                text = title; textSize = 16f; setTextColor(0xffffe3ad.toInt()); typeface = Typeface.DEFAULT_BOLD
            })
            card.addView(TextView(this).apply {
                text = description; textSize = 11f; setTextColor(0xffbcb8aa.toInt())
            })
            val selected = prefs.getString("$role.library", "") ?: ""
            val libraryLabel = TextView(this).apply {
                text = if (selected.isBlank()) "尚未选择素材文件" else "已选：$selected"
                textSize = 12f; setTextColor(0xffd8d0bd.toInt())
            }
            card.addView(libraryLabel)
            val libraryList = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }
            val discoveredLibraries = if (root.isDirectory) root.walkTopDown()
                .filter { it.isFile && it.extension.equals("wil", true) }
                .mapNotNull { wil ->
                    val wix = wil.parentFile?.listFiles()?.firstOrNull {
                        it.isFile && it.name.equals(wil.nameWithoutExtension + ".wix", true)
                    }
                    if (wix != null) wil to wix else null
                }.toList() else emptyList()
            if (discoveredLibraries.isEmpty()) {
                libraryList.addView(TextView(this).apply {
                    text = "未发现配对完整的 WIL/WIX 文件。请检查 /storage/emulated/0/mir2/ 目录。"
                    textSize = 12f; setTextColor(0xffffb7a8.toInt())
                })
            } else {
                discoveredLibraries.forEach { pair ->
                    val wil = pair.first
                    val wix = pair.second
                    val relative = wil.relativeTo(root).invariantSeparatorsPath
                    val row = android.widget.LinearLayout(this).apply {
                        orientation = android.widget.LinearLayout.VERTICAL
                        setPadding(dp(7), dp(5), dp(7), dp(5))
                        background = GradientDrawable().apply {
                            setColor(0xff292b27.toInt()); cornerRadius = dp(5).toFloat()
                            setStroke(dp(1), 0xff4f5149.toInt())
                        }
                    }
                    row.addView(TextView(this).apply {
                        text = relative + "\\nWIX：配对成功 · " + (wil.length()/1024) + " KB"
                        textSize = 11f; setTextColor(0xffe2ddcf.toInt())
                    })
                    row.addView(stoneButton("选择此素材库", {
                        val lib = wil.nameWithoutExtension
                        prefs.edit().putString("$role.library", lib)
                            .putString("$role.path", wil.absolutePath)
                            .putBoolean("$role.locked", false).apply()
                        Log.i(TAG, "WIL/WIX selected from library list: role=$role wil=$relative wix=${wix.name}")
                        showFlowScene("region")
                    }), android.widget.LinearLayout.LayoutParams(-1, dp(36)).apply { topMargin = dp(3) })
                    libraryList.addView(row, android.widget.LinearLayout.LayoutParams(-1, -2).apply {
                        bottomMargin = dp(5)
                    })
                }
            }
            card.addView(TextView(this).apply {
                text = "自动扫描到 ${discoveredLibraries.size} 个完整配对资源库（仅列出 WIL 与同目录 WIX 均存在的文件）"
                textSize = 11f; setTextColor(0xffc6c0ae.toInt())
            })
            card.addView(libraryList)
            val countLabel = TextView(this).apply {
                text = if (selected.isBlank()) "素材总数：先从下方列表选择" else "正在读取完整索引..."
                textSize = 11f; setTextColor(0xffc6c0ae.toInt())
            }

            val index = makeField(prefs.getInt("$role.index", 0).toString(), "素材编号")
            val preview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER; setBackgroundColor(Color.BLACK)
            }
            card.addView(preview, android.widget.LinearLayout.LayoutParams(-1, dp(175)).apply { topMargin = dp(7) })
            val status = TextView(this).apply {
                text = "先选择文件，再浏览素材"; textSize = 11f; setTextColor(0xffc6c0ae.toInt())
            }
            card.addView(status)
            var imageCount = 0
            var token = 0
            fun previewIndex(value: Int) {
                val lib = prefs.getString("$role.library", "") ?: ""
                if (lib.isBlank()) { status.text = "请先浏览并选择 WIL 文件"; return }
                if (imageCount <= 0) { status.text = "索引数量尚未读取"; return }
                val safe = value.coerceIn(0, imageCount - 1)
                index.setText(safe.toString())
                prefs.edit().putInt("$role.index", safe).apply()
                token++; val localToken = token
                status.text = "正在读取 $lib[$safe] ..."
                val requestToken = ++activeWilArtworkGeneration
                wilDecodeExecutor.execute { decodeInto(lib, safe, preview, status, requestToken) }
            }
            val nav = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            nav.addView(stoneButton("上一张", {
                previewIndex((index.text.toString().toIntOrNull() ?: 0) - 1)
            }), android.widget.LinearLayout.LayoutParams(0, dp(42), 1f))
            nav.addView(stoneButton("预览编号", {
                previewIndex(index.text.toString().toIntOrNull() ?: 0)
            }), android.widget.LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(5) })
            nav.addView(stoneButton("下一张", {
                previewIndex((index.text.toString().toIntOrNull() ?: 0) + 1)
            }), android.widget.LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(5) })
            card.addView(index)
            card.addView(nav, android.widget.LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(5) })
            if (hasStaticAndAnimation) {
                val animationStart = makeField(prefs.getInt("$role.animStart", 0).toString(), "动画起始编号")
                val animationEnd = makeField(prefs.getInt("$role.animEnd", 0).toString(), "动画结束编号")
                card.addView(TextView(this).apply {
                    text = "静态石门使用上方单张素材；开门动画单独设置起止编号，不限制为 10 帧。"
                    textSize = 11f; setTextColor(0xffd5c8aa.toInt())
                })
                card.addView(animationStart)
                card.addView(animationEnd)
                card.addView(stoneButton("保存动画帧范围", {
                    val a = animationStart.text.toString().toIntOrNull()
                    val b = animationEnd.text.toString().toIntOrNull()
                    if (a == null || b == null || a < 0 || b < a || (imageCount > 0 && b >= imageCount)) {
                        status.text = "动画范围无效，请检查起止编号和素材总数"
                    } else {
                        prefs.edit().putInt("$role.animStart", a).putInt("$role.animEnd", b).apply()
                        status.text = "已保存开门动画范围：$a–$b（共 ${b - a + 1} 张）"
                    }
                }), android.widget.LinearLayout.LayoutParams(-1, dp(42)))
                card.addView(stoneButton("预览开门动画", {
                    val a = prefs.getInt("$role.animStart", animationStart.text.toString().toIntOrNull() ?: 0)
                    val b = prefs.getInt("$role.animEnd", animationEnd.text.toString().toIntOrNull() ?: a)
                    if (imageCount <= 0 || a < 0 || b < a || b >= imageCount) {
                        status.text = "请先保存有效的动画起止编号"
                    } else {
                        val animationGeneration = generation
                        var current = a
                        val runner = object : Runnable {
                            override fun run() {
                                if (animationGeneration != flowGeneration || !preview.isAttachedToWindow) return
                                previewIndex(current)
                                current++
                                if (current > b) current = a
                                flowHandler.postDelayed(this, 180L)
                            }
                        }
                        flowHandler.removeCallbacksAndMessages(null)
                        flowHandler.post(runner)
                        status.text = "正在循环预览石门动画：$a–$b"
                    }
                }), android.widget.LinearLayout.LayoutParams(-1, dp(42)))
            }
            card.addView(stoneButton("确定并锁定此素材库", {
                val lib = prefs.getString("$role.library", "") ?: ""
                if (lib.isBlank() || imageCount <= 0) status.text = "请先选择有效的 WIL/WIX 文件"
                else {
                    prefs.edit().putBoolean("$role.locked", true).apply()
                    status.text = "已锁定：$lib（完整索引 $imageCount 张）"
                    Log.i(TAG, "Resource binding locked: role=$role library=$lib count=$imageCount")
                }
            }), android.widget.LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(7) })
            if (selected.isNotBlank()) {
                imageCount = nativeGetWilImageCount(root.absolutePath, selected)
                countLabel.text = "完整素材数量：$imageCount"
                if (imageCount > 0) previewIndex(prefs.getInt("$role.index", 0))
                else status.text = "索引读取失败：请重新选择匹配的 WIL/WIX 文件"
            }
        }

        heading("传奇原始素材库选择与锁定")
        content.addView(TextView(this).apply {
            text = "分别选择完整 WIL 文件。程序要求同目录存在同名 WIX 索引，并读取索引中的全部素材数量；浏览确认后再锁定。"
            textSize = 12f; setTextColor(0xffc6c0ae.toInt())
        })
        createLibraryCard("gate", "① 石门背景：ChrSel.wil",
            "原版定位：登录后选人界面的石柱 + 大门完整静态背景；浏览全部索引核对静态画面及动画帧。", true)
        createLibraryCard("slab", "② 选区石板 / 界面基底：Prguse2.wil",
            "原版定位：服务器选择界面的石板背景与界面基底；浏览全部索引核对帧号。")
        createLibraryCard("button", "③ 选区石头按钮：Prguse2.wil",
            "与选区石板使用同一组 Prguse2.wil；浏览全部索引核对石头按钮素材。")
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 7101 || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val name = queryDisplayName(uri) ?: return
        if (!name.endsWith(".wil", true)) {
            Log.w(TAG, "Resource picker rejected non-WIL file: $name")
            return
        }
        val root = File(Environment.getExternalStorageDirectory(), "mir2")
        val selectedWil = root.walkTopDown().firstOrNull { it.isFile && it.name.equals(name, true) }
        val selectedWix = selectedWil?.let { File(it.parentFile, it.nameWithoutExtension + ".wix") }
        val pairedWix = selectedWix?.takeIf { it.isFile }
            ?: selectedWil?.let { File(it.parentFile, it.nameWithoutExtension + ".WIX").takeIf(File::isFile) }
        if (selectedWil == null || pairedWix == null) {
            Log.e(TAG, "WIL/WIX pair not found under /mir2 for picker selection: $name")
            return
        }
        val library = selectedWil.nameWithoutExtension
        getSharedPreferences("mir2_resource_bindings", Context.MODE_PRIVATE).edit()
            .putString("$wilPickerRole.library", library)
            .putString("$wilPickerRole.path", selectedWil.absolutePath)
            .putBoolean("$wilPickerRole.locked", false)
            .apply()
        Log.i(TAG, "WIL/WIX selected: role=$wilPickerRole wil=${selectedWil.absolutePath} wix=${pairedWix.absolutePath}")
        showFlowScene("region")
    }

    private fun queryDisplayName(uri: Uri): String? {
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) cursor.getString(0) else null
        } catch (e: Exception) {
            Log.e(TAG, "Unable to read selected resource name", e); null
        } finally { cursor?.close() }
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
        @JvmStatic private external fun nativeGetWilImageCount(root: String, library: String): Int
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
