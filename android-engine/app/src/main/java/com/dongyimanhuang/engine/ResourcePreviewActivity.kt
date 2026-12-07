package com.dongyimanhuang.engine

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.text.InputType
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.min

/**
 * Standalone WIL/WIX resource preview.
 * The original gallery controls, WIL/WIX pairing checks, paging, thumbnail
 * decode behavior, full-size preview and display-speed controls are retained.
 */
class ResourcePreviewActivity : Activity() {
    private lateinit var previewLayer: FrameLayout
    private val previewGeneration = 1
    private val previewHandler = Handler(Looper.getMainLooper())
    private val previewDecodeExecutor = Executors.newSingleThreadExecutor()
    private var previewStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        previewLayer = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(previewLayer)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                Log.w(PREVIEW_TAG, "Unable to open all-files access settings", e)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()) {
            if (!previewStarted) {
                previewStarted = true
                showResourceLocator(previewGeneration)
            }
        }
    }

    override fun onDestroy() {
        previewHandler.removeCallbacksAndMessages(null)
        previewDecodeExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun stoneButton(label: String, action: () -> Unit, enabled: Boolean = true): TextView =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 15f
            setTextColor(if (enabled) 0xffffedc6.toInt() else 0xff777064.toInt())
            setPadding(dp(16), dp(11), dp(16), dp(11))
            background = GradientDrawable().apply {
                orientation = GradientDrawable.Orientation.TOP_BOTTOM
                colors = if (enabled) intArrayOf(0xff796447.toInt(), 0xff3e3023.toInt())
                    else intArrayOf(0xff514b40.toInt(), 0xff292721.toInt())
                cornerRadius = dp(5).toFloat()
                setStroke(dp(1), 0xffb59a68.toInt())
            }
            alpha = if (enabled) 1f else 0.55f
            isEnabled = enabled
            setOnClickListener { if (this.isEnabled) action() }
            setOnTouchListener { v, event ->
                if (isEnabled && event.action == android.view.MotionEvent.ACTION_DOWN) v.alpha = 0.72f
                else if (event.action == android.view.MotionEvent.ACTION_UP ||
                    event.action == android.view.MotionEvent.ACTION_CANCEL) v.alpha = if (isEnabled) 1f else 0.55f
                false
            }
        }

    private fun stoneButton(label: String, action: () -> Unit): TextView =
        stoneButton(label, action, true)

    companion object {
        private const val PREVIEW_TAG = "Mir2ResourcePreview"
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
        previewLayer.addView(pageScroll, FrameLayout.LayoutParams(-1, -1))

        fun label(value: String, size: Float = 12f, color: Int = 0xffc6c0ae.toInt()) =
            TextView(this).apply { text = value; textSize = size; setTextColor(color) }

        content.addView(stoneButton("返回主菜单", { finish() }), android.widget.LinearLayout.LayoutParams(-1, dp(44)))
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
                    this@ResourcePreviewActivity, android.R.layout.simple_spinner_item, displaySpeedLabels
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
                        previewLayer.removeView(this)
                    }
                }
                previewLayer.addView(overlay, FrameLayout.LayoutParams(-1, -1))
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
                previewDecodeExecutor.execute {
                    var thumb: Bitmap? = null
                    try {
                        val packed = MainActivity.nativeDecodeWilImage(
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
                        Log.e(PREVIEW_TAG, "WIL thumbnail failed: " + pair.first.name + "[" + index + "]", e)
                    }
                    val result = thumb
                    runOnUiThread {
                        if (generation == previewGeneration && token == galleryToken &&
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
                                Log.w(PREVIEW_TAG, "WIL thumbnail decode returned no frame: " +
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
                            previewHandler.postDelayed({
                                if (generation == previewGeneration && token == galleryToken &&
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
                    previewDecodeExecutor.execute {
                        val bitmap = try {
                            val packed = MainActivity.nativeDecodeWilImage(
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
                            Log.e(PREVIEW_TAG, "WIL preview failed: " + pair.first.name + "[" + index + "]", e)
                            null
                        }
                        runOnUiThread {
                            if (generation != previewGeneration || token != previewToken ||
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
                    previewDecodeExecutor.execute {
                        val count = try {
                            MainActivity.nativeGetWilImageCount(pair.first.parentFile?.absolutePath ?: root.absolutePath, requestedLibrary)
                        } catch (e: Exception) {
                            Log.e(PREVIEW_TAG, "WIL/WIX pair validation failed: " + requestedLibrary, e)
                            0
                        }
                        val indexInfo = if (count > 0) try {
                            MainActivity.nativeGetWilIndexInfo(pair.first.parentFile?.absolutePath ?: root.absolutePath, requestedLibrary)
                        } catch (e: Exception) {
                            Log.e(PREVIEW_TAG, "WIX index diagnostic failed: " + requestedLibrary, e)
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
                            if (generation != previewGeneration || selectedPair != pair) return@runOnUiThread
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

        previewDecodeExecutor.execute {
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
                if (generation != previewGeneration) return@runOnUiThread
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


}
