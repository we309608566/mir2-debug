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
        showFlowScene("mainMenu")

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
    // Three independent WIL galleries. WIX is used internally by the native
    // decoder for index lookup, but is deliberately not exposed in the UI.
    private fun showResourceLocator(generation: Int) {
        val prefs = getSharedPreferences("mir2_resource_bindings", Context.MODE_PRIVATE)
        val root = File(Environment.getExternalStorageDirectory(), "mir2")
        val pageScroll = ScrollView(this)
        val content = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(18))
            setBackgroundColor(0xff10110f.toInt())
        }
        pageScroll.addView(content)
        flowLayer.addView(pageScroll, FrameLayout.LayoutParams(-1, -1))

        fun label(value: String, size: Float = 12f, color: Int = 0xffc6c0ae.toInt()) =
            TextView(this).apply { text = value; textSize = size; setTextColor(color) }

        content.addView(stoneButton("返回主菜单", { showFlowScene("mainMenu") }), android.widget.LinearLayout.LayoutParams(-1, dp(44)))
        content.addView(label("传奇客户端·WIL 素材相册", 19f, 0xffffe3ad.toInt()))
        content.addView(label("每组12张 · 手动上下滑动 · 自动滚动可调速 · 最多保留最近两组缩略图", 12f))
        content.addView(label("素材目录：" + root.absolutePath, 11f))
        val scanStatus = label("正在扫描 WIL 素材文件……")
        content.addView(scanStatus)

        val entries = mutableListOf<Pair<File, File>>()
        val roleSpinners = mutableMapOf<String, android.widget.Spinner>()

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
            panel.addView(label("选择本区域要浏览的 WIL 文件", 11f))

            val spinner = android.widget.Spinner(this)
            roleSpinners[role] = spinner
            val adapter = object : android.widget.ArrayAdapter<String>(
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
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            spinner.adapter = adapter
            spinner.isEnabled = false
            spinner.setPopupBackgroundDrawable(GradientDrawable().apply {
                setColor(0xff292b27.toInt())
                setStroke(dp(1), 0xff77705c.toInt())
            })
            panel.addView(spinner, android.widget.LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(3) })

            val selectedLabel = label("WIL：尚未选择文件")
            panel.addView(selectedLabel)
            val countLabel = label("素材数量：未读取")
            panel.addView(countLabel)
            val status = label("请选择文件；缩略图将在后台分批读取")
            panel.addView(status)

            val controlRow = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val autoButton = stoneButton("开始自动滚动", {})
            val speedSpinner = android.widget.Spinner(this)
            val speeds = listOf(0.5f, 1f, 2f, 3f, 5f)
            val speedLabels = listOf("0.5×", "1×", "2×", "3×", "5×")
            speedSpinner.adapter = android.widget.ArrayAdapter(
                this, android.R.layout.simple_spinner_dropdown_item, speedLabels
            )
            speedSpinner.setSelection(1)
            controlRow.addView(autoButton, android.widget.LinearLayout.LayoutParams(0, dp(40), 1f))
            controlRow.addView(speedSpinner, android.widget.LinearLayout.LayoutParams(dp(100), dp(40)).apply {
                marginStart = dp(6)
            })
            panel.addView(controlRow, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })

            val galleryScroll = ScrollView(this).apply {
                setBackgroundColor(0xff171916.toInt())
                isFillViewport = false
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            }
            val galleryContent = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(3), dp(3), dp(3), dp(3))
            }
            galleryScroll.addView(galleryContent)
            panel.addView(galleryScroll, android.widget.LinearLayout.LayoutParams(-1, dp(330)).apply {
                topMargin = dp(5)
            })

            val preview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
                contentDescription = "所选 WIL 素材预览"
            }
            panel.addView(preview, android.widget.LinearLayout.LayoutParams(-1, dp(190)).apply {
                topMargin = dp(6)
            })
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
            panel.addView(indexField, android.widget.LinearLayout.LayoutParams(-1, dp(38)).apply {
                topMargin = dp(5)
            })

            var selectedPair: Pair<File, File>? = null
            var imageCount = 0
            var currentPreviewBitmap: Bitmap? = null
            var currentBitmapWidth = 0
            var currentBitmapHeight = 0
            var previewToken = 0
            var galleryToken = 0
            var windowStartGroup = 0
            var isAutoScrolling = false
            var autoPausedByTouch = false
            var autoScrollTask: Runnable? = null
            var loadingPrevious = false
            var loadingNext = false
            // Require the user to leave the edge zone before another batch can trigger.
            // This prevents repeated onScroll callbacks at the same edge from queuing
            // every remaining group while the viewport is still at the bottom.
            var bottomTriggerArmed = true
            var topTriggerArmed = true
            lateinit var previewIndex: (Int) -> Unit

            fun stopAutoScroll() {
                autoScrollTask?.let { flowHandler.removeCallbacks(it) }
                autoScrollTask = null
                isAutoScrolling = false
                autoButton.text = "开始自动滚动"
            }

            fun scheduleAutoScroll() {
                autoScrollTask?.let { flowHandler.removeCallbacks(it) }
                if (!isAutoScrolling || autoPausedByTouch) return
                val task = Runnable {
                    if (generation != flowGeneration || !isAutoScrolling) return@Runnable
                    val speed = speeds.getOrElse(speedSpinner.selectedItemPosition) { 1f }
                    val delta = (dp(1) * speed).toInt().coerceAtLeast(1)
                    val before = galleryScroll.scrollY
                    galleryScroll.scrollBy(0, delta)
                    if (galleryScroll.scrollY == before &&
                        galleryContent.childCount >= ((imageCount + 11) / 12).coerceAtLeast(1)) {
                        stopAutoScroll()
                        status.text = "已自动浏览到文件末尾"
                        return@Runnable
                    }
                    scheduleAutoScroll()
                }
                autoScrollTask = task
                flowHandler.postDelayed(task, 32L)
            }

            fun releaseGroup(group: View) {
                if (group !is android.view.ViewGroup) return
                for (i in 0 until group.childCount) {
                    val child = group.getChildAt(i)
                    if (child is android.view.ViewGroup) {
                        for (j in 0 until child.childCount) {
                            val image = child.getChildAt(j) as? ImageView ?: continue
                            image.setImageDrawable(null)
                            (image.tag as? Bitmap)?.let { bitmap ->
                                if (!bitmap.isRecycled) bitmap.recycle()
                            }
                            image.tag = null
                        }
                    }
                }
            }

            fun releaseAllGroups() {
                for (i in 0 until galleryContent.childCount) {
                    releaseGroup(galleryContent.getChildAt(i))
                }
                galleryContent.removeAllViews()
            }

            fun decodeThumbnail(pair: Pair<File, File>, index: Int, token: Int, image: ImageView) {
                wilDecodeExecutor.execute {
                    var thumb: Bitmap? = null
                    try {
                        val packed = nativeDecodeWilImage(
                            pair.first.parentFile?.absolutePath ?: root.absolutePath,
                            pair.first.nameWithoutExtension, index
                        )
                        if (packed != null && packed.size >= 3 && packed[0] > 0 && packed[1] > 0 &&
                            packed.size.toLong() == 2L + packed[0].toLong() * packed[1].toLong()) {
                            val full = Bitmap.createBitmap(
                                packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888
                            )
                            val scale = min(1f, 112f / maxOf(full.width, full.height).toFloat())
                            thumb = if (scale < 1f) {
                                Bitmap.createScaledBitmap(
                                    full,
                                    (full.width * scale).toInt().coerceAtLeast(1),
                                    (full.height * scale).toInt().coerceAtLeast(1),
                                    true
                                ).also { if (it !== full) full.recycle() }
                            } else full
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "WIL thumbnail failed: " + pair.first.name + "[" + index + "]", e)
                    }
                    val result = thumb
                    runOnUiThread {
                        if (generation == flowGeneration && token == galleryToken &&
                            selectedPair == pair && image.isAttachedToWindow) {
                            if (result != null) {
                                image.tag = result
                                image.setBackgroundColor(0xff292b27.toInt())
                                image.setImageBitmap(result)
                            } else {
                                // Make a real decode failure visible instead of leaving
                                // an indistinguishable empty thumbnail that looks pending.
                                image.tag = null
                                image.setBackgroundColor(0xff5a2929.toInt())
                                image.setImageResource(android.R.drawable.ic_delete)
                                image.contentDescription = "素材 " + (index + 1) + " 解码失败"
                                Log.w(TAG, "WIL thumbnail decode returned no frame: " +
                                    pair.first.absolutePath + " index=" + index)
                            }
                        } else {
                            result?.let { if (!it.isRecycled) it.recycle() }
                        }
                    }
                }
            }

            fun addGroup(groupNumber: Int, atTop: Boolean) {
                val pair = selectedPair ?: return
                if (groupNumber < 0 || groupNumber * 12 >= imageCount) return
                val token = galleryToken
                val firstIndex = groupNumber * 12
                val lastIndex = min(imageCount - 1, firstIndex + 11)
                val group = android.widget.LinearLayout(this).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    tag = groupNumber
                }
                group.addView(label("素材 " + (firstIndex + 1) + "–" + (lastIndex + 1), 11f, 0xffe4d29f.toInt()))
                val grid = android.widget.GridLayout(this).apply {
                    columnCount = 3
                    useDefaultMargins = false
                    alignmentMode = android.widget.GridLayout.ALIGN_BOUNDS
                }
                for (index in firstIndex..lastIndex) {
                    val image = ImageView(this).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setBackgroundColor(0xff292b27.toInt())
                        contentDescription = "素材 " + (index + 1)
                        setPadding(dp(2), dp(2), dp(2), dp(2))
                        setOnClickListener { previewIndex(index) }
                    }
                    val lp = android.widget.GridLayout.LayoutParams().apply {
                        width = 0
                        height = dp(78)
                        columnSpec = android.widget.GridLayout.spec(
                            android.widget.GridLayout.UNDEFINED, 1f
                        )
                        setMargins(dp(2), dp(2), dp(2), dp(2))
                    }
                    grid.addView(image, lp)
                    decodeThumbnail(pair, index, token, image)
                }
                group.addView(grid, android.widget.LinearLayout.LayoutParams(-1, -2))
                val params = android.widget.LinearLayout.LayoutParams(-1, -2)
                params.topMargin = dp(3)
                if (atTop) galleryContent.addView(group, 0, params)
                else galleryContent.addView(group, params)
            }

            fun loadNextGroup() {
                if (loadingNext || selectedPair == null) return
                val next = windowStartGroup + galleryContent.childCount
                if (next * 12 >= imageCount) return
                loadingNext = true
                addGroup(next, false)
                if (galleryContent.childCount > 2) {
                    val old = galleryContent.getChildAt(0)
                    val oldHeight = old.height
                    releaseGroup(old)
                    galleryContent.removeViewAt(0)
                    windowStartGroup++
                    galleryScroll.post { galleryScroll.scrollTo(0, (galleryScroll.scrollY - oldHeight).coerceAtLeast(0)) }
                }
                loadingNext = false
            }

            fun loadPreviousGroup() {
                if (loadingPrevious || selectedPair == null || windowStartGroup <= 0) return
                loadingPrevious = true
                val oldY = galleryScroll.scrollY
                val previous = windowStartGroup - 1
                addGroup(previous, true)
                windowStartGroup = previous
                if (galleryContent.childCount > 2) {
                    val last = galleryContent.getChildAt(galleryContent.childCount - 1)
                    releaseGroup(last)
                    galleryContent.removeViewAt(galleryContent.childCount - 1)
                }
                galleryContent.post {
                    val addedHeight = galleryContent.getChildAt(0)?.height ?: dp(340)
                    galleryScroll.scrollTo(0, oldY + addedHeight)
                    loadingPrevious = false
                }
            }

            galleryScroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
                val nearTop = scrollY <= dp(8)
                val nearBottom = scrollY + galleryScroll.height >= galleryContent.height - dp(100)

                // Re-arm only after moving away from the corresponding edge.
                if (!nearBottom) bottomTriggerArmed = true
                if (!nearTop) topTriggerArmed = true

                if (nearTop && topTriggerArmed && windowStartGroup > 0) {
                    topTriggerArmed = false
                    loadPreviousGroup()
                } else if (nearBottom && bottomTriggerArmed) {
                    bottomTriggerArmed = false
                    loadNextGroup()
                }
            }
            galleryScroll.setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        autoPausedByTouch = isAutoScrolling
                        autoScrollTask?.let { flowHandler.removeCallbacks(it) }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                        if (autoPausedByTouch && isAutoScrolling) scheduleAutoScroll()
                        autoPausedByTouch = false
                    }
                }
                false
            }

            autoButton.setOnClickListener {
                if (isAutoScrolling) {
                    stopAutoScroll()
                } else if (imageCount > 0) {
                    isAutoScrolling = true
                    autoButton.text = "暂停自动滚动"
                    scheduleAutoScroll()
                } else {
                    status.text = "请先选择 WIL 文件"
                }
            }
            speedSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (isAutoScrolling && !autoPausedByTouch) scheduleAutoScroll()
                }
            }

            previewIndex = { requested ->
                val pair = selectedPair
                if (pair == null || imageCount <= 0) {
                    status.text = "请先选择本区域的 WIL 文件"
                } else {
                    val index = requested.coerceIn(0, imageCount - 1)
                    indexField.setText(index.toString())
                    status.text = "正在读取 " + pair.first.name + " · 素材 " + (index + 1) + "/" + imageCount
                    val token = ++previewToken
                    wilDecodeExecutor.execute {
                        val bitmap = try {
                            val packed = nativeDecodeWilImage(
                                pair.first.parentFile?.absolutePath ?: root.absolutePath,
                                pair.first.nameWithoutExtension, index
                            )
                            if (packed != null && packed.size >= 3 && packed[0] > 0 && packed[1] > 0 &&
                                packed.size.toLong() == 2L + packed[0].toLong() * packed[1].toLong()) {
                                Bitmap.createBitmap(
                                    packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888
                                )
                            } else null
                        } catch (e: Exception) {
                            Log.e(TAG, "WIL preview failed: " + pair.first.name + "[" + index + "]", e)
                            null
                        }
                        runOnUiThread {
                            if (generation != flowGeneration || token != previewToken ||
                                selectedPair != pair || !preview.isAttachedToWindow) {
                                bitmap?.let { if (!it.isRecycled) it.recycle() }
                                return@runOnUiThread
                            }
                            if (bitmap != null) {
                                preview.setImageBitmap(bitmap)
                                currentPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
                                currentPreviewBitmap = bitmap
                                currentBitmapWidth = bitmap.width
                                currentBitmapHeight = bitmap.height
                                status.text = pair.first.name + " · 素材 " + (index + 1) + "/" + imageCount +
                                    " · " + bitmap.width + "×" + bitmap.height
                            } else {
                                preview.setImageDrawable(null)
                                currentPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
                                currentPreviewBitmap = null
                                currentBitmapWidth = 0
                                currentBitmapHeight = 0
                                status.text = "素材读取失败：" + pair.first.name + "[" + index + "]，请检查资源文件或解析器"
                            }
                        }
                    }
                }
            }

            val nav = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            nav.addView(stoneButton("上一项", {
                previewIndex((indexField.text.toString().toIntOrNull() ?: 0) - 1)
            }), android.widget.LinearLayout.LayoutParams(0, dp(38), 1f))
            nav.addView(stoneButton("预览编号", {
                previewIndex(indexField.text.toString().toIntOrNull() ?: 0)
            }), android.widget.LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(4) })
            nav.addView(stoneButton("下一项", {
                previewIndex((indexField.text.toString().toIntOrNull() ?: 0) + 1)
            }), android.widget.LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(4) })
            panel.addView(nav, android.widget.LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(4) })

            panel.addView(stoneButton("锁定当前素材为本位置素材", {
                val pair = selectedPair
                if (pair == null || imageCount <= 0) {
                    status.text = "请先选择文件并成功读取素材数量"
                } else {
                    val index = (indexField.text.toString().toIntOrNull() ?: 0).coerceIn(0, imageCount - 1)
                    prefs.edit()
                        .putString("$role.library", pair.first.nameWithoutExtension)
                        .putString("$role.path", pair.first.absolutePath)
                        .putString("$role.wixPath", File(pair.first.parentFile, pair.first.nameWithoutExtension + ".wix").absolutePath)
                        .putInt("$role.imageCount", imageCount)
                        .putInt("$role.selectedIndex", index)
                        .putInt("$role.previewWidth", currentBitmapWidth)
                        .putInt("$role.previewHeight", currentBitmapHeight)
                        .putLong("$role.wilBytes", pair.first.length())
                        .putLong("$role.wixBytes", pair.second.length())
                        .putLong("$role.lockedAt", System.currentTimeMillis())
                        .putBoolean("$role.locked", true)
                        .apply()
                    status.text = "已锁定：" + pair.first.name + " · 素材 " + index + " → " + title
                    Log.i(TAG, "WIL gallery item locked: role=" + role + " path=" + pair.first.absolutePath +
                        " index=" + index + " count=" + imageCount)
                }
            }), android.widget.LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(5) })

            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {
                    stopAutoScroll()
                    selectedPair = null
                    imageCount = 0
                    galleryToken++
                    previewToken++
                    releaseAllGroups()
                    preview.setImageDrawable(null)
                    currentPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
                    currentPreviewBitmap = null
                    selectedLabel.text = "WIL：尚未选择文件"
                    countLabel.text = "素材数量：未读取"
                    status.text = "请选择 WIL 文件"
                }

                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val pair = entries.getOrNull(position) ?: return
                    stopAutoScroll()
                    selectedPair = pair
                    imageCount = 0
                    galleryToken++
                    previewToken++
                    windowStartGroup = 0
                    bottomTriggerArmed = true
                    topTriggerArmed = true
                    loadingNext = false
                    loadingPrevious = false
                    releaseAllGroups()
                    preview.setImageDrawable(null)
                    currentPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
                    currentPreviewBitmap = null
                    currentBitmapWidth = 0
                    currentBitmapHeight = 0
                    selectedLabel.text = "WIL：" + pair.first.relativeTo(root).invariantSeparatorsPath +
                        " · " + pair.first.length() + " bytes"
                    countLabel.text = "正在读取素材数量……"
                    status.text = "正在检查 " + pair.first.name
                    indexField.setText("0")
                    val requestedLibrary = pair.first.nameWithoutExtension
                    wilDecodeExecutor.execute {
                        val count = try {
                            nativeGetWilImageCount(pair.first.parentFile?.absolutePath ?: root.absolutePath, requestedLibrary)
                        } catch (e: Exception) {
                            Log.e(TAG, "WIL item count failed: " + requestedLibrary, e)
                            0
                        }
                        runOnUiThread {
                            if (generation != flowGeneration || selectedPair != pair) return@runOnUiThread
                            imageCount = count.coerceAtLeast(0)
                            countLabel.text = "素材数量：" + imageCount + " · 每组12张"
                            if (imageCount > 0) {
                                status.text = "已读取 " + pair.first.name +
                                    "，点击缩略图预览；可手动滚动或开启自动滚动"
                                addGroup(0, false)
                            } else {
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
                        } ?: wil.parentFile?.listFiles()?.firstOrNull {
                            it.isFile && it.name.equals(wil.nameWithoutExtension + ".WIX", true)
                        }
                        // WIX is retained only as an internal index companion for the decoder.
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
                    "扫描完成：找到 " + found.size + " 个可索引的 WIL 文件。"
                } else {
                    "客户端资源目录不存在：" + root.absolutePath
                }
                if (found.isEmpty()) {
                    content.addView(label("没有找到可解析的 WIL 文件，请检查客户端目录和文件权限。", 12f, 0xffffb7a8.toInt()))
                } else {
                    val displayNames = found.map { it.first.relativeTo(root).invariantSeparatorsPath }
                    roleSpinners.forEach { (role, view) ->
                        val itemAdapter = view.adapter as? android.widget.ArrayAdapter<String> ?: return@forEach
                        itemAdapter.clear()
                        itemAdapter.addAll(displayNames)
                        itemAdapter.notifyDataSetChanged()
                        view.isEnabled = true
                        // Preload the already-identified original client libraries.
                        // The gate gallery starts with ChrSel; both stone-slab and
                        // button galleries start with Prguse2. If absent, use the
                        // first available paired WIL/WIX library.
                        val preferred = when (role) {
                            "gate" -> "ChrSel"
                            "slab", "button" -> "Prguse2"
                            else -> ""
                        }
                        val preferredIndex = found.indexOfFirst {
                            it.first.nameWithoutExtension.equals(preferred, true)
                        }
                        view.setSelection(if (preferredIndex >= 0) preferredIndex else 0)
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

    // Main menu keeps the playable single-player entry separate from the
    // optional WIL asset inspection tool.
    private fun showMainMenu(generation: Int) {
        flowLayer.removeAllViews()
        flowLayer.setBackgroundColor(0xff10110f.toInt())
        val menu = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))
            background = GradientDrawable().apply {
                setColor(0xff171914.toInt())
                setStroke(dp(2), 0xff8c744d.toInt())
                cornerRadius = dp(10).toFloat()
            }
        }
        val title = TextView(this).apply {
            text = "东夷蛮荒"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xffffe3ad.toInt())
        }
        val subtitle = TextView(this).apply {
            text = "热血传奇 · Android 客户端"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xffc6c0ae.toInt())
        }
        menu.addView(title, android.widget.LinearLayout.LayoutParams(-1, -2))
        menu.addView(subtitle, android.widget.LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(7)
            bottomMargin = dp(30)
        })
        menu.addView(stoneButton("单机游戏", {
            if (generation == flowGeneration) showFlowScene("gate")
        }), android.widget.LinearLayout.LayoutParams(-1, dp(54)))
        menu.addView(stoneButton("素材预览", {
            if (generation == flowGeneration) showFlowScene("resourcePreview")
        }), android.widget.LinearLayout.LayoutParams(-1, dp(50)).apply {
            topMargin = dp(12)
        })
        val hint = TextView(this).apply {
            text = "素材预览为独立工具，不影响游戏流程"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(0xffaaa18f.toInt())
        }
        menu.addView(hint, android.widget.LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(18)
        })
        val wrapper = FrameLayout(this)
        wrapper.addView(menu, FrameLayout.LayoutParams(
            -1, -2, Gravity.CENTER
        ).apply {
            leftMargin = dp(24)
            rightMargin = dp(24)
        })
        flowLayer.addView(wrapper, FrameLayout.LayoutParams(-1, -1))
    }

    private fun showFlowScene(scene: String) {
        currentFlowScene = scene
        flowGeneration++
        val generation = flowGeneration
        flowHandler.removeCallbacksAndMessages(null)
        flowLayer.removeAllViews()
        flowLayer.visibility = View.VISIBLE
        flowLayer.setBackgroundColor(Color.BLACK)

        if (scene == "mainMenu") {
            showMainMenu(generation)
            return
        }
        if (scene == "gate") {
            showGateAnimation(generation)
            return
        }
        if (scene == "resourcePreview") {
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
