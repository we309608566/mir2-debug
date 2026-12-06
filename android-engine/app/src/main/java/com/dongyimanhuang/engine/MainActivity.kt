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
import android.media.MediaPlayer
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
    private var localAccount = ""
    private var localPassword = ""
    private var characterName = ""
    private var characterClass = "战士"
    private var bgmPlayer: MediaPlayer? = null
    private val wilDecodeExecutor = Executors.newSingleThreadExecutor()
    private val wilBitmapCache = HashMap<String, Bitmap>()
    private var activeWilArtwork: Pair<String, Int>? = null
    private var activeWilImageView: ImageView? = null
    private var activeWilArtworkGeneration = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        val status = TextView(this).apply {
            text = "东夷蛮荒 · 自适应场景测试"
            setTextColor(Color.WHITE)
            textSize = 10f
            setPadding(dp(8), dp(5), dp(8), dp(5))
            setBackgroundColor(0x99090d0b.toInt())
        }
        stage.addView(status, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))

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

        val zoomPanel = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(0x99090d0b.toInt())
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), 0x887e806f.toInt())
            }
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        fun zoomButton(label: String, delta: Float): TextView =
            TextView(this).apply {
                text = label
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(10), dp(2), dp(10), dp(2))
                setOnClickListener {
                    cameraZoom = (cameraZoom + delta).coerceIn(0.60f, 2.00f)
                    surface.queueEvent { nativeSetCameraZoom(cameraZoom) }
                }
            }
        zoomPanel.addView(zoomButton("+", 0.10f))
        zoomPanel.addView(zoomButton("−", -0.10f))
        stage.addView(
            zoomPanel,
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
                topMargin = dp(12)
                rightMargin = dp(12)
            }
        )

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

    private fun applyWilButtonArtwork(button: TextView, imageIndex: Int, generation: Int) {
        val key = "prguse:$imageIndex"
        fun apply(bitmap: Bitmap) {
            if (generation == flowGeneration && button.isAttachedToWindow) {
                button.background = BitmapDrawable(resources, bitmap).apply { gravity = Gravity.FILL }
                button.setTextColor(0xffffedc6.toInt())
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
                panel.background = BitmapDrawable(resources, bitmap).apply { gravity = Gravity.FILL }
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

    private fun showFlowScene(scene: String) {
        flowGeneration++
        val generation = flowGeneration
        flowHandler.removeCallbacksAndMessages(null)
        flowLayer.removeAllViews()
        flowLayer.visibility = View.VISIBLE
        flowLayer.setBackgroundColor(0xff10130f.toInt())
        flowLayer.addView(View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xff171b17.toInt(), 0xff353126.toInt(), 0xff111510.toInt()))
        }, FrameLayout.LayoutParams(-1, -1))
        when (scene) {
            "region" -> showWilArtwork("Prguse2", 160, generation)
            "login", "register", "account", "character", "createCharacter", "beforeGame" ->
                showWilArtwork("ChrSel", 22, generation)
            "notice" -> showWilArtwork("ChrSel", 22, generation)
        }
        val scroll = ScrollView(this)
        val column = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(24), dp(22), dp(24))
        }
        val panel = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable().apply {
                setColor(0xe82d2a22.toInt())
                cornerRadius = dp(8).toFloat()
                setStroke(dp(2), 0xff88734d.toInt())
            }
        }
        fun addText(value: String, size: Float = 14f, color: Int = 0xffc3b99f.toInt(), bold: Boolean = false) {
            panel.addView(TextView(this).apply {
                text = value
                textSize = size
                gravity = Gravity.CENTER
                setTextColor(color)
                if (bold) typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(3), dp(5), dp(3), dp(10))
            })
        }
        fun addButton(value: String, action: () -> Unit) {
            val b = stoneButton(value, action)
            if (scene == "login") {
                val imageIndex = when (value) {
                    "登录并开启石门" -> 62
                    "注册新账号" -> 61
                    "返回" -> 52
                    else -> -1
                }
                if (imageIndex >= 0) applyWilButtonArtwork(b, imageIndex, generation)
            }
            panel.addView(b, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        fun field(hintText: String, password: Boolean = false, initial: String = ""): EditText {
            val e = EditText(this).apply {
                hint = hintText
                setSingleLine(true)
                textSize = 14f
                setTextColor(0xffffedcf.toInt())
                setHintTextColor(0xff8d846f.toInt())
                setPadding(dp(10), dp(7), dp(10), dp(7))
                setBackgroundColor(0xff171812.toInt())
                if (password) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                setText(initial)
            }
            panel.addView(e, android.widget.LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(7) })
            return e
        }
        column.addView(TextView(this).apply {
            text = "東夷蛮荒"
            textSize = 27f
            typeface = Typeface.create("serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(0xffd9c18e.toInt())
            setShadowLayer(dp(5).toFloat(), 1f, 2f, 0xff000000.toInt())
            setPadding(0, dp(10), 0, dp(8))
        })
        column.addView(TextView(this).apply {
            text = "LEGEND OF MIR · #28 本地流程预览"
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(0xffa99a78.toInt())
        })
        column.addView(View(this), android.widget.LinearLayout.LayoutParams(1, dp(18)))
        if (scene == "login") applyWilLoginPanelArtwork(panel, generation)
        column.addView(panel, android.widget.LinearLayout.LayoutParams(-1, -2))
        scroll.addView(column)
        flowLayer.addView(scroll, FrameLayout.LayoutParams(-1, -1))

        when (scene) {
            "region" -> {
                addText("选择服务器", 19f, 0xffe6d2a6.toInt(), true)
                addText("请选择要进入的游戏区服。当前为本地模拟流程，尚未连接远端服务器。")
                addButton("经典一区 · 本地测试") { showFlowScene("account") }
                addButton("退出") { finish() }
            }
            "account" -> {
                addText("账号服务", 19f, 0xffe6d2a6.toInt(), true)
                addText("先注册本地测试账号，再登录进入石门场景。")
                addButton("注册账号") { showFlowScene("register") }
                addButton("账号登录") { showFlowScene("login") }
                addButton("返回选区") { showFlowScene("region") }
            }
            "register" -> {
                addText("新用户注册", 19f, 0xffe6d2a6.toInt(), true)
                addText("仅保存本次运行期间的本地测试账号，不会向服务器发送注册请求。")
                val account = field("账号（至少 3 个字符）")
                val password = field("密码（至少 4 个字符）", true)
                val confirm = field("再次输入密码", true)
                addButton("确认注册") {
                    val a = account.text.toString().trim()
                    val p = password.text.toString()
                    if (a.length < 3 || p.length < 4 || p != confirm.text.toString()) {
                        addText("账号或密码不符合要求，请检查后重试。", 13f, 0xffffb18c.toInt())
                    } else {
                        localAccount = a
                        localPassword = p
                        showFlowScene("login")
                    }
                }
                addButton("返回") { showFlowScene("account") }
            }
            "login" -> {
                addText("用户登录", 19f, 0xffe6d2a6.toInt(), true)
                addText("本地模拟登录 · 正式通信协议尚未接入")
                val account = field("账号", initial = localAccount)
                val password = field("密码", true, localPassword)
                addButton("登录并开启石门") {
                    val a = account.text.toString().trim()
                    val p = password.text.toString()
                    if (a.isBlank() || p.isBlank()) addText("请输入账号和密码。", 13f, 0xffffb18c.toInt())
                    else if (localAccount.isNotEmpty() && (a != localAccount || p != localPassword)) addText("账号或密码不正确。", 13f, 0xffffb18c.toInt())
                    else {
                        if (localAccount.isEmpty()) { localAccount = a; localPassword = p }
                        playOfficialBgm("wav/log-in-long2.wav")
                        showDoorScene(generation)
                    }
                }
                addButton("注册新账号") { showFlowScene("register") }
                addButton("返回") { showFlowScene("account") }
            }
            "character" -> {
                playOfficialBgm("wav/sellect-loop2.wav")
                addText("选择人物", 19f, 0xffe6d2a6.toInt(), true)
                addText(if (characterName.isEmpty()) "当前账号尚无角色，请先创建人物。" else "已创建角色：$characterName（$characterClass）")
                if (characterName.isNotEmpty()) addButton("选择 $characterName") { showFlowScene("beforeGame") }
                addButton("创建人物") { showFlowScene("createCharacter") }
                addButton("返回登录") { showFlowScene("login") }
            }
            "createCharacter" -> {
                addText("创建人物", 19f, 0xffe6d2a6.toInt(), true)
                addText("选择职业并填写角色名称。角色数据暂存在本地。")
                val name = field("人物名称", initial = characterName)
                val classes = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
                listOf("战士", "法师", "道士").forEach { role ->
                    classes.addView(stoneButton(role, { characterClass = role; showFlowScene("createCharacter") }),
                        android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), dp(8), dp(2), dp(4)) })
                }
                panel.addView(classes)
                addText("当前职业：$characterClass")
                addButton("确认创建") {
                    val n = name.text.toString().trim()
                    if (n.isBlank() || n.length > 12) addText("人物名称不能为空，且最多 12 个字符。", 13f, 0xffffb18c.toInt())
                    else { characterName = n; showFlowScene("character") }
                }
                addButton("返回选人") { showFlowScene("character") }
            }
            "beforeGame" -> {
                addText("进入游戏前", 19f, 0xffe6d2a6.toInt(), true)
                addText("区服：经典一区（本地模拟）\n人物：$characterName\n职业：$characterClass")
                addText("确认人物信息后继续。")
                addButton("确认进入") { showFlowScene("notice") }
                addButton("返回选人") { showFlowScene("character") }
            }
            "notice" -> {
                addText("游戏公告", 19f, 0xffe6d2a6.toInt(), true)
                addText("公告牌\n\n欢迎进入东夷蛮荒。当前版本正在进行 Android 客户端资源与渲染引擎适配。\n\n本版为本地流程演示：账号、角色与服务器通信尚未接入，地图素材和移动功能仍在持续验证。")
                addButton("我已阅读，进入游戏") {
                    playOfficialBgm("wav/Field2.wav")
                    flowLayer.visibility = View.GONE
                    gameStage.visibility = View.VISIBLE
                }
                addButton("返回进入确认") { showFlowScene("beforeGame") }
            }
        }
    }

    private fun showDoorScene(parentGeneration: Int) {
        if (parentGeneration != flowGeneration) return
        flowGeneration++
        val generation = flowGeneration
        flowLayer.removeAllViews()
        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(24), dp(22), dp(24))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xff090c0a.toInt(), 0xff383226.toInt(), 0xff090c0a.toInt()))
        }
        root.addView(TextView(this).apply {
            text = "石门开启"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(0xffe1c995.toInt())
            typeface = Typeface.DEFAULT_BOLD
        }, android.widget.LinearLayout.LayoutParams(-1, dp(58)))
        val gate = GateAnimationView(this)
        root.addView(gate, android.widget.LinearLayout.LayoutParams(-1, dp(250)))
        root.addView(TextView(this).apply {
            text = "正在开启古老的石门……"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xffc5b58f.toInt())
        }, android.widget.LinearLayout.LayoutParams(-1, dp(48)))
        root.addView(stoneButton("跳过动画", { if (generation == flowGeneration) showFlowScene("character") }),
            android.widget.LinearLayout.LayoutParams(-1, -2))
        flowLayer.addView(root, FrameLayout.LayoutParams(-1, -1))
        fun tick(frame: Int, frames: List<Bitmap>) {
            if (generation != flowGeneration || flowLayer.visibility != View.VISIBLE) return
            gate.frames = frames
            gate.frame = frame
            gate.invalidate()
            if (frame < 9) flowHandler.postDelayed({ tick(frame + 1, frames) }, 300L)
            else flowHandler.postDelayed({ if (generation == flowGeneration) showFlowScene("character") }, 350L)
        }
        // Original IntroScn.pas uses ChrSel.wil images 23..32 (10 frames).
        // Some custom-library clients place the same sequence at Prguse[84..93].
        wilDecodeExecutor.execute {
            val root = Environment.getExternalStorageDirectory().absolutePath + "/mir2"
            fun readSequence(library: String, first: Int): List<Bitmap> {
                val decoded = ArrayList<Bitmap>(10)
                for (index in first until first + 10) {
                    val packed = nativeDecodeWilImage(root, library, index) ?: continue
                    if (packed.size < 3 || packed[0] <= 0 || packed[1] <= 0 ||
                        packed.size != 2 + packed[0] * packed[1]) continue
                    decoded.add(Bitmap.createBitmap(packed, 2, packed[0], packed[0], packed[1], Bitmap.Config.ARGB_8888))
                }
                return decoded
            }
            var frames = readSequence("ChrSel", 23)
            if (frames.size != 10) frames = readSequence("Prguse", 84)
            runOnUiThread {
                if (generation == flowGeneration) tick(0, frames)
            }
        }
    }

    private fun playOfficialBgm(relativePath: String) {
        try {
            val file = java.io.File(Environment.getExternalStorageDirectory(), "mir2/$relativePath")
            if (!file.isFile) return
            bgmPlayer?.release()
            bgmPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Official BGM unavailable: $relativePath", e)
        }
    }

    private class GateAnimationView(context: Context) : View(context) {
        var frame: Int = 0
        var frames: List<Bitmap> = emptyList()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (frames.size == 10) {
                val bitmap = frames[frame.coerceIn(0, 9)]
                val scale = min(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
                val dw = bitmap.width * scale
                val dh = bitmap.height * scale
                val dst = RectF((width - dw) / 2f, (height - dh) / 2f,
                    (width + dw) / 2f, (height + dh) / 2f)
                canvas.drawColor(Color.BLACK)
                canvas.drawBitmap(bitmap, null, dst, paint)
                return
            }
            val w = width.toFloat()
            val h = height.toFloat()
            paint.color = 0xff151711.toInt()
            canvas.drawRect(0f, 0f, w, h, paint)
            val opening = frame / 9f
            val center = w / 2f
            val half = w * 0.37f
            val shift = half * opening
            paint.color = 0xff74664d.toInt()
            canvas.drawRect(center - half - shift, h * .12f, center - shift, h * .88f, paint)
            canvas.drawRect(center + shift, h * .12f, center + half + shift, h * .88f, paint)
            paint.color = 0xffb09a6b.toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = resources.displayMetrics.density * 3f
            canvas.drawRect(center - half - shift, h * .12f, center - shift, h * .88f, paint)
            canvas.drawRect(center + shift, h * .12f, center + half + shift, h * .88f, paint)
            paint.style = Paint.Style.FILL
            paint.color = 0xff342f24.toInt()
            for (i in 0..5) {
                val y = h * (.2f + i * .12f)
                canvas.drawLine(center - half - shift, y, center - shift, y, paint)
                canvas.drawLine(center + shift, y, center + half + shift, y, paint)
            }
            paint.color = 0xffe0c58d.toInt()
            paint.textSize = resources.displayMetrics.density * 12f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("石门动画 " + (frame + 1) + "/10", center, h * .96f, paint)
        }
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
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()) {
                loadActiveWilArtwork()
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
        bgmPlayer?.release()
        bgmPlayer = null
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
