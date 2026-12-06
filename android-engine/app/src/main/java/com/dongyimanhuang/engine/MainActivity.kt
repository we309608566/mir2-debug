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


    // Pre-game resource browser: each panel can switch WIL libraries and
    // automatically cycle through every indexed artwork item in the selected file.
    private fun showResourceLocator(generation: Int) {
        val prefs = getSharedPreferences("mir2_resource_bindings", Context.MODE_PRIVATE)
        val root = File(Environment.getExternalStorageDirectory(), "mir2")
        val scroll = ScrollView(this)
        val content = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(18))
            setBackgroundColor(0xff10110f.toInt())
        }
        scroll.addView(content)
        flowLayer.addView(scroll, FrameLayout.LayoutParams(-1, -1))

        fun label(value: String, size: Float = 12f, color: Int = 0xffc6c0ae.toInt()) =
            TextView(this).apply { text = value; textSize = size; setTextColor(color) }

        // Names below are only the image indices explicitly identified by the user.
        fun materialName(library: String, index: Int): String {
            val names = when (library.substringAfterLast('/').substringBeforeLast('.').lowercase()) {
                "prguse" -> mapOf(
                    50 to "修改密码素材", 60 to "登录素材", 61 to "注册按钮", 62 to "提交按钮",
                    63 to "注册面板", 64 to "关闭按钮", 65 to "选择人物", 66 to "选择按钮",
                    67 to "选择按钮（弹起/按下状态）", 68 to "确定按钮", 69 to "创建人物按钮",
                    70 to "删除人物按钮", 72 to "退出按钮", 73 to "创建人物面板",
                    74 to "战士按钮", 75 to "法师按钮", 76 to "道士按钮", 77 to "男性按钮",
                    78 to "女性按钮", 81 to "同意按钮", 123 to "新建按钮", 124 to "添加按钮",
                    125 to "删除按钮"
                )
                "ui3" -> mapOf(0 to "选区石板背景图")
                else -> emptyMap()
            }
            return names[index] ?: "未标注素材"
        }

        content.addView(label("传奇客户端·进入游戏前素材总览", 19f, 0xffffe3ad.toInt()))
        content.addView(label("三个预览框各自手动选择文件；点击开始播放后，自动播放所选文件的全部素材项，到末尾停止，不循环。" , 12f))
        content.addView(label("素材目录： " + root.absolutePath, 11f))
        val scanStatus = label("正在扫描全部 WIL/WIX 素材文件……")
        content.addView(scanStatus)

        val entries = mutableListOf<Pair<File, File>>()
        val spinners = mutableListOf<android.widget.Spinner>()
        val wixSpinners = mutableListOf<android.widget.Spinner>()

        fun addBrowserPanel(role: String, title: String) {
            val panel = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(9), dp(8), dp(9), dp(9))
                background = GradientDrawable().apply {
                    setColor(0xff20221e.toInt())
                    cornerRadius = dp(7).toFloat()
                    setStroke(dp(1), 0xff77705c.toInt())
                }
            }
            content.addView(panel, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            panel.addView(label(title, 16f, 0xffffe3ad.toInt()))
            panel.addView(label("素材文件列表（可随时切换）", 11f))

            // Side-by-side paired selectors: WIX index on the left, WIL image data on the right.
            val pickerRow = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            val wixColumn = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
            val wilColumn = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
            wixColumn.addView(label("WIX 索引文件", 12f, 0xffe4d29f.toInt()))
            wilColumn.addView(label("WIL 图像文件", 12f, 0xffe4d29f.toInt()))
            val wixSpinner = android.widget.Spinner(this)
            val spinner = android.widget.Spinner(this)
            fun makePicker(target: android.widget.Spinner): android.widget.ArrayAdapter<String> {
                val a = object : android.widget.ArrayAdapter<String>(
                    this, android.R.layout.simple_spinner_item, mutableListOf<String>()
                ) {
                    private fun style(view: View): View {
                        (view as? TextView)?.apply {
                            setTextColor(Color.WHITE)
                            textSize = 12f
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                        }
                        return view
                    }
                    override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                        style(super.getView(position, convertView, parent))
                    override fun getDropDownView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                        style(super.getDropDownView(position, convertView, parent)).apply {
                            setBackgroundColor(0xff292b27.toInt())
                            setPadding(dp(10), dp(10), dp(10), dp(10))
                        }
                }
                a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                target.adapter = a
                target.isEnabled = false
                target.setPopupBackgroundDrawable(GradientDrawable().apply {
                    setColor(0xff292b27.toInt())
                    setStroke(dp(1), 0xff77705c.toInt())
                })
                return a
            }
            makePicker(wixSpinner)
            makePicker(spinner)
            wixSpinners.add(wixSpinner)
            spinners.add(spinner)
            wixColumn.addView(wixSpinner, android.widget.LinearLayout.LayoutParams(-1, dp(46)))
            wilColumn.addView(spinner, android.widget.LinearLayout.LayoutParams(-1, dp(46)))
            pickerRow.addView(wixColumn, android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) })
            pickerRow.addView(wilColumn, android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4) })
            panel.addView(pickerRow, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })

            val selectedLabel = label("WIL：尚未选择文件")
            panel.addView(selectedLabel)
            val wixInfoLabel = label("WIX：尚未选择索引文件", 11f, 0xffb9d5d0.toInt())
            panel.addView(wixInfoLabel)
            val wilInfoLabel = label("WIL：尚未读取文件信息", 11f, 0xffc6c0ae.toInt())
            panel.addView(wilInfoLabel)
            val countLabel = label("文件内素材数量：未读取")
            panel.addView(countLabel)
            val materialNameLabel = label("WIX 素材名称：尚未选择素材", 12f, Color.WHITE)
            panel.addView(materialNameLabel)
            val wixRecordsText = label("WIX 索引记录：选择文件后读取", 11f, Color.WHITE)
            val wixRecordsScroll = ScrollView(this).apply {
                setBackgroundColor(0xff171916.toInt())
                isFillViewport = false
            }
            wixRecordsScroll.addView(wixRecordsText, android.view.ViewGroup.LayoutParams(-1, -2))
            panel.addView(wixRecordsScroll, android.widget.LinearLayout.LayoutParams(-1, dp(150)).apply {
                topMargin = dp(4)
            })
            val preview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
            }
            panel.addView(preview, android.widget.LinearLayout.LayoutParams(-1, dp(190)).apply { topMargin = dp(5) })
            val status = label("选择文件后显示当前项；点击开始播放才会连续播放整个文件")
            panel.addView(status)

            val indexField = EditText(this).apply {
                setSingleLine(true)
                textSize = 13f
                setTextColor(Color.WHITE)
                setHintTextColor(0xffa9a9a0.toInt())
                setPadding(dp(8), 0, dp(8), 0)
                setBackgroundColor(0xff292b27.toInt())
                inputType = InputType.TYPE_CLASS_NUMBER
                hint = "素材编号"
                setText("0")
            }
            panel.addView(indexField, android.widget.LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(4) })

            var selectedPair: Pair<File, File>? = null
            var imageCount = 0
            var currentBitmapWidth = 0
            var currentBitmapHeight = 0
            var previewToken = 0
            var isPlaying = false
            var autoPlayTask: Runnable? = null
            lateinit var playButton: TextView
            lateinit var previewIndex: (Int) -> Unit
            lateinit var playButtonLabel: () -> Unit
            playButton = stoneButton("开始播放", {
                if (isPlaying) {
                    isPlaying = false
                    autoPlayTask?.let { flowHandler.removeCallbacks(it) }
                    autoPlayTask = null
                    playButtonLabel()
                    status.text = "已停止；点击开始播放可从当前编号继续"
                } else if (selectedPair == null || imageCount <= 0) {
                    status.text = "请先从文件列表选择一个素材文件"
                } else {
                    isPlaying = true
                    playButtonLabel()
                    previewIndex(indexField.text.toString().toIntOrNull() ?: 0)
                }
            })
            playButtonLabel = {
                playButton.text = if (isPlaying) "停止播放" else "开始播放"
            }

            fun stopAutoPlay() {
                autoPlayTask?.let { flowHandler.removeCallbacks(it) }
                autoPlayTask = null
            }

            fun scheduleNext() {
                stopAutoPlay()
                if (!isPlaying || imageCount <= 1 || selectedPair == null) return
                val current = indexField.text.toString().toIntOrNull() ?: 0
                if (current + 1 >= imageCount) {
                    isPlaying = false
                    playButtonLabel()
                    status.text = "当前文件全部 " + imageCount + " 项已播放完毕，已停止。"
                    return
                }
                val task = Runnable {
                    if (generation == flowGeneration && isPlaying && selectedPair != null) {
                        val next = (indexField.text.toString().toIntOrNull() ?: 0) + 1
                        previewIndex(next)
                    }
                }
                autoPlayTask = task
                flowHandler.postDelayed(task, 650L)
            }

            previewIndex = { requested ->
                val pair = selectedPair
                if (pair == null) {
                    status.text = "请先选择本位置的素材文件"
                } else if (imageCount <= 0) {
                    status.text = "正在读取文件索引……"
                } else {
                    val index = requested.coerceIn(0, imageCount - 1)
                    indexField.setText(index.toString())
                    materialNameLabel.text = "WIX 索引素材名：[" + index + "] " +
                        materialName(pair.first.name, index)
                    status.text = "正在播放 " + pair.first.name + " [" + index + "]"
                    val token = ++previewToken
                    stopAutoPlay()
                    wilDecodeExecutor.execute {
                        val bitmap = try {
                            val packed = nativeDecodeWilImage(pair.first.parentFile?.absolutePath ?: root.absolutePath,
                                pair.first.nameWithoutExtension, index)
                            if (packed != null && packed.size >= 3 && packed[0] > 0 && packed[1] > 0 &&
                                packed.size == 2 + packed[0] * packed[1]) {
                                Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888)
                            } else null
                        } catch (e: Exception) {
                            Log.e(TAG, "WIL preview failed: " + pair.first.name + "[" + index + "]", e)
                            null
                        }
                        runOnUiThread {
                            if (generation != flowGeneration || token != previewToken || !preview.isAttachedToWindow) return@runOnUiThread
                            if (bitmap != null) {
                                currentBitmapWidth = bitmap.width
                                currentBitmapHeight = bitmap.height
                                preview.setImageBitmap(bitmap)
                                status.text = pair.first.name + "  ·  素材 " + (index + 1) + "/" + imageCount +
                                    "  ·  " + bitmap.width + "×" + bitmap.height
                            } else {
                                currentBitmapWidth = 0
                                currentBitmapHeight = 0
                                preview.setImageDrawable(null)
                                status.text = "素材读取失败：" + pair.first.name + "，请检查文件或解析器兼容性"
                            }
                            scheduleNext()
                        }
                    }
                }
            }

            panel.addView(playButton, android.widget.LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(4) })
            val nav = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            nav.addView(stoneButton("上一项", { previewIndex((indexField.text.toString().toIntOrNull() ?: 0) - 1) }),
                android.widget.LinearLayout.LayoutParams(0, dp(38), 1f))
            nav.addView(stoneButton("播放此项", { previewIndex(indexField.text.toString().toIntOrNull() ?: 0) }),
                android.widget.LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(4) })
            nav.addView(stoneButton("下一项", { previewIndex((indexField.text.toString().toIntOrNull() ?: 0) + 1) }),
                android.widget.LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(4) })
            panel.addView(nav, android.widget.LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(4) })

            panel.addView(stoneButton("锁定此文件为本位置素材", {
                val pair = selectedPair
                if (pair == null || imageCount <= 0) {
                    status.text = "请先选择文件并成功读取素材数量"
                } else {
                    prefs.edit()
                        .putString(role + ".library", pair.first.nameWithoutExtension)
                        .putString(role + ".path", pair.first.absolutePath)
                        .putString(role + ".wixPath", File(pair.first.parentFile, pair.first.nameWithoutExtension + ".wix").absolutePath)
                        .putInt(role + ".imageCount", imageCount)
                        .putInt(role + ".selectedIndex", (indexField.text.toString().toIntOrNull() ?: 0).coerceIn(0, imageCount - 1))
                        .putInt(role + ".previewWidth", currentBitmapWidth)
                        .putInt(role + ".previewHeight", currentBitmapHeight)
                        .putLong(role + ".wilBytes", pair.first.length())
                        .putLong(role + ".wixBytes", File(pair.first.parentFile, pair.first.nameWithoutExtension + ".wix").length())
                        .putString(role + ".wixPath", File(pair.first.parentFile, pair.first.nameWithoutExtension + ".wix").absolutePath)
                        .putLong(role + ".lockedAt", System.currentTimeMillis())
                        .putBoolean(role + ".locked", true)
                        .apply()
                    status.text = "已锁定：" + pair.first.name + " → " + title
                    Log.i(TAG, "WIL library locked: role=" + role + " path=" + pair.first.absolutePath +
                        " count=" + imageCount)
                }
            }), android.widget.LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(5) })

            var syncingPickers = false
            wixSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (!syncingPickers && position in entries.indices && spinner.selectedItemPosition != position) {
                        syncingPickers = true
                        spinner.setSelection(position)
                        syncingPickers = false
                    }
                }
            }
            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {
                    stopAutoPlay()
                    selectedPair = null
                    imageCount = 0
                    previewToken++
                    preview.setImageDrawable(null)
                    selectedLabel.text = "尚未选择文件"
                    countLabel.text = "文件内素材数量：未读取"
                    status.text = "请选择素材文件"
                }

                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val pair = entries.getOrNull(position) ?: return
                    stopAutoPlay()
                    isPlaying = false
                    playButtonLabel()
                    selectedPair = pair
                    imageCount = 0
                    previewToken++
                    preview.setImageDrawable(null)
                    selectedLabel.text = "WIL：" + pair.first.relativeTo(root).invariantSeparatorsPath
                    syncingPickers = true
                    val pairPosition = entries.indexOf(pair)
                    if (pairPosition >= 0) {
                        if (wixSpinner.selectedItemPosition != pairPosition) wixSpinner.setSelection(pairPosition)
                    }
                    syncingPickers = false
                    val wixHeader = try { pair.second.inputStream().use { input ->
                        val bytes = ByteArray(32)
                        val read = input.read(bytes)
                        if (read > 0) bytes.take(read).joinToString(" ") { "%02X".format(it) } else "(空文件)"
                    } } catch (_: Exception) { "读取失败" }
                    val timeFormat = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                    wixInfoLabel.text = "WIX：${pair.second.name}\n路径：${pair.second.absolutePath}\n大小：${pair.second.length()} bytes · 修改：${timeFormat.format(java.util.Date(pair.second.lastModified()))}\n文件头(前32字节)：$wixHeader"
                    wilInfoLabel.text = "WIL：${pair.first.name}\n路径：${pair.first.absolutePath}\n大小：${pair.first.length()} bytes · 修改：${timeFormat.format(java.util.Date(pair.first.lastModified()))}"
                    countLabel.text = "正在读取文件内全部素材数量……"
                    status.text = "正在检查 " + pair.first.name
                    indexField.setText("0")
                    val requestedLibrary = pair.first.nameWithoutExtension
                    wixRecordsText.text = "正在解析 WIX 索引记录……"
                    wilDecodeExecutor.execute {
                        val recordInfo = try {
                            nativeGetWilIndexInfo(pair.first.parentFile?.absolutePath ?: root.absolutePath, requestedLibrary)
                        } catch (e: Exception) {
                            Log.e(TAG, "WIX index record read failed: " + requestedLibrary, e)
                            null
                        }
                        val count = try {
                            nativeGetWilImageCount(pair.first.parentFile?.absolutePath ?: root.absolutePath, requestedLibrary)
                        } catch (e: Exception) {
                            Log.e(TAG, "WIL index count failed: " + requestedLibrary, e)
                            0
                        }
                        runOnUiThread {
                            if (generation != flowGeneration || selectedPair != pair) return@runOnUiThread
                            wixRecordsText.text = if (recordInfo == null || recordInfo.isEmpty()) {
                                "WIX 索引记录解析失败：请检查 WIX/WIL 配对及文件格式。"
                            } else {
                                buildString {
                                    append("索引预览（最多显示 250 条）：").append(recordInfo.size / 7).append("  ·  每行：编号 / WIL偏移 / 宽 / 高 / 锚点X / 锚点Y / 记录长度\n")
                                    for (i in 0 until recordInfo.size / 7) {
                                        val p = i * 7
                                        val offset = recordInfo[p + 1].toLong() and 0xffffffffL
                                        val width = recordInfo[p + 2]
                                        val height = recordInfo[p + 3]
                                        val anchorX = recordInfo[p + 4]
                                        val anchorY = recordInfo[p + 5]
                                        append(String.format(java.util.Locale.US,
                                            "%05d  0x%08X  %4d×%-4d  锚点(%d,%d)  记录%d字节",
                                            recordInfo[p], offset, width, height, anchorX, anchorY, recordInfo[p + 6]))
                                        if (width <= 0 || height <= 0) append("  [空项/无效项]")
                                        append('\n')
                                    }
                                }
                            }
                            imageCount = count
                            countLabel.text = "文件内素材数量：" + count +
                                "（编号 0 至 " + (count - 1).coerceAtLeast(0) + "）"
                            if (count > 0) {
                                isPlaying = false
                                playButtonLabel()
                                previewIndex(0)
                                status.text = "已载入文件并显示第 1 项；点击“开始播放”自动播放此文件全部素材。"
                            } else {
                                isPlaying = false
                                playButtonLabel()
                                status.text = "文件索引读取失败或没有可解码素材"
                            }
                        }
                    }
                }
            }
        }

        addBrowserPanel("gate", "① 石门 / 登录 / 创建角色素材")
        addBrowserPanel("slab", "② 选区背景与界面面板素材")
        addBrowserPanel("button", "③ 选区 / 登录 / 创建角色按钮素材")

        wilDecodeExecutor.execute {
            val found = if (root.isDirectory) {
                root.walkTopDown()
                    .filter { it.isFile && it.extension.equals("wil", true) }
                    .mapNotNull { wil ->
                        val wix = wil.parentFile?.listFiles()?.firstOrNull {
                            it.isFile && it.name.equals(wil.nameWithoutExtension + ".wix", true)
                        }
                        // The user identifies the correct UI/character library manually.
                        // Do not guess from filenames: include every paired WIL/WIX file so
                        // unusual or numbered library names are never silently omitted.
                        if (wix != null) wil to wix else null
                    }
                    .sortedBy { it.first.relativeTo(root).invariantSeparatorsPath.lowercase() }
                    .toList()
            } else emptyList()

            runOnUiThread {
                if (generation != flowGeneration) return@runOnUiThread
                entries.clear()
                entries.addAll(found)
                scanStatus.text = if (root.isDirectory) {
                    "扫描完成：找到 " + found.size + " 个 WIL/WIX 配对文件。列表不按文件名猜测分类，请手动选择 UI 或人物素材文件。"
                } else {
                    "客户端资源目录不存在：" + root.absolutePath
                }
                if (found.isEmpty()) {
                    content.addView(label("没有找到可解析的 WIL/WIX 文件，请检查客户端目录和文件权限。", 12f, 0xffffb7a8.toInt()))
                } else {
                    spinners.forEachIndexed { index, spinner ->
                        @Suppress("UNCHECKED_CAST")
                        val itemAdapter = spinner.adapter as android.widget.ArrayAdapter<String>
                        itemAdapter.clear()
                        itemAdapter.addAll(found.map { it.first.relativeTo(root).invariantSeparatorsPath })
                        itemAdapter.notifyDataSetChanged()
                        val wixSpinner = wixSpinners.getOrNull(index)
                        if (wixSpinner != null) {
                            @Suppress("UNCHECKED_CAST")
                            val wixAdapter = wixSpinner.adapter as android.widget.ArrayAdapter<String>
                            wixAdapter.clear()
                            wixAdapter.addAll(found.map { it.second.relativeTo(root).invariantSeparatorsPath })
                            wixAdapter.notifyDataSetChanged()
                            wixSpinner.isEnabled = true
                            wixSpinner.setSelection(android.widget.AdapterView.INVALID_POSITION)
                        }
                        spinner.isEnabled = true
                        // Wait for an explicit user selection; do not decode all three panels on entry.
                        spinner.setSelection(android.widget.AdapterView.INVALID_POSITION)
                    }
                }
            }
        }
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
        @JvmStatic private external fun nativeGetWilIndexInfo(root: String, library: String): IntArray?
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
