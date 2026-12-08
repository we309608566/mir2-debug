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
import java.util.concurrent.atomic.AtomicLong
import java.util.WeakHashMap
import java.lang.ref.WeakReference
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
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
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
    private lateinit var sceneRuntime: ClientSceneRuntime
    private var resourcePermissionReady = false
    private val wilDecodeExecutor = Executors.newSingleThreadExecutor()
    // An ImageView may be reused for a rapidly changing animation frame. Keep
    // only its newest request eligible to update the view when decoding finishes.
    private val wilTargetRequestSequence = AtomicLong(0L)
    private val wilTargetRequestLock = Any()
    private val wilTargetRequests = WeakHashMap<ImageView, Long>()
    private data class WilDecodeSubscriber(
        val target: WeakReference<ImageView>,
        val generation: Int,
        val requestId: Long,
        val onLoaded: ((Bitmap) -> Unit)?
    )
    private val wilPendingLock = Any()
    private val wilPendingSubscribers = HashMap<String, MutableList<WilDecodeSubscriber>>()

    private fun nextWilTargetRequest(target: ImageView): Long {
        val request = wilTargetRequestSequence.incrementAndGet()
        synchronized(wilTargetRequestLock) { wilTargetRequests[target] = request }
        return request
    }

    private fun isLatestWilTargetRequest(target: ImageView, request: Long): Boolean =
        synchronized(wilTargetRequestLock) { wilTargetRequests[target] == request }
    // Keep frequently reused WIL frames resident without allowing large archives
    // to turn the UI cache into an unbounded bitmap heap. The character idle loop
    // has 16 frames, so an entry-count-only limit of eight caused perpetual re-decode.
    private var wilBitmapCacheBytes = 0L
    private val wilBitmapCacheMaxBytes = 24L * 1024L * 1024L
    private val wilBitmapCache = object : LinkedHashMap<String, Bitmap>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            val shouldEvict = size > 32 || wilBitmapCacheBytes > wilBitmapCacheMaxBytes
            if (shouldEvict && eldest != null) {
                wilBitmapCacheBytes -= eldest.value.allocationByteCount.toLong()
            }
            return shouldEvict
        }
    }

    private fun cacheWilBitmap(key: String, bitmap: Bitmap) {
        synchronized(wilBitmapCache) {
            wilBitmapCache.put(key, bitmap)?.let { previous ->
                wilBitmapCacheBytes -= previous.allocationByteCount.toLong()
            }
            wilBitmapCacheBytes += bitmap.allocationByteCount.toLong()
            // LinkedHashMap only evaluates removeEldestEntry on insertion. If
            // replacing an existing key crosses the budget, trim explicitly.
            while (wilBitmapCache.isNotEmpty() && wilBitmapCacheBytes > wilBitmapCacheMaxBytes) {
                val eldest = wilBitmapCache.entries.iterator().next()
                wilBitmapCacheBytes -= eldest.value.allocationByteCount.toLong()
                wilBitmapCache.remove(eldest.key)
            }
        }
    }
    private var activeWilArtwork: Pair<String, Int>? = null
    private var activeWilImageView: ImageView? = null
    private var activeWilArtworkGeneration = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "东夷蛮荒 Android client ${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE})")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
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

        // Keep GLSurfaceView attached and resumed from Activity startup.
        // The flow UI is layered above it; hiding the GL parent until game entry
        // can leave some devices without an initialized EGL surface after reveal.
        stage.visibility = View.VISIBLE
        flowLayer = FrameLayout(this)
        val root = FrameLayout(this).apply {
            addView(stage, FrameLayout.LayoutParams(-1, -1))
            addView(flowLayer, FrameLayout.LayoutParams(-1, -1))
        }
        setContentView(root)
        // The original client reaches stLogin after the login-server connection is established.
        // Do not bypass account authentication by opening server selection at Activity startup.
        sceneRuntime = createSceneRuntime()
        showFlowScene("login")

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

    // All WIL decode entry points share one overflow-safe payload validator.
    // A malformed native payload must be rejected before Bitmap allocation.
    private fun decodePackedWilBitmap(packed: IntArray?): Bitmap? {
        if (packed == null || packed.size < 3) return null
        val width = packed[0]
        val height = packed[1]
        if (width !in 1..8192 || height !in 1..8192) return null
        val pixelCount = width.toLong() * height.toLong()
        if (pixelCount > 32L * 1024L * 1024L || packed.size.toLong() != pixelCount + 2L) return null
        return try {
            Bitmap.createBitmap(packed, 2, width, width, height, Bitmap.Config.ARGB_8888)
        } catch (error: Throwable) {
            Log.e(TAG, "Rejected WIL bitmap payload: ${width}x${height}", error)
            null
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
            val bitmap = decodePackedWilBitmap(packed)
            if (bitmap != null) cacheWilBitmap(key, bitmap)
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
        val requestId = nextWilTargetRequest(target)
        synchronized(wilBitmapCache) {
            wilBitmapCache[key]?.let { bitmap ->
                if (generation == flowGeneration && target.isAttachedToWindow &&
                    isLatestWilTargetRequest(target, requestId)) {
                    target.setImageBitmap(bitmap)
                    onLoaded?.invoke(bitmap)
                    Log.d(TAG, "WIL cache hit: $library[$imageIndex] ${bitmap.width}x${bitmap.height}")
                }
                return
            }
        }

        val subscriber = WilDecodeSubscriber(WeakReference(target), generation, requestId, onLoaded)
        val shouldStartDecode = synchronized(wilPendingLock) {
            val waiting = wilPendingSubscribers[key]
            if (waiting != null) {
                waiting.add(subscriber)
                false
            } else {
                wilPendingSubscribers[key] = mutableListOf(subscriber)
                true
            }
        }
        if (!shouldStartDecode) {
            Log.d(TAG, "Joined pending WIL decode: $library[$imageIndex]")
            return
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
            // Validate dimensions and payload length before allocating a Bitmap.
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
            if (bitmap != null) cacheWilBitmap(key, bitmap)
            val subscribers = synchronized(wilPendingLock) {
                wilPendingSubscribers.remove(key)?.toList().orEmpty()
            }
            runOnUiThread {
                if (bitmap == null) {
                    Log.e(TAG, "WIL frame unavailable: rootExists=${rootDir.isDirectory} root=$root library=$library index=$imageIndex subscribers=${subscribers.size}")
                    return@runOnUiThread
                }
                subscribers.forEach { pending ->
                    val view = pending.target.get() ?: return@forEach
                    if (pending.generation == flowGeneration && view.isAttachedToWindow &&
                        isLatestWilTargetRequest(view, pending.requestId)) {
                        view.setImageBitmap(bitmap)
                        pending.onLoaded?.invoke(bitmap)
                        Log.i(TAG, "WIL frame delivered: library=$library index=$imageIndex size=${bitmap.width}x${bitmap.height}")
                    } else {
                        Log.d(TAG, "Discarded stale WIL subscriber: $library[$imageIndex] request=${pending.requestId} generation=${pending.generation} current=$flowGeneration attached=${view.isAttachedToWindow}")
                    }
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
            val bitmap = decodePackedWilBitmap(packed)
            if (bitmap != null) cacheWilBitmap(key, bitmap)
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
            val bitmap = decodePackedWilBitmap(packed)
            if (bitmap != null) cacheWilBitmap(key, bitmap)
            runOnUiThread { if (bitmap != null) apply(bitmap) }
        }
    }


    // Pre-game resource browser: each panel can switch WIL libraries and
    // automatically cycle through every indexed artwork item in the selected file.
    // Three independent WIL galleries. WIX is used internally by the native
    // decoder for index lookup, but is deliberately not exposed in the UI.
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
            if (generation == flowGeneration) {
                requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                showFlowScene("login")
            }
        }, android.widget.LinearLayout.LayoutParams(dp(240), dp(58)).apply { topMargin = dp(34) })
        content.addView(stoneButton("素材预览") {
            if (generation == flowGeneration) showFlowScene("resourcePreview")
        }, android.widget.LinearLayout.LayoutParams(dp(240), dp(58)).apply { topMargin = dp(18) })
        Log.i(TAG, "Launcher menu ready: portrait, independent Single Player and Resource Preview entries")
    }

    private fun bindSceneControlTouch(
        view: View,
        node: ClientUiNode,
        coordinateRoot: View,
        generation: Int,
        onObservedTouch: ((MotionEvent) -> Unit)? = null
    ) {
        // Keep capture tied to the finger that began this control gesture.
        // ACTION_UP belongs to the final finger on screen, not necessarily
        // the finger that originally pressed this view.
        var activePointerId = MotionEvent.INVALID_POINTER_ID
        view.setOnTouchListener { _, event ->
            if (generation == flowGeneration) {
                // Cancellation must not depend on the view still being visible
                // or its coordinate root still having a global visible rect.
                if (event.actionMasked == MotionEvent.ACTION_CANCEL || !node.visible) {
                    sceneRuntime.pointerCancel()
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                } else {
                    val rootBounds = android.graphics.Rect()
                    if (coordinateRoot.getGlobalVisibleRect(rootBounds)) {
                        val rootWidth = rootBounds.width().coerceAtLeast(1)
                        val rootHeight = rootBounds.height().coerceAtLeast(1)
                        val scale = min(rootWidth / 800f, rootHeight / 600f).coerceAtLeast(0.0001f)
                        val offsetX = (rootWidth - 800f * scale) / 2f
                        val offsetY = (rootHeight - 600f * scale) / 2f
                        fun logicalPoint(pointerIndex: Int): UiPoint {
                            val pixelX = event.getX(pointerIndex) + viewLocationX(view) - rootBounds.left
                            val pixelY = event.getY(pointerIndex) + viewLocationY(view) - rootBounds.top
                            return UiPoint((pixelX - offsetX) / scale, (pixelY - offsetY) / scale)
                        }
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                activePointerId = event.getPointerId(0)
                                sceneRuntime.pointerDown(logicalPoint(0))
                            }
                            MotionEvent.ACTION_MOVE -> {
                                val index = event.findPointerIndex(activePointerId)
                                if (index >= 0) {
                                    sceneRuntime.pointerMove(logicalPoint(index))
                                } else {
                                    sceneRuntime.pointerCancel()
                                    activePointerId = MotionEvent.INVALID_POINTER_ID
                                }
                            }
                            MotionEvent.ACTION_POINTER_UP -> {
                                if (event.getPointerId(event.actionIndex) == activePointerId) {
                                    sceneRuntime.pointerCancel()
                                    activePointerId = MotionEvent.INVALID_POINTER_ID
                                }
                            }
                            MotionEvent.ACTION_UP -> {
                                val index = event.findPointerIndex(activePointerId)
                                if (index >= 0) {
                                    sceneRuntime.pointerUp(logicalPoint(index))
                                    onObservedTouch?.invoke(event)
                                }
                                activePointerId = MotionEvent.INVALID_POINTER_ID
                            }
                        }
                    } else if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                        // Losing the coordinate root mid-gesture invalidates capture.
                        sceneRuntime.pointerCancel()
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                    }
                }
            }
            false
        }
    }

    private fun viewLocationX(view: View): Int {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return location[0]
    }

    private fun viewLocationY(view: View): Int {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return location[1]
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
        val sceneRoot = sceneRuntime.currentControls()
            ?: error("LOGIN scene has no active control root")
        val loginPanelNode = sceneRoot.add(
            ClientUiWindow("DLogin", UiRect(0f, 0f, 0f, 0f), artwork = UiArtworkRef("Prguse", 60))
        )
        val accountNode = loginPanelNode.add(ClientUiNode("TAccountEdit", UiRect(0f, 0f, 0f, 0f)))
        val passwordNode = loginPanelNode.add(ClientUiNode("TPasswordEdit", UiRect(0f, 0f, 0f, 0f)))
        accountNode.focusable = true
        passwordNode.focusable = true
        accountNode.onPointerDown = { false }
        passwordNode.onPointerDown = { false }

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
        bindSceneControlTouch(account, accountNode, controls, generation)
        bindSceneControlTouch(password, passwordNode, controls, generation)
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
            val node = loginPanelNode.add(
                ClientUiNode(
                    "TLoginButton[$frame]",
                    UiRect(0f, 0f, 0f, 0f),
                    artwork = UiArtworkRef("Prguse", frame),
                    onActivate = action
                )
            )
            val hit = AlphaHitFrameLayout(this).apply {
                isClickable = true
                isFocusable = true
                contentDescription = label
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
                node.bounds = UiRect(
                    x - loginPanelNode.bounds.x,
                    y - loginPanelNode.bounds.y,
                    bitmap.width.toFloat(),
                    bitmap.height.toFloat()
                )
                surface.queueEvent { nativeConfigureLoginButton(frame, x.toFloat(), y.toFloat(), bitmap.width.toFloat(), bitmap.height.toFloat()) }
                node.hitTestFilter = { point -> hit.containsOpaqueImagePoint(point.x, point.y) }
                bindSceneControlTouch(hit, node, controls, generation)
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
                    Log.i(TAG, "Mock login accepted: account=$user; dispatch=ClientGetPasswordOK")
                    // Mirror ClMain.ClientGetPasswordOK: Msg.Series is the server
                    // count and the body contains alternating name/status fields.
                    val mockSeries = 1
                    val mockBody = "单机六区/0/"
                    val fields = mockBody.split('/')
                    val count = minOf(6, mockSeries)
                    MockLocalServer.serverEntries = (0 until count).map { index ->
                        fields.getOrNull(index * 2).orEmpty() to fields.getOrNull(index * 2 + 1).orEmpty()
                    }.filter { it.first.isNotBlank() }
                    Log.i(TAG, "ClientGetPasswordOK: Msg.Series=$mockSeries; decodedServerCount=${MockLocalServer.serverEntries.size}; names=${MockLocalServer.serverEntries.map { it.first }}")
                    Log.i(TAG, "ClientGetSelectServer: LoginScene.HideLoginBox -> FrmDlg.ShowSelectServerDlg")
                    showFlowScene("region")
                }
            }
        }

        // Match the original Delphi edit flow: Enter in account advances to
        // password; Enter/Done in password submits the same login action as button 62.
        account.imeOptions = EditorInfo.IME_ACTION_NEXT
        password.imeOptions = EditorInfo.IME_ACTION_DONE
        account.setOnEditorActionListener { _, actionId, event ->
            val enterReleased = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_UP
            if (actionId == EditorInfo.IME_ACTION_NEXT || enterReleased) {
                password.requestFocus()
                true
            } else {
                false
            }
        }
        password.setOnEditorActionListener { _, actionId, event ->
            val enterReleased = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_UP
            if (actionId == EditorInfo.IME_ACTION_DONE || enterReleased) {
                submit()
                true
            } else {
                false
            }
        }
        Log.i(TAG, "Login IME flow wired: account NEXT -> password; password DONE/ENTER -> submit")

        // Delphi button positions are relative to the centered dialog image.
        loadWilInto(panel, "Prguse", 60, generation) { bitmap ->
            // Exact FState.pas offsets relative to the centered DLogin panel.
            val panelLeft = (800 - bitmap.width) / 2
            val panelTop = (600 - bitmap.height) / 2
            loginPanelNode.bounds = UiRect(
                panelLeft.toFloat(), panelTop.toFloat(), bitmap.width.toFloat(), bitmap.height.toFloat()
            )
            surface.queueEvent { nativeConfigureLoginPanel(panelLeft.toFloat(), panelTop.toFloat(), bitmap.width.toFloat(), bitmap.height.toFloat()) }
            accountNode.bounds = UiRect(350f - panelLeft, 258f - panelTop, 112f, 16f)
            passwordNode.bounds = UiRect(350f - panelLeft, 290f - panelTop, 112f, 16f)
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
        var selectedServer: String? = null
        var serverEntries: List<Pair<String, String>> = emptyList()
    }

    private fun showFlowScene(scene: String) {
        val destination = when (scene) {
            "mainMenu" -> ClientSceneId.MAIN_MENU
            "resourcePreview" -> ClientSceneId.RESOURCE_PREVIEW
            "login" -> ClientSceneId.LOGIN
            "register" -> ClientSceneId.REGISTER
            "region" -> ClientSceneId.SELECT_COUNTRY
            "gate" -> ClientSceneId.LOGIN_GATE
            "character" -> ClientSceneId.SELECT_CHARACTER
            "createCharacter" -> ClientSceneId.CREATE_CHARACTER
            "game" -> ClientSceneId.GAME
            else -> error("Unregistered client scene: $scene")
        }
        if (sceneRuntime.current?.id == destination) {
            currentFlowScene = scene
            renderFlowScene(scene)
        } else {
            sceneRuntime.changeScene(destination)
        }
    }

    private fun createSceneRuntime(): ClientSceneRuntime {
        val names = mapOf(
            ClientSceneId.MAIN_MENU to "mainMenu",
            ClientSceneId.RESOURCE_PREVIEW to "resourcePreview",
            ClientSceneId.INTRO to "intro",
            ClientSceneId.LOGIN to "login",
            ClientSceneId.REGISTER to "register",
            ClientSceneId.SELECT_COUNTRY to "region",
            ClientSceneId.LOGIN_GATE to "gate",
            ClientSceneId.SELECT_CHARACTER to "character",
            ClientSceneId.CREATE_CHARACTER to "createCharacter",
            ClientSceneId.LOADING to "loading",
            ClientSceneId.LOGIN_NOTICE to "notice",
            ClientSceneId.GAME to "game"
        )
        val scenes = names.mapValues { (id, name) ->
            object : ClientScene {
                override val id: ClientSceneId = id
                override val controls = ClientUiNode("TDrawScreen.$name", UiRect(0f, 0f, 800f, 600f))
                override fun open() { Log.i(TAG, "TDrawScreen.OpenScene: $name") }
                override fun close() { Log.i(TAG, "TDrawScreen.CloseScene: $name") }
            }
        }
        return ClientSceneRuntime(scenes) { next ->
            if (next != null) {
                val name = names[next] ?: error("Missing scene name: $next")
                currentFlowScene = name
                // Keep the native ClientEngine SceneManager lifecycle synchronized
                // with the Android UI scene runtime on the GL owner thread.
                surface.queueEvent { nativeSetScene(next.ordinal) }
                renderFlowScene(name)
            }
        }
    }

    private fun renderFlowScene(scene: String) {
        sceneRuntime.currentControls()?.clearChildren()
        flowGeneration++
        val generation = flowGeneration
        flowHandler.removeCallbacksAndMessages(null)
        flowLayer.removeAllViews()
        flowLayer.visibility = View.VISIBLE
        flowLayer.setBackgroundColor(Color.BLACK)

        if (scene == "game") {
            flowLayer.visibility = View.GONE
            gameStage.visibility = View.VISIBLE
            surface.queueEvent {
                nativeSetResourceRoot(Environment.getExternalStorageDirectory().absolutePath + "/mir2")
                nativeSetCameraZoom(cameraZoom)
            }
            Log.i(TAG, "Entered offline single-player resource test scene through TDrawScreen")
            return
        }
        if (scene == "mainMenu") {
            showMainMenu(generation)
            return
        }
        if (scene == "gate") {
            showGateAnimation(generation)
            return
        }
        // Match the user's confirmed 10th Anniversary UI mapping and the
        // Delphi FState.pas English/Chinese server-dialog branch:
        // WMainImages[256] is the centered stone panel; close is at (245,31).
        // Do not reuse the Korean branch's 160 / 161..166 mapping here.
        // The scene has no full-screen ChrSel[22] background.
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
            val sceneRoot = sceneRuntime.currentControls()
                ?: error("SELECT_CHARACTER scene has no active control root")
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
            val characterNodes = characterButtons.map { spec ->
                sceneRoot.add(
                    ClientUiNode(
                        "TSelectChrButton:${spec.label}",
                        UiRect(spec.x.toFloat(), spec.y.toFloat(), 0f, 0f),
                        artwork = UiArtworkRef("Prguse", spec.image),
                        onActivate = spec.action
                    )
                )
            }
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
            // Character-selection buttons use the confirmed Prguse
            // pressed/released artwork set. Cache it inside this scene.
            val characterButtonStateBitmaps = mutableMapOf<Int, Bitmap>()
            val characterStateLoader = ImageView(this)
            controls.addView(characterStateLoader, FrameLayout.LayoutParams(1, 1))
            listOf(286, 287, 282, 281).forEach { frame ->
                loadWilInto(characterStateLoader, "Prguse", frame, generation) { bitmap ->
                    characterButtonStateBitmaps[frame] = bitmap
                    Log.i(TAG, "Character button state asset loaded: Prguse[$frame] ${bitmap.width}x${bitmap.height}")
                }
            }
            characterButtons.forEachIndexed { buttonIndex, spec ->
                val node = characterNodes[buttonIndex]
                val button = AlphaHitFrameLayout(this).apply {
                    isClickable = true
                    isFocusable = true
                    contentDescription = spec.label
                }
                val artwork = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    contentDescription = "官方角色选择按钮 ${spec.image}"
                }
                button.addView(artwork, FrameLayout.LayoutParams(-1, -1))
                if (spec.label != "关闭") {
                    val caption = TextView(this).apply {
                        text = spec.label
                        gravity = Gravity.CENTER
                        textSize = 13f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(0xffffe8bd.toInt())
                        setShadowLayer(dp(2).toFloat(), 1f, 1f, Color.BLACK)
                        isClickable = false
                    }
                    button.addView(caption, FrameLayout.LayoutParams(-1, -1))
                }
                controls.addView(button)
                buttons.add(Triple(button, spec, artwork))
                loadWilInto(artwork, "Prguse", spec.image, generation) { bitmap ->
                    button.hitBitmap = bitmap
                    sizes[button] = bitmap.width to bitmap.height
                    node.bounds = UiRect(spec.x.toFloat(), spec.y.toFloat(), bitmap.width.toFloat(), bitmap.height.toFloat())
                    surface.queueEvent { nativeConfigureCharacterButton(buttonIndex, spec.x.toFloat(), spec.y.toFloat(), bitmap.width.toFloat(), bitmap.height.toFloat()) }
                    node.hitTestFilter = { point -> button.containsOpaqueImagePoint(point.x, point.y) }
                    bindSceneControlTouch(button, node, controls, generation) { event ->
                        if (spec.label != "关闭") {
                            val frame = when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> 287
                                MotionEvent.ACTION_UP -> 282
                                MotionEvent.ACTION_CANCEL -> 281
                                else -> 286
                            }
                            characterButtonStateBitmaps[frame]?.let { stateBitmap ->
                                artwork.setImageBitmap(stateBitmap)
                            }
                        }
                    }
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
            // TFrmDlg.Initialize (English/Chinese branch):
            // DSelServerDlg=WMainImages[256], DSSrvClose=WMainImages[64],
            // DSServer1=WMain2Images[2]. ShowSelectServerDlg then exposes only
            // the controls represented by g_ServerList.Count.
            val controls = FrameLayout(this)
            flowLayer.addView(controls, FrameLayout.LayoutParams(-1, -1))

            val returnedServers = MockLocalServer.serverEntries.take(6)
            val baseServerTops = listOf(100f, 145f, 190f, 235f, 280f, 325f)
            val serverTops = when (returnedServers.size) {
                1 -> listOf(204f)
                2 -> listOf(190f, 235f)
                else -> baseServerTops.take(returnedServers.size)
            }
            val rootNode = sceneRuntime.currentControls()
                ?: error("SELECT_COUNTRY scene has no active control root")
            val panelNode = rootNode.add(ClientUiWindow("DSelServerDlg", UiRect(0f, 0f, 0f, 0f), artwork = UiArtworkRef("WMain", 256)))
            // FState.Initialize creates six distinct controls. Their source artwork,
            // initial positions and one/two-server overrides mirror Delphi.
            val serverNodes = (0 until 6).map { index ->
                val artwork = if (index == 0) UiArtworkRef("WMain2", 2) else UiArtworkRef("WMain", 79)
                panelNode.add(
                    ClientUiNode(
                        "DSServer${index + 1}",
                        UiRect(65f, serverTops.getOrNull(index) ?: baseServerTops[index], 0f, 0f),
                        visible = index < returnedServers.size,
                        artwork = artwork
                    )
                )
            }
            val closeNode = panelNode.add(ClientUiNode("DSSrvClose", UiRect(245f, 31f, 0f, 0f), artwork = UiArtworkRef("WMain", 64)))

            Log.i(TAG, "Region controls attached to active SELECT_COUNTRY scene root")

            val panel = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_XY
                contentDescription = "原版区服选择面板 WMainImages[256]"
            }
            controls.addView(panel)
            val serverButtons = serverNodes.mapIndexed { index, node ->
                val button = AlphaHitFrameLayout(this).apply {
                    isClickable = true
                    isFocusable = true
                    val entry = returnedServers.getOrNull(index)
                    contentDescription = entry?.let { "区服：${it.first}" } ?: node.name
                }
                val artwork = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    isClickable = false
                    contentDescription = if (index == 0) "原版区服控件 WMain2Images[2]" else "原版区服控件 WMainImages[79]"
                }
                val caption = TextView(this).apply {
                    text = returnedServers.getOrNull(index)?.first.orEmpty()
                    gravity = Gravity.CENTER
                    textSize = 12f
                    setTextColor(0xffffe7a0.toInt())
                    setShadowLayer(dp(2).toFloat(), 1f, 1f, Color.BLACK)
                    isClickable = false
                }
                button.addView(artwork, FrameLayout.LayoutParams(-1, -1))
                button.addView(caption, FrameLayout.LayoutParams(-1, -1))
                controls.addView(button)
                Triple(button, artwork, caption)
            }
            val closeButton = AlphaHitFrameLayout(this).apply {
                isClickable = true
                isFocusable = true
                contentDescription = "关闭区服选择"
            }
            val closeArtwork = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                isClickable = false
                contentDescription = "原版关闭按钮 WMainImages[64]"
            }
            closeButton.addView(closeArtwork, FrameLayout.LayoutParams(-1, -1))
            controls.addView(closeButton)

            var panelSize = 0 to 0
            val serverSizes = MutableList(6) { 0 to 0 }
            var closeSize = 0 to 0
            fun layoutServerDialog() {
                val width = controls.width
                val height = controls.height
                if (width <= 0 || height <= 0) return
                val scale = min(width / 800f, height / 600f)
                val offsetX = (width - 800f * scale) / 2f
                val offsetY = (height - 600f * scale) / 2f
                fun place(view: View, x: Float, y: Float, w: Int, h: Int) {
                    if (w <= 0 || h <= 0) return
                    val lp = (view.layoutParams as? FrameLayout.LayoutParams)
                        ?: FrameLayout.LayoutParams(1, 1)
                    lp.width = (w * scale).toInt().coerceAtLeast(1)
                    lp.height = (h * scale).toInt().coerceAtLeast(1)
                    lp.leftMargin = (offsetX + x * scale).toInt()
                    lp.topMargin = (offsetY + y * scale).toInt()
                    view.layoutParams = lp
                }
                // Parent-relative TDControl coordinates are offset by DSelServerDlg.
                place(panel, panelNode.bounds.x, panelNode.bounds.y, panelSize.first, panelSize.second)
                serverButtons.forEachIndexed { index, triple ->
                    val node = serverNodes[index]
                    val size = serverSizes[index]
                    place(
                        triple.first,
                        panelNode.bounds.x + node.bounds.x,
                        panelNode.bounds.y + node.bounds.y,
                        size.first,
                        size.second
                    )
                }
                place(
                    closeButton,
                    panelNode.bounds.x + closeNode.bounds.x,
                    panelNode.bounds.y + closeNode.bounds.y,
                    closeSize.first,
                    closeSize.second
                )
            }
            controls.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layoutServerDialog() }

            serverNodes.forEachIndexed { index, node ->
                node.onActivate = {
                    val selectedServerName = returnedServers.getOrNull(index)?.first
                    if (selectedServerName != null) {
                        MockLocalServer.selectedServer = selectedServerName
                        Log.i(TAG, "${node.name}Click: selected=${MockLocalServer.selectedServer}; dispatch=SendSelectServer")
                        Log.i(TAG, "Mock SendSelectServer: server=${MockLocalServer.selectedServer}; next=cnsSelChr")
                        Log.i(TAG, "Mock connection state cnsSelChr: connected=true; dispatch=LoginScene.OpenLoginDoor")
                        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        showFlowScene("gate")
                    }
                }
                val button = serverButtons[index].first
                node.hitTestFilter = { point -> button.containsOpaqueImagePoint(point.x, point.y) }
                bindSceneControlTouch(button, node, controls, generation)
            }
            closeNode.onActivate = {
                Log.i(TAG, "Original DSSrvCloseClick: close server dialog and exit client")
                finish()
            }
            closeNode.hitTestFilter = { point -> closeButton.containsOpaqueImagePoint(point.x, point.y) }
            bindSceneControlTouch(closeButton, closeNode, controls, generation)

            loadWilInto(panel, "WMain", 256, generation) { bitmap ->
                panelSize = bitmap.width to bitmap.height
                panelNode.bounds = UiRect(
                    ((800 - bitmap.width) / 2f),
                    ((600 - bitmap.height) / 2f),
                    bitmap.width.toFloat(),
                    bitmap.height.toFloat()
                )
                surface.queueEvent { nativeConfigureServerPanel(panelNode.bounds.x, panelNode.bounds.y, bitmap.width.toFloat(), bitmap.height.toFloat()) }
                controls.post { layoutServerDialog() }
                Log.i(TAG, "Delphi server panel loaded: WMain[256] size=${bitmap.width}x${bitmap.height}")
            }
            serverButtons.forEachIndexed { index, triple ->
                val library = if (index == 0) "WMain2" else "WMain"
                val imageIndex = if (index == 0) 2 else 79
                loadWilInto(triple.second, library, imageIndex, generation) { bitmap ->
                    serverSizes[index] = bitmap.width to bitmap.height
                    val node = serverNodes[index]
                    node.bounds = UiRect(
                        65f,
                        serverTops.getOrNull(index) ?: baseServerTops[index],
                        bitmap.width.toFloat(),
                        bitmap.height.toFloat()
                    )
                    triple.first.hitBitmap = bitmap
                    val absoluteX = panelNode.bounds.x + node.bounds.x
                    val absoluteY = panelNode.bounds.y + node.bounds.y
                    surface.queueEvent { nativeConfigureServerButton(index, absoluteX, absoluteY, bitmap.width.toFloat(), bitmap.height.toFloat(), node.visible) }
                    controls.post { layoutServerDialog() }
                    Log.i(TAG, "Delphi ${node.name} loaded: $library[$imageIndex] size=${bitmap.width}x${bitmap.height}; visible=${node.visible}; caption=${returnedServers.getOrNull(index)?.first.orEmpty()}")
                }
            }
            loadWilInto(closeArtwork, "WMain", 64, generation) { bitmap ->
                closeSize = bitmap.width to bitmap.height
                closeNode.bounds = UiRect(245f, 31f, bitmap.width.toFloat(), bitmap.height.toFloat())
                closeButton.hitBitmap = bitmap
                surface.queueEvent { nativeConfigureServerClose(panelNode.bounds.x + 245f, panelNode.bounds.y + 31f, bitmap.width.toFloat(), bitmap.height.toFloat()) }
                controls.post { layoutServerDialog() }
                Log.i(TAG, "Delphi server close control loaded: WMain[64] size=${bitmap.width}x${bitmap.height}")
            }
            Log.i(TAG, "ShowSelectServerDlg: localServerCount=${returnedServers.size}; visibleControls=${returnedServers.size}; source=FState.pas; logical=800x600")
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
        showFlowScene("game")
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    override fun onResume() {
        super.onResume()
        nativeResume()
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::sceneRuntime.isInitialized) {
            val handled = when (event.action) {
                KeyEvent.ACTION_DOWN -> sceneRuntime.keyDown(event.keyCode)
                KeyEvent.ACTION_UP -> sceneRuntime.keyUp(event.keyCode)
                else -> false
            }
            if (handled) return true
        }
        // Keep Android text editing/native widgets first-class. Unhandled keys
        // are queued to the GL thread because native scene focus is GL-thread-owned.
        if (currentFocus !is EditText && ::surface.isInitialized) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> surface.queueEvent { nativeKeyDown(event.keyCode) }
                KeyEvent.ACTION_UP -> surface.queueEvent { nativeKeyUp(event.keyCode) }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onPause() {
        // Decoder workers are CPU-only; join them before pausing the GL surface.
        nativePause()
        if (::surface.isInitialized) {
            surface.onPause()
            nativeSetMoveVector(0f, 0f)
        }
        super.onPause()
    }

    override fun onDestroy() {
        flowHandler.removeCallbacksAndMessages(null)
        nativeShutdown()
        if (::sceneRuntime.isInitialized) sceneRuntime.close()
        super.onDestroy()
    }

    private class EngineSurface(activity: Activity) : GLSurfaceView(activity) {
        init {
            setEGLContextClientVersion(2)
            preserveEGLContextOnPause = true
            setRenderer(NativeSceneRenderer())
            renderMode = RENDERMODE_CONTINUOUSLY
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            // SceneManager, scene updates and GLES rendering are confined to the
            // GLSurfaceView thread. Never touch the native scene tree on Android's
            // UI thread; queue immutable event coordinates in order instead.
            val x = event.x
            val y = event.y
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> queueEvent { nativePointerDown(x, y) }
                MotionEvent.ACTION_MOVE -> queueEvent { nativePointerMove(x, y) }
                MotionEvent.ACTION_UP -> queueEvent { nativePointerUp(x, y) }
                MotionEvent.ACTION_CANCEL -> queueEvent { nativePointerCancel() }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> return true
                else -> return super.onTouchEvent(event)
            }
            return true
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
        @JvmStatic private external fun nativePause()
        @JvmStatic private external fun nativeResume()
        @JvmStatic private external fun nativeShutdown()
        @JvmStatic private external fun nativeKeyDown(keyCode: Int): Boolean
        @JvmStatic private external fun nativeKeyUp(keyCode: Int): Boolean
        @JvmStatic private external fun nativeConfigureCharacterButton(index: Int, x: Float, y: Float, width: Float, height: Float)
        @JvmStatic private external fun nativeConfigureServerPanel(left: Float, top: Float, width: Float, height: Float)
        @JvmStatic private external fun nativeConfigureServerButton(index: Int, x: Float, y: Float, width: Float, height: Float, visible: Boolean)
        @JvmStatic private external fun nativeConfigureServerClose(x: Float, y: Float, width: Float, height: Float)
        @JvmStatic private external fun nativeConfigureLoginPanel(left: Float, top: Float, width: Float, height: Float)
        @JvmStatic private external fun nativeConfigureLoginButton(frame: Int, x: Float, y: Float, width: Float, height: Float)
        @JvmStatic private external fun nativePointerDownLogical(x: Float, y: Float): Boolean
        @JvmStatic private external fun nativePointerMoveLogical(x: Float, y: Float): Boolean
        @JvmStatic private external fun nativePointerUpLogical(x: Float, y: Float): Boolean
        @JvmStatic private external fun nativePointerCancelLogical()
        @JvmStatic private external fun nativePointerDown(x: Float, y: Float): Boolean
        @JvmStatic private external fun nativePointerMove(x: Float, y: Float): Boolean
        @JvmStatic private external fun nativePointerUp(x: Float, y: Float): Boolean
        @JvmStatic private external fun nativePointerCancel()
        @JvmStatic private external fun nativeSetScene(sceneId: Int)
        @JvmStatic private external fun nativeSetResourceRoot(path: String)
        @JvmStatic internal external fun nativeDecodeWilImage(root: String, library: String, index: Int): IntArray?
        @JvmStatic internal external fun nativeGetWilImageCount(root: String, library: String): Int
        @JvmStatic internal external fun nativeGetWilIndexInfo(root: String, library: String): IntArray?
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

    fun containsOpaqueImagePoint(x: Float, y: Float): Boolean {
        val bitmap = hitBitmap ?: return false
        if (bitmap.isRecycled) return false
        val px = x.toInt()
        val py = y.toInt()
        return px in 0 until bitmap.width && py in 0 until bitmap.height &&
            Color.alpha(bitmap.getPixel(px, py)) > 0
    }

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
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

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

    private fun updateFromTouch(x: Float, y: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val maxTravel = (min(width, height) * 0.43f * 0.55f).coerceAtLeast(1f)
        var nx = ((x - cx) / maxTravel).coerceIn(-1f, 1f)
        var ny = ((y - cy) / maxTravel).coerceIn(-1f, 1f)
        if (sqrt(nx * nx + ny * ny) < 0.20f) {
            nx = 0f
            ny = 0f
        } else {
            nx = if (abs(nx) < 0.35f) 0f else if (nx > 0f) 1f else -1f
            ny = if (abs(ny) < 0.35f) 0f else if (ny > 0f) 1f else -1f
            if (nx == 0f && ny == 0f) {
                if (abs(x - cx) >= abs(y - cy)) nx = if (x >= cx) 1f else -1f
                else ny = if (y >= cy) 1f else -1f
            }
        }
        knobX = ((x - cx) / maxTravel).coerceIn(-1f, 1f)
        knobY = ((y - cy) / maxTravel).coerceIn(-1f, 1f)
        onDirection(nx, ny)
        invalidate()
    }

    private fun releasePointer(notifyClick: Boolean) {
        activePointerId = MotionEvent.INVALID_POINTER_ID
        knobX = 0f
        knobY = 0f
        onDirection(0f, 0f)
        invalidate()
        if (notifyClick) performClick()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                updateFromTouch(event.getX(0), event.getY(0))
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) {
                    releasePointer(notifyClick = false)
                    return true
                }
                updateFromTouch(event.getX(pointerIndex), event.getY(pointerIndex))
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val liftedPointerId = event.getPointerId(event.actionIndex)
                if (liftedPointerId == activePointerId) {
                    // Stop immediately when the joystick finger is lifted, even
                    // if another finger is still touching the screen elsewhere.
                    releasePointer(notifyClick = false)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) {
                    releasePointer(notifyClick = true)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                releasePointer(notifyClick = false)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> return activePointerId != MotionEvent.INVALID_POINTER_ID
        }
        return activePointerId != MotionEvent.INVALID_POINTER_ID
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
