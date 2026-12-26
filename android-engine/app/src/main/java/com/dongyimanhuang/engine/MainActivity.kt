package com.dongyimanhuang.engine

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Movie
import android.os.SystemClock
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
    private var currentFlowScene = "mainMenu"
    private var resourcePermissionReady = false
    private val wilDecodeExecutor = Executors.newSingleThreadExecutor()
    private val wilBitmapCache = object : LinkedHashMap<String, Bitmap>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 8
    }
    private var activeWilArtwork: Pair<String, Int>? = null
    private var activeWilImageView: ImageView? = null
    private var activeWilArtworkGeneration = 0
    private var wilPickerRole = ""
    private val selectedWilLibraries = mutableMapOf<String, String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "东夷蛮荒 Android client ${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE})")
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

    private fun stoneButton(label: String, action: () -> Unit): TextView =
        stoneButton(label, action, true)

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
            val bitmap = try {
                val packed = nativeDecodeWilImage(root, request.first, request.second)
                if (packed != null && packed.size >= 3 &&
                    packed[0] in 1..8192 && packed[1] in 1..8192 &&
                    packed[0].toLong() * packed[1].toLong() <= 32L * 1024L * 1024L &&
                    packed.size.toLong() == 2L + packed[0].toLong() * packed[1].toLong()) {
                    Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888)
                } else {
                    if (packed != null) Log.e(TAG, "Rejected invalid preview WIL payload: " + request.first + "[" + request.second + "]")
                    null
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Preview WIL decode/bitmap failure: root=" + root + " library=" + request.first + " index=" + request.second, e)
                null
            }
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

    private fun loadWilInto(
        target: ImageView,
        library: String,
        imageIndex: Int,
        generation: Int,
        onLoaded: ((Bitmap) -> Unit)? = null
    ) {
        val key = library.lowercase() + ":" + imageIndex
        synchronized(wilBitmapCache) {
            wilBitmapCache[key]?.let { bitmap ->
                if (generation == flowGeneration && target.isAttachedToWindow) {
                    target.setImageBitmap(bitmap)
                    onLoaded?.invoke(bitmap)
                    Log.d(TAG, "WIL cache hit: $library[$imageIndex] ${bitmap.width}x${bitmap.height}")
                }
                return
            }
        }
        wilDecodeExecutor.execute {
            val root = Environment.getExternalStorageDirectory().absolutePath + "/mir2"
            val rootDir = File(root)
            val packed = try {
                nativeDecodeWilImage(root, library, imageIndex)
            } catch (e: Throwable) {
                Log.e(TAG, "WIL decode failure: root=$root library=$library index=$imageIndex", e)
                null
            }
            // Reject corrupt or implausibly large dimensions before allocating a Bitmap.
            // A malformed WIL header must never terminate the asynchronous loader thread.
            val bitmap = try {
                if (packed != null && packed.size >= 3 &&
                    packed[0] in 1..8192 && packed[1] in 1..8192 &&
                    packed[0].toLong() * packed[1].toLong() <= 32L * 1024L * 1024L &&
                    packed.size.toLong() == 2L + packed[0].toLong() * packed[1].toLong()) {
                    Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888)
                } else {
                    if (packed != null) Log.e(TAG, "Rejected invalid WIL bitmap payload: " + library + "[" + imageIndex + "], payload=" + packed.size + ", dimensions=" + packed.getOrNull(0) + "x" + packed.getOrNull(1))
                    null
                }
            } catch (e: Throwable) {
                Log.e(TAG, "WIL bitmap allocation failed: " + library + "[" + imageIndex + "]", e)
                null
            }
            if (bitmap != null) synchronized(wilBitmapCache) { wilBitmapCache[key] = bitmap }
            runOnUiThread {
                if (bitmap != null && generation == flowGeneration && target.isAttachedToWindow) {
                    target.setImageBitmap(bitmap)
                    onLoaded?.invoke(bitmap)
                    Log.i(TAG, "WIL frame decoded: rootExists=${rootDir.isDirectory} library=$library index=$imageIndex size=${bitmap.width}x${bitmap.height}")
                } else if (bitmap == null) {
                    Log.e(TAG, "WIL frame unavailable: rootExists=${rootDir.isDirectory} root=$root library=$library index=$imageIndex generation=$generation currentGeneration=$flowGeneration")
                } else {
                    Log.d(TAG, "Discarded stale WIL frame: $library[$imageIndex] generation=$generation current=$flowGeneration attached=${target.isAttachedToWindow}")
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
        // Official TLoginScene.PlayScene (CUSTOMLIBFILE=0):
        // background ChrSel[22], opening frames ChrSel[23..32], 300ms per frame.
        // Each frame is centered on the 800x600 canvas with the original +1/-23 offset.
        flowLayer.removeAllViews()
        flowLayer.setBackgroundColor(Color.BLACK)
        val viewport = FrameLayout(this)
        flowLayer.addView(viewport, FrameLayout.LayoutParams(-1, -1))

        fun placeArtwork(target: ImageView, bitmap: Bitmap, yOffset: Float) {
            val width = viewport.width
            val height = viewport.height
            if (width <= 0 || height <= 0) return
            val scale = min(width / 800f, height / 600f)
            val offsetX = (width - 800f * scale) / 2f
            val offsetY = (height - 600f * scale) / 2f
            val lp = FrameLayout.LayoutParams(
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1)
            )
            lp.leftMargin = (offsetX + (800f - bitmap.width) * scale / 2f + scale).toInt()
            lp.topMargin = (offsetY + (600f - bitmap.height) * scale / 2f + yOffset * scale).toInt()
            target.layoutParams = lp
        }

        val base = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY }
        viewport.addView(base)
        loadWilInto(base, "ChrSel", 22, generation) { bitmap ->
            placeArtwork(base, bitmap, 0f)
        }

        val gate = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY }
        viewport.addView(gate)
        var frame = 0
        val tick = object : Runnable {
            override fun run() {
                if (generation != flowGeneration || !gate.isAttachedToWindow) return
                val imageIndex = 23 + frame
                loadWilInto(gate, "ChrSel", imageIndex, generation) { bitmap ->
                    placeArtwork(gate, bitmap, -23f)
                }
                Log.d(TAG, "Official login door frame: ChrSel[$imageIndex] (${frame + 1}/10)")
                frame++
                if (frame < 10) {
                    flowHandler.postDelayed(this, 300L)
                } else {
                    flowHandler.postDelayed({
                        if (generation == flowGeneration) showFlowScene("character")
                    }, 300L)
                }
            }
        }
        flowHandler.postDelayed(tick, 300L)
        Log.i(TAG, "Official login door animation: ChrSel[22] + ChrSel[23..32], 10 frames, 300ms/frame")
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
    private fun findResourceDirectory(root: File, expectedName: String): File? {
        return try {
            if (!root.isDirectory || !root.canRead()) return null
            fun usable(candidate: File): Boolean =
                !java.nio.file.Files.isSymbolicLink(candidate.toPath()) &&
                    candidate.isDirectory && candidate.canRead()
            val direct = File(root, expectedName)
            if (usable(direct)) return direct
            // Android's filesystem is case-sensitive. Only inspect immediate
            // children for a case-insensitive fallback; never recurse through assets.
            val children = root.listFiles() ?: return null
            children.firstOrNull {
                it.name.equals(expectedName, true) && usable(it)
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot access resource directory $expectedName under ${root.absolutePath}", e)
            null
        } catch (e: java.io.IOException) {
            Log.e(TAG, "I/O error while resolving resource directory $expectedName", e)
            null
        }
    }

    private fun validateResourceDirectories(required: List<String>): Boolean {
        val root = File(Environment.getExternalStorageDirectory(), "mir2")
        val resolved = try {
            if (!root.isDirectory || !root.canRead()) emptyMap()
            else required.associateWith { findResourceDirectory(root, it) }
        } catch (e: SecurityException) {
            Log.e(TAG, "Resource root permission check failed: ${root.absolutePath}", e)
            emptyMap()
        }
        val missing = required.filter { resolved[it] == null }
        if (missing.isNotEmpty()) {
            val message = if (!root.isDirectory || !root.canRead()) "素材根目录不可访问：${root.absolutePath}"
                else "以下目录缺失、不可读或为符号链接：${missing.joinToString(", ")}"
            Log.e(TAG, message)
            android.app.AlertDialog.Builder(this)
                .setTitle("Mir2 资源目录检查")
                .setMessage(message + "\\n请确认目录为 mir2/Data、mir2/Map、mir2/Wav，并授予文件访问权限。")
                .setPositiveButton("确定", null)
                .show()
            return false
        }
        Log.i(TAG, "Resource directories validated: ${resolved.values.joinToString { it!!.absolutePath }}; no recursive pre-scan")
        return true
    }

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
        content.addView(label("五列缩略图 · 上滑切换下一批 · 点击图片放大 · 限制缓存防止内存持续增长", 12f))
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

            var currentGroup = 0
            var autoAdvancePending = false
            var renderBatch: ((Int) -> Unit)? = null
            val controlRow = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val previousBatchButton = stoneButton("上一批", { renderBatch?.invoke(currentGroup - 1) })
            val batchLabel = label("等待读取素材数量", 11f, 0xffffe3ad.toInt()).apply { gravity = Gravity.CENTER }
            val nextBatchButton = stoneButton("下一批", { renderBatch?.invoke(currentGroup + 1) })
            previousBatchButton.isEnabled = false
            nextBatchButton.isEnabled = false
            controlRow.addView(previousBatchButton, android.widget.LinearLayout.LayoutParams(0, dp(40), 1f))
            controlRow.addView(batchLabel, android.widget.LinearLayout.LayoutParams(0, dp(40), 1f))
            controlRow.addView(nextBatchButton, android.widget.LinearLayout.LayoutParams(0, dp(40), 1f))
            panel.addView(controlRow, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })

            val speedRow = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            speedRow.addView(label("素材显示速度", 12f), android.widget.LinearLayout.LayoutParams(0, dp(38), 1f))
            val displaySpeeds = listOf(0.5f, 1f, 2f, 3f, 5f)
            val displaySpeedLabels = listOf("0.5×", "1×", "2×", "3×", "5×")
            val displaySpeedSpinner = android.widget.Spinner(this).apply {
                setAdapter(android.widget.ArrayAdapter(
                    this@MainActivity, android.R.layout.simple_spinner_item, displaySpeedLabels
                ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) })
                setSelection(1)
            }
            speedRow.addView(displaySpeedSpinner, android.widget.LinearLayout.LayoutParams(dp(112), dp(38)))
            panel.addView(speedRow, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })

            // Five-column compact thumbnail batch; vertical swipe advances to the next batch.
            val galleryContent = android.widget.GridLayout(this).apply {
                columnCount = 5
                rowCount = 8
                useDefaultMargins = false
                alignmentMode = android.widget.GridLayout.ALIGN_BOUNDS
                setPadding(dp(2), dp(2), dp(2), dp(2))
                setBackgroundColor(0xff171916.toInt())
            }
            val thumbnailViews = ArrayList<ImageView>(40)
            for (slot in 0 until 40) {
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setBackgroundColor(0xff292b27.toInt())
                    contentDescription = "素材槽位 " + (slot + 1)
                    setPadding(dp(2), dp(2), dp(2), dp(2))
                }
                val lp = android.widget.GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(54)
                    columnSpec = android.widget.GridLayout.spec(slot % 5, 1f)
                    rowSpec = android.widget.GridLayout.spec(slot / 5, 1f)
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                }
                galleryContent.addView(image, lp)
                thumbnailViews.add(image)
            }
            val galleryScroll = ScrollView(this).apply {
                isFillViewport = true
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                addView(galleryContent, FrameLayout.LayoutParams(-1, -2))
            }
            panel.addView(galleryScroll, android.widget.LinearLayout.LayoutParams(-1, dp(470)).apply {
                topMargin = dp(5)
            })
            galleryScroll.setOnScrollChangeListener { view: View, _, scrollY, _, _ ->
                val child = (view as ScrollView).getChildAt(0) ?: return@setOnScrollChangeListener
                val atBottom = scrollY > dp(2) && scrollY + view.height >= child.height - dp(4)
                if (atBottom && nextBatchButton.isEnabled && !autoAdvancePending) {
                    autoAdvancePending = true
                    view.post {
                        renderBatch?.invoke(currentGroup + 1)
                        autoAdvancePending = false
                    }
                }
            }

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
            lateinit var previewIndex: (Int) -> Unit

            preview.setOnClickListener {
                val source = currentPreviewBitmap ?: return@setOnClickListener
                val enlargedBitmap = source.copy(Bitmap.Config.ARGB_8888, false)
                val enlarged = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageBitmap(enlargedBitmap)
                    contentDescription = "放大查看素材，点击关闭"
                }
                val overlay = FrameLayout(this).apply {
                    setBackgroundColor(0xee000000.toInt())
                    addView(enlarged, FrameLayout.LayoutParams(-1, -1))
                    setOnClickListener {
                        enlarged.setImageDrawable(null)
                        if (!enlargedBitmap.isRecycled) enlargedBitmap.recycle()
                        flowLayer.removeView(this)
                    }
                }
                flowLayer.addView(overlay, FrameLayout.LayoutParams(-1, -1))
            }

            fun releaseAllGroups() {
                galleryToken++
                thumbnailViews.forEach { image ->
                    image.setImageDrawable(null)
                    (image.tag as? Bitmap)?.let { if (!it.isRecycled) it.recycle() }
                    image.tag = null
                    image.setBackgroundColor(0xff292b27.toInt())
                    image.contentDescription = "空素材槽位"
                    image.setOnClickListener(null)
                }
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

            renderBatch = { requestedGroup ->
                val pair = selectedPair
                val totalGroups = (imageCount + 39) / 40
                if (pair == null || totalGroups <= 0) {
                    status.text = "请先选择 WIL 文件"
                } else if (requestedGroup in 0 until totalGroups) {
                    currentGroup = requestedGroup
                    galleryScroll.scrollTo(0, 0)
                    galleryToken++
                    val token = galleryToken
                    val displaySpeed = displaySpeeds.getOrElse(displaySpeedSpinner.selectedItemPosition) { 1f }
                    val itemDelayMs = (120f / displaySpeed).toLong().coerceAtLeast(1L)
                    thumbnailViews.forEachIndexed { slot, image ->
                        image.setImageDrawable(null)
                        (image.tag as? Bitmap)?.let { if (!it.isRecycled) it.recycle() }
                        image.tag = null
                        val index = currentGroup * 40 + slot
                        if (index < imageCount) {
                            image.setBackgroundColor(0xff292b27.toInt())
                            image.contentDescription = "素材 " + (index + 1) + " 等待显示"
                            image.setOnClickListener { previewIndex(index) }
                            // Stagger thumbnail decoding so the selected display multiplier
                            // visibly controls how quickly this batch appears.
                            flowHandler.postDelayed({
                                if (generation == flowGeneration && token == galleryToken &&
                                    selectedPair == pair && image.isAttachedToWindow) {
                                    decodeThumbnail(pair, index, token, image)
                                }
                            }, slot * itemDelayMs)
                        } else {
                            image.setBackgroundColor(0xff171916.toInt())
                            image.contentDescription = "空素材槽位"
                            image.setOnClickListener(null)
                        }
                    }
                    val first = currentGroup * 40 + 1
                    val last = min(imageCount, first + 39)
                    batchLabel.text = "第 ${currentGroup + 1}/$totalGroups 批"
                    previousBatchButton.isEnabled = currentGroup > 0
                    nextBatchButton.isEnabled = currentGroup < totalGroups - 1
                    status.text = "正在加载素材 $first–$last，共 $imageCount 个；上滑到本批底部可继续加载"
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

            // Removed the four bottom navigation/lock buttons; tap a thumbnail to preview it.

            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {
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
                    batchLabel.text = "等待读取素材数量"
                    status.text = "请选择 WIL 文件"
                }

                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    val pair = entries.getOrNull(position) ?: return
                    selectedPair = pair
                    imageCount = 0
                    galleryToken++
                    previewToken++
                    currentGroup = 0
                    releaseAllGroups()
                    preview.setImageDrawable(null)
                    currentPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
                    currentPreviewBitmap = null
                    currentBitmapWidth = 0
                    currentBitmapHeight = 0
                    selectedLabel.text = "WIL：" + pair.first.relativeTo(root).invariantSeparatorsPath +
                        " · WIL " + pair.first.length() + " B · WIX " + pair.second.length() + " B"
                    countLabel.text = "正在校验同名 WIX/WIL 文件……"
                    batchLabel.text = "正在读取"
                    status.text = "检查文件头、索引数量和帧偏移"
                    indexField.setText("0")
                    val requestedLibrary = pair.first.nameWithoutExtension
                    if (pair.first.length() <= 0L || pair.second.length() <= 0L) {
                        countLabel.text = "素材数量：无法读取"
                        batchLabel.text = "文件为空"
                        status.text = if (pair.first.length() <= 0L) {
                            "WIL 文件为空（0 bytes），请先补齐客户端资源"
                        } else {
                            "WIX 索引文件为空（0 bytes），无法定位 WIL 帧"
                        }
                        return
                    }
                    wilDecodeExecutor.execute {
                        val count = try {
                            nativeGetWilImageCount(pair.first.parentFile?.absolutePath ?: root.absolutePath, requestedLibrary)
                        } catch (e: Exception) {
                            Log.e(TAG, "WIL/WIX pair validation failed: " + requestedLibrary, e)
                            0
                        }
                        val indexInfo = if (count > 0) try {
                            nativeGetWilIndexInfo(pair.first.parentFile?.absolutePath ?: root.absolutePath, requestedLibrary)
                        } catch (e: Exception) {
                            Log.e(TAG, "WIX index diagnostic failed: " + requestedLibrary, e)
                            null
                        } else null
                        val inspected = (indexInfo?.size ?: 0) / 7
                        var validFrameHeaders = 0
                        if (indexInfo != null) {
                            for (row in 0 until inspected) {
                                val base = row * 7
                                if (indexInfo[base + 2] > 0 && indexInfo[base + 3] > 0) validFrameHeaders++
                            }
                        }
                        runOnUiThread {
                            if (generation != flowGeneration || selectedPair != pair) return@runOnUiThread
                            imageCount = count.coerceAtLeast(0)
                            countLabel.text = "WIX 索引：" + imageCount + " · 每屏40张（8排）"
                            if (imageCount > 0) {
                                renderBatch?.invoke(0)
                                status.text = "配对校验通过 · WIL " + pair.first.length() + " B / WIX " +
                                    pair.second.length() + " B · 抽查前" + inspected + "项，帧头有效 " +
                                    validFrameHeaders + " 项；逐帧解码失败会标红"
                            } else {
                                batchLabel.text = "配对校验失败"
                                status.text = "WIX/WIL 头标识、索引数量、偏移或帧结构校验未通过；请查看文件大小与日志"
                            }
                        }
                    }
                }
            }
        }

        addBrowserPanel("prguse", "Prguse.wil / Prguse.wix · 登录与界面 UI 素材")

        wilDecodeExecutor.execute {
            val dataDir = findResourceDirectory(root, "Data")
            val found = try {
                val files = dataDir?.listFiles()?.filter { file ->
                    try {
                        !java.nio.file.Files.isSymbolicLink(file.toPath()) &&
                            file.isFile && file.length() > 0L
                    } catch (_: SecurityException) { false }
                } ?: emptyList()
                val byName = files.associateBy { it.name.lowercase() }
                files.filter { it.extension.equals("wil", true) }
                    .mapNotNull { wil ->
                        val wix = byName[(wil.nameWithoutExtension + ".wix").lowercase()]
                        // WIX contains at least its fixed header; reject empty/truncated
                        // pairs here so one malformed entry never reaches the gallery.
                        if (wix != null && wix.isFile && wix.length() >= 48L) wil to wix else null
                    }
                    .sortedBy { it.first.name.lowercase() }
            } catch (e: SecurityException) {
                Log.e(TAG, "Cannot enumerate /mir2/Data; preview scan stopped safely", e)
                emptyList()
            }

            runOnUiThread {
                if (generation != flowGeneration) return@runOnUiThread
                entries.clear()
                entries.addAll(found)
                scanStatus.text = if (dataDir?.isDirectory == true) {
                    "Data 目录扫描完成：找到 " + found.size + " 个有效 WIL/WIX 配对；未递归扫描其他目录。"
                } else {
                    "资源目录不存在或不可读：" + File(root, "Data").absolutePath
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
                        // The UI preview is anchored to the Prguse.wil / Prguse.wix pair.
                        val preferred = "Prguse"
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
        val dataDir = findResourceDirectory(root, "Data")
        val selectedWil = try {
            dataDir?.listFiles()?.firstOrNull { it.isFile && it.name.equals(name, true) }
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot inspect /mir2/Data for selected WIL: $name", e)
            null
        }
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

    // Four-entry launcher menu. All artwork and hitboxes share the original
    // 800x600 logical viewport; button bounds come from the decoded WIL frames.
    private fun showMainMenu(generation: Int) {
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        flowLayer.removeAllViews()
        flowLayer.setBackgroundColor(Color.rgb(12, 13, 12))

        val background = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "东夷蛮荒启动首页"
        }
        flowLayer.addView(background, FrameLayout.LayoutParams(-1, -1))
        loadWilInto(background, "Prguse", 83, generation)

        val shade = View(this).apply { setBackgroundColor(0x88000000.toInt()) }
        flowLayer.addView(shade, FrameLayout.LayoutParams(-1, -1))
        val content = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        flowLayer.addView(content, FrameLayout.LayoutParams(-1, -1))
        val title = TextView(this).apply {
            text = "東夷蠻荒"
            gravity = Gravity.CENTER
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xffffe2ad.toInt())
            setShadowLayer(dp(3).toFloat(), 0f, dp(2).toFloat(), Color.BLACK)
        }
        content.addView(title, android.widget.LinearLayout.LayoutParams(-1, dp(72)))
        content.addView(stoneButton("单机游戏") {
            if (generation == flowGeneration && validateResourceDirectories(listOf("Data", "Map", "Wav"))) {
                requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                showFlowScene("login")
            }
        }, android.widget.LinearLayout.LayoutParams(dp(240), dp(58)).apply { topMargin = dp(34) })
        content.addView(stoneButton("素材预览") {
            if (generation == flowGeneration && validateResourceDirectories(listOf("Data"))) {
                showFlowScene("resourcePreview")
            }
        }, android.widget.LinearLayout.LayoutParams(dp(240), dp(58)).apply { topMargin = dp(18) })
        Log.i(TAG, "Launcher menu ready: portrait, independent Single Player and Resource Preview entries")
    }

    private fun showMockLoginScene(generation: Int) {
        // Official Delphi layout: WChrSel[22] background and centered WMainImages[60] dialog.
        // Input anchors are copied from TLoginScene.OpenScene (800x600 logical canvas).
        // Bottom layer: user-provided looping siege GIF, full-screen CENTER_CROP.
        // Keep the original 800x600 WIL login artwork and all controls above it.
        val siegeGif = File(Environment.getExternalStorageDirectory(), "mir2/login_background.gif")
        flowLayer.addView(
            LoopingGifBackgroundView(this, siegeGif),
            0,
            FrameLayout.LayoutParams(-1, -1)
        )
        Log.i(TAG, "Login bottom GIF background: path=${siegeGif.absolutePath} exists=${siegeGif.isFile}")

        // One shared 800x600 logical viewport for BOTH middle artwork and top controls.
        // The viewport itself is uniformly scaled and centered inside the physical display.
        val logicalViewport = FrameLayout(this)
        val viewportParams = FrameLayout.LayoutParams(800, 600)
        flowLayer.addView(logicalViewport, viewportParams)
        fun layoutLogicalViewport() {
            val availableWidth = flowLayer.width
            val availableHeight = flowLayer.height
            if (availableWidth <= 0 || availableHeight <= 0) return
            val scale = min(availableWidth / 800f, availableHeight / 600f)
            logicalViewport.pivotX = 0f
            logicalViewport.pivotY = 0f
            logicalViewport.scaleX = scale
            logicalViewport.scaleY = scale
            val lp = logicalViewport.layoutParams as FrameLayout.LayoutParams
            lp.leftMargin = ((availableWidth - 800f * scale) / 2f).toInt()
            lp.topMargin = ((availableHeight - 600f * scale) / 2f).toInt()
            logicalViewport.layoutParams = lp
            Log.d(TAG, "Login logical viewport: device=${availableWidth}x${availableHeight} scale=$scale offset=(${lp.leftMargin},${lp.topMargin}) logical=800x600")
        }
        flowLayer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layoutLogicalViewport() }
        flowLayer.post { layoutLogicalViewport() }

        // Original Delphi TLoginScene.PlayScene draws WChrSel.Images[22]
        // at the top-left of the centered 800x600 logical screen area.
        // Preserve the decoded bitmap's native dimensions; do not stretch it to 800x600.
        val background = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            contentDescription = "原版登录背景 WChrSel[22]"
            setBackgroundColor(Color.TRANSPARENT)
        }
        logicalViewport.addView(background)
        loadWilInto(background, "ChrSel", 22, generation) { bitmap ->
            val lp = FrameLayout.LayoutParams(bitmap.width, bitmap.height)
            lp.leftMargin = 0
            lp.topMargin = 0
            background.layoutParams = lp
            Log.i(TAG, "Original login background WChrSel[22]: size=${bitmap.width}x${bitmap.height}, logicalPos=(0,0)")
        }

        // Original FState.pas centers WMainImages[60] by its ACTUAL decoded width/height.
        // The panel is not a 800x600 bitmap and must never be scaled to fill that canvas.
        val panel = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            contentDescription = "原版登录对话框 WMainImages[60]"
        }
        logicalViewport.addView(panel)
        loadWilInto(panel, "Prguse", 60, generation) { bitmap ->
            val lp = FrameLayout.LayoutParams(bitmap.width, bitmap.height)
            lp.leftMargin = ((800 - bitmap.width) / 2)
            lp.topMargin = ((600 - bitmap.height) / 2)
            panel.layoutParams = lp
            Log.i(TAG, "Original login panel WMainImages[60]: size=${bitmap.width}x${bitmap.height}, logicalPos=(${lp.leftMargin},${lp.topMargin})")
        }

        // Top layer uses the exact same logical coordinate system; no second scaling math.
        val controls = FrameLayout(this)
        logicalViewport.addView(controls, FrameLayout.LayoutParams(800, 600))

        val account = EditText(this).apply {
            setText("test001")
            hint = "账号"
            setSingleLine(true)
            textSize = 12f
            setTextColor(Color.WHITE)
            setHintTextColor(0xffb8b0a0.toInt())
            setPadding(0, 0, 0, 0)
            setBackground(null)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val password = EditText(this).apply {
            setText("123456")
            hint = "密码"
            setSingleLine(true)
            textSize = 12f
            setTextColor(Color.WHITE)
            setHintTextColor(0xffb8b0a0.toInt())
            setPadding(0, 0, 0, 0)
            setBackground(null)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        controls.addView(account)
        controls.addView(password)
        val relayoutActions = mutableListOf<() -> Unit>()

        fun place(view: View, x: Float, y: Float, w: Float, h: Float) {
            if (controls.width <= 0 || controls.height <= 0) return
            val lp = (view.layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(1, 1)
            lp.width = w.toInt().coerceAtLeast(1)
            lp.height = h.toInt().coerceAtLeast(1)
            lp.leftMargin = x.toInt()
            lp.topMargin = y.toInt()
            view.layoutParams = lp
        }
        fun layoutFields() {
            // Original source: cx=400, cy=300; account=(350,258), password=(350,290).
            place(account, 350f, 258f, 112f, 16f)
            place(password, 350f, 290f, 112f, 16f)
        }
        controls.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            layoutFields()
            relayoutActions.toList().forEach { it() }
        }
        controls.post { layoutFields() }

        fun addOfficialButton(frame: Int, x: Int, y: Int, label: String, action: () -> Unit) {
            val hit = AlphaHitFrameLayout(this).apply {
                isClickable = true
                isFocusable = true
                contentDescription = label
                setOnClickListener { if (generation == flowGeneration) action() }
            }
            val art = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                isClickable = false
                contentDescription = "官方登录按钮素材 Prguse[$frame]"
            }
            hit.addView(art, FrameLayout.LayoutParams(-1, -1))
            controls.addView(hit)
            loadWilInto(art, "Prguse", frame, generation) { bitmap ->
                hit.hitBitmap = bitmap
                val relayout = {
                    place(hit, x.toFloat(), y.toFloat(), bitmap.width.toFloat(), bitmap.height.toFloat())
                }
                relayoutActions.add(relayout)
                relayout()
            }
        }

        val submit = {
            val user = account.text.toString().trim().lowercase()
            val pass = password.text.toString()
            when {
                user.isEmpty() -> account.error = "请输入账号"
                pass.isEmpty() -> password.error = "请输入密码"
                user != "test001" -> account.error = "账号不存在（本地模拟数据）"
                pass != "123456" -> password.error = "密码错误"
                else -> {
                    MockLocalServer.authenticatedAccount = user
                    Log.i(TAG, "Mock login success: account=$user; transition=login->region")
                    showFlowScene("region")
                }
            }
        }

        // Delphi button positions are relative to the centered dialog image.
        loadWilInto(panel, "Prguse", 60, generation) { bitmap ->
            // Exact FState.pas offsets relative to the centered DLogin panel.
            val panelLeft = (800 - bitmap.width) / 2
            val panelTop = (600 - bitmap.height) / 2
            addOfficialButton(62, panelLeft + 169, panelTop + 163, "确定", submit)
            addOfficialButton(61, panelLeft + 25, panelTop + 207, "新用户") {
                showFlowScene("register")
            }
            addOfficialButton(53, panelLeft + 130, panelTop + 207, "修改密码") {
                android.widget.Toast.makeText(this, "本地模拟模式暂不提供修改密码", android.widget.Toast.LENGTH_SHORT).show()
            }
            addOfficialButton(64, panelLeft + 252, panelTop + 28, "关闭") {
                requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                showFlowScene("mainMenu")
            }
            Log.i(TAG, "Original login button anchors: 62=(169,163), 61=(25,207), 53=(130,207), 64=(252,28) relative to panel origin")
        }
        Log.i(TAG, "Login scene uses original WChrSel[22], WMainImages[60,61,62,53,64] and 800x600 logical input anchors")
    }

    private object MockLocalServer {
        const val SERVER_NAME = "单机六区"
        const val SERVER_STATUS = "正常"
        val characters = listOf("测试战士")
        var authenticatedAccount: String? = null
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

        // Match the reference Delphi scene composition:
        // the server-selection scene consists of the centered WMainImages[160]
        // dialog plus its six WMainImages[161..166] buttons and close control.
        // It has NO full-screen ChrSel[22] background. ChrSel[22] belongs to
        // the login/gate sequence; drawing it here caused an unrelated layer
        // to be inserted underneath the selection dialog.
        val characterScene = scene == "character" || scene == "createCharacter"
        if (characterScene) {
            val characterBackground = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
                contentDescription = "官方角色选择背景 Prguse[65]"
            }
            flowLayer.addView(characterBackground, FrameLayout.LayoutParams(-1, -1))
            loadWilInto(characterBackground, "Prguse", 65, generation)
        }

        if (scene == "character") {
            val controls = FrameLayout(this)
            flowLayer.addView(controls, FrameLayout.LayoutParams(-1, -1))
            // The mock account supplies one valid warrior in the first slot.
            // The original client initializes slot 0 as the selected character.
            var selectedCharacterIndex = 0
            data class CharacterButton(val label: String, val image: Int, val x: Int, val y: Int, val action: () -> Unit)
            val characterButtons = listOf(
                CharacterButton("左侧选择", 66, 133, 453) {
                    if (MockLocalServer.characters.isNotEmpty()) {
                        selectedCharacterIndex = 0
                        Log.i(TAG, "Character selected: ${MockLocalServer.characters[0]} slot=0")
                    }
                },
                CharacterButton("右侧选择", 67, 685, 454) {
                    if (MockLocalServer.characters.size > 1) selectedCharacterIndex = 1
                },
                CharacterButton("开始", 68, 385, 456) {
                    if (selectedCharacterIndex >= 0) {
                        Log.i(TAG, "Start selected character: ${MockLocalServer.characters[selectedCharacterIndex]}; transition=character->game")
                        showGameScene()
                    } else {
                        android.widget.Toast.makeText(this, "请先选择角色", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                CharacterButton("创建人物", 69, 348, 486) { showFlowScene("createCharacter") },
                CharacterButton("删除人物", 70, 347, 506) {
                    android.widget.Toast.makeText(this, "删除角色需要先取得角色列表", android.widget.Toast.LENGTH_SHORT).show()
                },
                CharacterButton("退出", 72, 379, 547) { showFlowScene("mainMenu") }
            )
            val sizes = java.util.IdentityHashMap<View, Pair<Int, Int>>()
            val buttons = mutableListOf<Triple<AlphaHitFrameLayout, CharacterButton, ImageView>>()
            fun layoutCharacterButtons() {
                val width = controls.width
                val height = controls.height
                if (width <= 0 || height <= 0) return
                val scale = min(width / 800f, height / 600f)
                val offsetX = (width - 800f * scale) / 2f
                val offsetY = (height - 600f * scale) / 2f
                buttons.forEach { (button, spec, _) ->
                    val size = sizes[button] ?: (48 to 24)
                    val lp = FrameLayout.LayoutParams(
                        (size.first * scale).toInt().coerceAtLeast(1),
                        (size.second * scale).toInt().coerceAtLeast(1)
                    )
                    lp.leftMargin = (offsetX + spec.x * scale).toInt()
                    lp.topMargin = (offsetY + spec.y * scale).toInt()
                    button.layoutParams = lp
                }
            }

            // Original TSelectChrScene.PlayScene: male warrior idle frames
            // ChrSel[40..55], rendered at logical (71,52) on the 800x600 canvas.
            val characterSprite = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "官方战士角色动画 ChrSel[40..55]"
            }
            controls.addView(characterSprite, 0)
            var characterFrame = 0
            var characterBitmap: Bitmap? = null
            fun layoutCharacterSprite() {
                val bitmap = characterBitmap ?: return
                val width = controls.width
                val height = controls.height
                if (width <= 0 || height <= 0) return
                val scale = min(width / 800f, height / 600f)
                val offsetX = (width - 800f * scale) / 2f
                val offsetY = (height - 600f * scale) / 2f
                val lp = FrameLayout.LayoutParams(
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1)
                )
                lp.leftMargin = (offsetX + 71f * scale).toInt()
                lp.topMargin = (offsetY + 52f * scale).toInt()
                characterSprite.layoutParams = lp
            }
            fun loadCharacterFrame(index: Int) {
                loadWilInto(characterSprite, "ChrSel", index, generation) { bitmap ->
                    characterBitmap = bitmap
                    layoutCharacterSprite()
                }
            }
            loadCharacterFrame(40)
            val characterAnimation = object : Runnable {
                override fun run() {
                    if (generation != flowGeneration || !characterSprite.isAttachedToWindow) return
                    characterFrame = (characterFrame + 1) % 16
                    loadCharacterFrame(40 + characterFrame)
                    flowHandler.postDelayed(this, 300L)
                }
            }
            flowHandler.postDelayed(characterAnimation, 300L)

            // Official character name, level and job text anchors for slot 0.
            fun addCharacterInfo(text: String, x: Int, y: Int) {
                val info = TextView(this).apply {
                    this.text = text
                    textSize = 12f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                    setShadowLayer(dp(1).toFloat(), 1f, 1f, Color.BLACK)
                    isClickable = false
                }
                controls.addView(info)
                fun layoutInfo() {
                    val width = controls.width
                    val height = controls.height
                    if (width <= 0 || height <= 0) return
                    val scale = min(width / 800f, height / 600f)
                    val offsetX = (width - 800f * scale) / 2f
                    val offsetY = (height - 600f * scale) / 2f
                    val lp = FrameLayout.LayoutParams(
                        (100f * scale).toInt().coerceAtLeast(1),
                        (20f * scale).toInt().coerceAtLeast(1)
                    )
                    lp.leftMargin = (offsetX + x * scale).toInt()
                    lp.topMargin = (offsetY + y * scale).toInt()
                    info.layoutParams = lp
                    info.textSize = 12f * scale
                }
                controls.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layoutInfo() }
                controls.post { layoutInfo() }
            }
            addCharacterInfo(MockLocalServer.characters.firstOrNull() ?: "", 117, 493)
            addCharacterInfo("1", 117, 522)
            addCharacterInfo("战士", 117, 552)
            characterButtons.forEach { spec ->
                val button = AlphaHitFrameLayout(this).apply {
                    isClickable = true
                    isFocusable = true
                    contentDescription = spec.label
                    setOnClickListener { if (generation == flowGeneration) spec.action() }
                }
                val artwork = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    contentDescription = "官方角色选择按钮 ${spec.image}"
                }
                button.addView(artwork, FrameLayout.LayoutParams(-1, -1))
                controls.addView(button)
                buttons.add(Triple(button, spec, artwork))
                loadWilInto(artwork, "Prguse", spec.image, generation) { bitmap ->
                    button.hitBitmap = bitmap
                    sizes[button] = bitmap.width to bitmap.height
                    controls.post { layoutCharacterButtons() }
                }
            }
            controls.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                layoutCharacterButtons()
                layoutCharacterSprite()
            }
            Log.i(TAG, "Character selection controls: Prguse[66,67,68,69,70,72], official 800x600 coordinates, alpha-mask hit tests")
        }

        if (scene == "region") {
            // Original FState.pas: WMainImages[160] panel and server frames
            // 161..166 at the original 800x600 logical coordinates.
            val controls = FrameLayout(this)
            flowLayer.addView(controls, FrameLayout.LayoutParams(-1, -1))
            val decodedSizes = java.util.IdentityHashMap<View, Pair<Int, Int>>()

            data class RegionButton(
                val label: String, val frame: Int, val x: Int, val y: Int,
                val action: () -> Unit
            )
            val buttons = mutableListOf<Triple<AlphaHitFrameLayout, RegionButton, ImageView>>()
            val regionButtons = listOf(
                RegionButton("单机一区", 161, 134, 102) {
                    Log.i(TAG, "Mock server selected: ${MockLocalServer.SERVER_NAME} / frame=161 / transition=region->character")
                    showFlowScene("gate")
                },
                RegionButton("单机二区", 162, 236, 101) {
                    Log.i(TAG, "Mock server selected: ${MockLocalServer.SERVER_NAME} / frame=162 / status=${MockLocalServer.SERVER_STATUS}")
                    showFlowScene("gate")
                },
                RegionButton("单机三区", 163, 87, 190) {
                    Log.i(TAG, "Region selected: local-single-player / frame=163")
                    showFlowScene("gate")
                },
                RegionButton("单机四区", 164, 280, 190) {
                    Log.i(TAG, "Region selected: local-single-player / frame=164")
                    showFlowScene("gate")
                },
                RegionButton("单机五区", 165, 134, 280) {
                    Log.i(TAG, "Region selected: local-single-player / frame=165")
                    showFlowScene("gate")
                },
                RegionButton("单机六区", 166, 236, 280) {
                    Log.i(TAG, "Region selected: local-single-player / frame=166")
                    showFlowScene("gate")
                },
                RegionButton("返回", 64, 448, 33) {
                    Log.i(TAG, "Region selection returned to main menu")
                    showFlowScene("mainMenu")
                }
            )

            val serverStonePanel = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "官方选区石质面板"
            }
            controls.addView(serverStonePanel)

            fun layoutRegionViewport() {
                val width = controls.width
                val height = controls.height
                if (width <= 0 || height <= 0) return
                val scale = min(width / 800f, height / 600f)
                val offsetX = (width - 800f * scale) / 2f
                val offsetY = (height - 600f * scale) / 2f
                fun place(view: View, x: Float, y: Float, w: Float, h: Float) {
                    val lp = (view.layoutParams as? FrameLayout.LayoutParams)
                        ?: FrameLayout.LayoutParams(1, 1)
                    lp.width = (w * scale).toInt().coerceAtLeast(1)
                    lp.height = (h * scale).toInt().coerceAtLeast(1)
                    lp.leftMargin = (offsetX + x * scale).toInt()
                    lp.topMargin = (offsetY + y * scale).toInt()
                    view.layoutParams = lp
                }
                val panelSize = decodedSizes[serverStonePanel] ?: (376 to 485)
                place(serverStonePanel,
                    (800 - panelSize.first) / 2f,
                    (600 - panelSize.second) / 2f,
                    panelSize.first.toFloat(), panelSize.second.toFloat())
                buttons.forEach { (button, spec, _) ->
                    val size = decodedSizes[button] ?: (100 to 40)
                    place(button, spec.x.toFloat(), spec.y.toFloat(),
                        size.first.toFloat(), size.second.toFloat())
                }
            }

            loadWilInto(serverStonePanel, "Prguse", 160, generation) { bitmap ->
                decodedSizes[serverStonePanel] = bitmap.width to bitmap.height
                controls.post { layoutRegionViewport() }
            }

            regionButtons.forEach { spec ->
                val button = AlphaHitFrameLayout(this).apply {
                    isClickable = true
                    isFocusable = true
                    contentDescription = spec.label
                    setBackgroundColor(Color.TRANSPARENT)
                    setOnClickListener {
                        if (generation == flowGeneration) spec.action()
                    }
                }
                val artwork = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    contentDescription = "选区按钮素材 ${spec.frame}"
                }
                button.addView(artwork, FrameLayout.LayoutParams(-1, -1))
                controls.addView(button)
                buttons.add(Triple(button, spec, artwork))
                loadWilInto(artwork, "Prguse", spec.frame, generation) { bitmap ->
                    button.hitBitmap = bitmap
                    decodedSizes[button] = bitmap.width to bitmap.height
                    controls.post { layoutRegionViewport() }
                }
            }
            controls.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                layoutRegionViewport()
            }
            Log.i(TAG, "Region scene ready: panel=Prguse[160], buttons=Prguse[161..166], close=Prguse[64], logical=800x600")
        } else if (scene == "login") {
            showMockLoginScene(generation)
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

/** Mirrors Delphi TDControl.InRange: only non-transparent WIL pixels are clickable. */
private class LoopingGifBackgroundView(context: Context, file: File) : View(context) {
    private val movie: Movie? = try {
        if (file.isFile()) file.inputStream().use { Movie.decodeStream(it) } else null
    } catch (e: Exception) {
        Log.e("Mir2Engine", "Unable to decode login background GIF: ${file.absolutePath}", e)
        null
    }
    private val startedAt = SystemClock.uptimeMillis()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    init {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        if (movie == null) {
            Log.w("Mir2Engine", "Login background GIF missing or invalid: ${file.absolutePath}")
            setBackgroundColor(Color.BLACK)
        } else {
            Log.i("Mir2Engine", "Login background GIF loaded: ${movie.width()}x${movie.height()} duration=${movie.duration()}ms")
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val gif = movie ?: return
        val sourceWidth = gif.width().coerceAtLeast(1).toFloat()
        val sourceHeight = gif.height().coerceAtLeast(1).toFloat()
        val scale = maxOf(width / sourceWidth, height / sourceHeight)
        val drawWidth = sourceWidth * scale
        val drawHeight = sourceHeight * scale
        val left = (width - drawWidth) / 2f
        val top = (height - drawHeight) / 2f
        val duration = gif.duration().coerceAtLeast(1)
        gif.setTime(((SystemClock.uptimeMillis() - startedAt) % duration).toInt())
        val save = canvas.save()
        canvas.clipRect(0, 0, width, height)
        canvas.scale(scale, scale, 0f, 0f)
        gif.draw(canvas, left / scale, top / scale, paint)
        canvas.restoreToCount(save)
        postInvalidateOnAnimation()
    }
}

private class AlphaHitFrameLayout(context: Context) : FrameLayout(context) {
    var hitBitmap: Bitmap? = null
    private var pressedInside = false

    private fun containsOpaquePixel(x: Float, y: Float): Boolean {
        val bitmap = hitBitmap ?: return x >= 0f && y >= 0f && x < width && y < height
        if (bitmap.isRecycled || width <= 0 || height <= 0) return false
        val scale = min(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
        if (scale <= 0f) return false
        val drawWidth = bitmap.width * scale
        val drawHeight = bitmap.height * scale
        val left = (width - drawWidth) / 2f
        val top = (height - drawHeight) / 2f
        val px = ((x - left) / scale).toInt()
        val py = ((y - top) / scale).toInt()
        return px in 0 until bitmap.width && py in 0 until bitmap.height &&
            Color.alpha(bitmap.getPixel(px, py)) > 0
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedInside = containsOpaquePixel(event.x, event.y)
                return pressedInside
            }
            MotionEvent.ACTION_MOVE -> return pressedInside
            MotionEvent.ACTION_UP -> {
                val click = pressedInside && containsOpaquePixel(event.x, event.y)
                pressedInside = false
                if (click) performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedInside = false
                return true
            }
        }
        return pressedInside
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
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
