package com.mir2.android

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.BitmapFactory
import android.widget.ImageView
import android.text.TextWatcher
import android.text.Editable
import android.view.*
import android.widget.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class FitCenterBitmapDrawable(private val bitmap: Bitmap) : android.graphics.drawable.Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0 || bitmap.isRecycled) return
        val scale = minOf(b.width().toFloat() / bitmap.width, b.height().toFloat() / bitmap.height)
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        val left = b.left + (b.width() - w) / 2f
        val top = b.top + (b.height() - h) / 2f
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + w, top + h), paint)
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("mir2_control", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val logs = mutableListOf<String>()
    private val fields = mutableMapOf<String, EditText>()
    private val checkFields = mutableMapOf<String, CheckBox>()
    private val spinnerFields = mutableMapOf<String, Spinner>()
    private val radioSettings = mutableMapOf<String, () -> Boolean>()
    private val seekFields = mutableMapOf<String, SeekBar>()
    private lateinit var root: LinearLayout
    private lateinit var content: FrameLayout
    private lateinit var footer: TextView
    private lateinit var logText: TextView
    private lateinit var clientPage: ScrollView
    private lateinit var m2Page: ScrollView
    private lateinit var servicePage: ScrollView
    private var page = 0
    private var running = false
    private var generation = 0
    private var lastTap = 0L
    private var autoScroll = true
    private var m2Status: TextView? = null
    private val tabButtons = mutableListOf<Button>()
    private val serviceLights = mutableListOf<TextView>()
    private val serviceStateLabels = mutableListOf<TextView>()
    private var simulatedPlayers = 0
    private var simulatedMonsters = 0
    private var blinkPhase = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(20, 16, 13)
        window.navigationBarColor = Color.rgb(20, 16, 13)
        buildUi()
        appendLog("控制中心已启动。")
        appendLog("配置存储：本地 SharedPreferences。")
        appendLog("龍图标资源：已从原始素材加载。")
        appendLog("UI 皮肤已加载：原始标题横幅、三页导航按钮和石纹面板纹理。")
        showPage(0)
    }

    // Compact all layout dimensions uniformly; image drawables retain their intrinsic aspect ratio.
    private fun dp(v: Int) = (v * resources.displayMetrics.density * 0.82f).toInt()
    private fun font(v: Float) = v * 0.90f
    private val skinPanelBitmap by lazy { BitmapFactory.decodeResource(resources, R.drawable.mir2_skin_panel) }
    private val skinHeaderBitmap by lazy { BitmapFactory.decodeResource(resources, R.drawable.mir2_skin_header) }
    private val tabNormalBitmaps by lazy { intArrayOf(R.drawable.mir2_tab_client, R.drawable.mir2_tab_m2, R.drawable.mir2_tab_service).map { BitmapFactory.decodeResource(resources, it) } }
    private val tabActiveBitmaps by lazy { intArrayOf(R.drawable.mir2_tab_client_active, R.drawable.mir2_tab_m2_active, R.drawable.mir2_tab_service_active).map { BitmapFactory.decodeResource(resources, it) } }
    private val saveButtonBitmap by lazy { BitmapFactory.decodeResource(resources, R.drawable.mir2_action_save) }
    private val saveButtonActiveBitmap by lazy { BitmapFactory.decodeResource(resources, R.drawable.mir2_action_save_active) }
    private val resetButtonBitmap by lazy { BitmapFactory.decodeResource(resources, R.drawable.mir2_action_reset) }
    private val checkboxCheckedBitmap by lazy { BitmapFactory.decodeResource(resources, R.drawable.mir2_checkbox_checked) }
    private val checkboxUncheckedBitmap by lazy { BitmapFactory.decodeResource(resources, R.drawable.mir2_checkbox_unchecked) }
    private val sliderThumbBitmap by lazy { BitmapFactory.decodeResource(resources, R.drawable.mir2_slider_thumb) }
    private fun fitted(bitmap: Bitmap): android.graphics.drawable.Drawable = FitCenterBitmapDrawable(bitmap)
    private fun panelBg(): android.graphics.drawable.Drawable {
        val texture = BitmapDrawable(resources, skinPanelBitmap).mutate()
        val frame = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            cornerRadius = dp(5).toFloat()
            setStroke(dp(2), Color.rgb(145, 104, 58))
        }
        return android.graphics.drawable.LayerDrawable(arrayOf(texture, frame))
    }
    private fun skinTab(index: Int, active: Boolean): android.graphics.drawable.Drawable {
        val bitmap = if (active) tabActiveBitmaps[index] else tabNormalBitmaps[index]
        return fitted(bitmap)
    }
    private fun carvedFrame(primary: Boolean, field: Boolean = false): android.graphics.drawable.Drawable {
        val top = if (field) Color.rgb(12, 11, 10) else if (primary) Color.rgb(150, 31, 18) else Color.rgb(78, 58, 42)
        val bottom = if (field) Color.rgb(35, 27, 21) else if (primary) Color.rgb(62, 8, 7) else Color.rgb(24, 19, 16)
        val outer = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
            cornerRadius = dp(if (field) 4 else 5).toFloat()
            setStroke(dp(2), Color.rgb(75, 49, 29))
        }
        val inner = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT)).apply {
            cornerRadius = dp(3).toFloat()
            setStroke(dp(1), Color.rgb(213, 169, 94))
        }
        return android.graphics.drawable.LayerDrawable(arrayOf(outer, android.graphics.drawable.InsetDrawable(inner, dp(3))))
    }
    private fun editBg() = panelBg()
    private fun label(s: String, size: Float = 13f, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = font(size); setTextColor(color)
            typeface = if (bold) Typeface.create("serif", Typeface.BOLD) else Typeface.DEFAULT
            gravity = Gravity.CENTER_VERTICAL
        }
    private fun button(s: String, primary: Boolean = false, click: () -> Unit) = Button(this).apply {
        textSize = font(13f); isAllCaps = false
        val atlasButton = when (s) {
            "保存设置" -> saveButtonBitmap
            "恢复默认" -> resetButtonBitmap
            else -> null
        }
        if (atlasButton != null) {
            text = ""
            background = android.graphics.drawable.StateListDrawable().apply {
                if (s == "保存设置") {
                    addState(intArrayOf(android.R.attr.state_pressed), fitted(saveButtonActiveBitmap))
                }
                addState(intArrayOf(), fitted(atlasButton))
            }
            setPadding(0, 0, 0, 0)
        } else {
            text = s
            setTextColor(Color.rgb(255, 222, 151))
            background = carvedFrame(primary)
        }
        setOnClickListener { saveAllSettings(updateStatus = s != "启动游戏"); click() }
    }
    private fun card(title: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = panelBg()
            setPadding(dp(10), dp(7), dp(10), dp(9))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) }
        }
        val titleBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(112, 24, 17), Color.rgb(38, 21, 17))).apply {
                cornerRadius = dp(3).toFloat()
                setStroke(dp(1), Color.rgb(165, 119, 62))
            }
            setPadding(dp(4), 0, dp(5), 0)
        }
        titleBar.addView(DragonArt(this), LinearLayout.LayoutParams(dp(34), dp(30)))
        titleBar.addView(label(title, 14f, Color.rgb(255, 224, 145), true),
            LinearLayout.LayoutParams(0, dp(32), 1f))
        box.addView(titleBar, LinearLayout.LayoutParams(-1, dp(34)).apply { bottomMargin = dp(5) })
        return box
    }
    private fun scrollPage() = ScrollView(this).apply {
        isFillViewport = true; clipToPadding = false; setPadding(0, dp(3), 0, dp(8))
    }
    private fun field(caption: String, key: String, default: String): LinearLayout {
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        line.addView(label(caption, 12f, Color.WHITE, true),
            LinearLayout.LayoutParams(dp(94), dp(44)))
        val input = EditText(this).apply {
            setSingleLine(true); textSize = font(13f); setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY); background = editBg()
            setPadding(dp(9), 0, dp(8), 0)
            setText(prefs.getString(key, default)); imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        }
        fields[key] = input
        // Persist the completed value when focus leaves; no disk write for every keystroke.
        input.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) saveAllSettings()
        }
        line.addView(input, LinearLayout.LayoutParams(0, dp(42), 1f))
        line.setPadding(0, dp(3), 0, dp(3))
        return line
    }
    private fun check(caption: String, key: String, default: Boolean): CheckBox {
        val control = CheckBox(this).apply {
        text = caption; textSize = font(12f); setTextColor(Color.WHITE)
        buttonDrawable = android.graphics.drawable.StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), BitmapDrawable(resources, checkboxCheckedBitmap))
            addState(intArrayOf(), BitmapDrawable(resources, checkboxUncheckedBitmap))
        }
        isChecked = prefs.getBoolean(key, default); tag = key
        setOnCheckedChangeListener { _, _ -> saveAllSettings() }
        }
        checkFields[key] = control
        return control
    }
    private fun spinner(values: List<String>, key: String, default: Int): Spinner {
        val sp = Spinner(this)
        sp.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, values) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE); textSize = font(13f); setPadding(dp(9), dp(7), dp(9), dp(7))
                    setBackgroundColor(Color.rgb(31, 24, 19))
                }
            override fun getDropDownView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
                (super.getDropDownView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE); textSize = font(14f); setPadding(dp(12), dp(11), dp(12), dp(11))
                    setBackgroundColor(Color.rgb(31, 24, 19))
                }
        }
        sp.setSelection(prefs.getInt(key, default).coerceIn(0, values.size - 1))
        sp.background = editBg(); sp.tag = key
        spinnerFields[key] = sp
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                saveAllSettings()
            }
        }
        return sp
    }
    private fun saveAllSettings(updateStatus: Boolean = true) {
        val e = prefs.edit()
        fields.forEach { (key, input) -> e.putString(key, input.text?.toString()?.trim() ?: "") }
        checkFields.forEach { (key, control) -> e.putBoolean(key, control.isChecked) }
        spinnerFields.forEach { (key, control) -> e.putInt(key, control.selectedItemPosition) }
        radioSettings.forEach { (key, selected) -> e.putBoolean(key, selected()) }
        seekFields.forEach { (key, control) -> e.putInt(key, control.progress) }
        e.apply()
        if (updateStatus && ::footer.isInitialized) footer.text = "配置状态：已保存    ·    " + clock()
    }

    private fun save(keys: List<String>, checks: List<CheckBox>, spinners: List<Spinner>) {
        saveAllSettings()
        appendLog("配置已保存。")
        footer.text = "配置状态：已保存    ·    " + clock()
        Toast.makeText(this, "配置已保存", Toast.LENGTH_SHORT).show()
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(22, 18, 16))
            setPadding(dp(7), dp(7), dp(7), dp(5))
        }
        val header = FrameLayout(this).apply {
            background = fitted(skinHeaderBitmap)
        }
        root.addView(header, LinearLayout.LayoutParams(-1, dp(54)))
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
        }
        tabButtons.clear()
        repeat(3) { i ->
            val tab = Button(this).apply {
                text = ""
                minHeight = 0; minWidth = 0
                setPadding(0, 0, 0, 0)
                background = skinTab(i, i == page)
                setOnClickListener { saveAllSettings(); showPage(i) }
            }
            tabButtons.add(tab)
            tabs.addView(tab, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                if (i > 0) leftMargin = dp(4)
            })
        }
        root.addView(tabs)
        content = FrameLayout(this).apply { background = panelBg() }
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        footer = label("连接状态：未启动    ·    配置保存在本机", 10.5f, Color.rgb(255, 213, 132))
        footer.setPadding(dp(8), dp(7), dp(8), dp(7)); footer.background = panelBg()
        root.addView(footer, LinearLayout.LayoutParams(-1, dp(39)))
        setContentView(root)
        clientPage = buildClientPage()
        m2Page = buildM2Page()
        servicePage = buildServicePage()
    }

    private fun buildClientPage(): ScrollView {
        val scroll = scrollPage()
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val server = card("客户端连接设置")
        server.addView(field("服务器地址", "client_host", "127.0.0.1"))
        server.addView(field("服务器端口", "client_port", "7000"))
        server.addView(field("素材目录", "asset_root", "/storage/emulated/0/mir2"))
        body.addView(server)
        val display = card("画面与显示")
        val radios = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val full = RadioButton(this).apply { text = "全屏模式"; textSize = 12f; setTextColor(Color.WHITE); id = View.generateViewId() }
        val windowed = RadioButton(this).apply { text = "窗口模式"; textSize = 12f; setTextColor(Color.WHITE); id = View.generateViewId() }
        radios.addView(full); radios.addView(windowed)
        radios.check(if (prefs.getBoolean("fullscreen", true)) full.id else windowed.id)
        radioSettings["fullscreen"] = { radios.checkedRadioButtonId == full.id }
        radios.setOnCheckedChangeListener { _, _ -> saveAllSettings() }
        display.addView(radios)
        display.addView(label("画面质量", 12f, Color.rgb(239, 222, 187), true))
        val quality = spinner(listOf("低画质", "标准画质", "高画质", "极高画质"), "quality", 2)
        display.addView(quality, LinearLayout.LayoutParams(-1, dp(42)))
        body.addView(display)
        val audio = card("音效设置")
        val music = check("背景音乐", "music_enabled", true)
        val sound = check("游戏音效", "sound_enabled", true)
        audio.addView(music); audio.addView(sound)
        audio.addView(label("音效音量", 12f, Color.rgb(239, 222, 187), true))
        val volume = SeekBar(this).apply {
            max = 100; progress = prefs.getInt("volume", 75)
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(235, 190, 83))
            thumb = BitmapDrawable(resources, sliderThumbBitmap)
            thumbOffset = dp(12)
            splitTrack = false
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, value: Int, fromUser: Boolean) { if (fromUser) saveAllSettings() }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        seekFields["volume"] = volume
        audio.addView(volume); body.addView(audio)
        val other = card("启动与保存选项")
        val remember = check("记住设置", "remember_settings", true)
        val autoLogin = check("启动时自动连接", "auto_login", false)
        other.addView(remember); other.addView(autoLogin)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("启动游戏", true) {
            saveAllSettings(updateStatus = false)
            appendLog("客户端启动请求：配置已保存，正在进入原生游戏引擎。")
            startGameClient()
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
        actions.addView(button("恢复默认") {
            fields["client_host"]?.setText("127.0.0.1"); fields["client_port"]?.setText("7000")
            fields["asset_root"]?.setText("/storage/emulated/0/mir2")
            full.isChecked = true; quality.setSelection(2); volume.progress = 75
            music.isChecked = true; sound.isChecked = true; remember.isChecked = true; autoLogin.isChecked = false
            saveAllSettings()
        }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { leftMargin = dp(7) })
        other.addView(actions); body.addView(other)
        scroll.addView(body); return scroll
    }

    private fun buildM2Page(): ScrollView {
        val scroll = scrollPage()
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val server = card("M2 服务端参数")
        m2Status = label(if (running) "当前状态：模拟运行中" else "当前状态：已停止（本地模拟管理）", 12f, if (running) Color.GREEN else Color.rgb(255, 207, 110), true)
        server.addView(m2Status)
        server.addView(field("监听地址", "m2_host", "127.0.0.1"))
        server.addView(field("监听端口", "m2_port", "7000"))
        server.addView(field("数据库目录", "db_path", "./DB"))
        server.addView(field("游戏名称", "game_name", "东夷蛮荒"))
        server.addView(field("游戏端口", "game_port", "7100"))
        server.addView(field("地图目录", "map_path", "./mir2/map"))
        body.addView(server)
        val db = card("数据库与启动选项")
        db.addView(label("数据库类型", 12f, Color.rgb(239, 222, 187), true))
        val dbType = spinner(listOf("SQLite", "自定义 DB", "原版目录数据库"), "db_type", 0)
        db.addView(dbType, LinearLayout.LayoutParams(-1, dp(42)))
        val auto = check("启动时自动加载（本地模拟）", "m2_auto_start", false)
        db.addView(auto)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("保存设置", true) {
            save(listOf("m2_host", "m2_port", "db_path", "game_name", "game_port", "map_path"), listOf(auto), listOf(dbType))
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        actions.addView(button("恢复默认") {
            val defaults = mapOf("m2_host" to "127.0.0.1", "m2_port" to "7000", "db_path" to "./DB", "game_name" to "东夷蛮荒", "game_port" to "7100", "map_path" to "./mir2/map")
            defaults.forEach { (k,v) -> fields[k]?.setText(v) }; dbType.setSelection(0); auto.isChecked = false
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(7) })
        db.addView(actions); body.addView(db)
        val controls = card("服务控制")
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(button("启动", true) { startLocalServices() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        buttons.addView(button("停止") { stopLocalServices() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(5) })
        buttons.addView(button("重启") { stopLocalServices(); handler.postDelayed({ startLocalServices() }, 350) }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(5) })
        controls.addView(buttons); body.addView(controls)
        scroll.addView(body); return scroll
    }

    private fun buildServicePage(): ScrollView {
        val scroll = scrollPage()
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val status = card("服务运行状态")
        serviceLights.clear(); serviceStateLabels.clear()
        listOf("登录网关 (LoginGate)    端口:7000", "游戏网关 (GameGate)    端口:7200",
            "选服网关 (SelGate)    端口:7100", "登录服务器 (LoginSvr)    端口:5500",
            "游戏服务器 (GameSvr)    端口:5000", "数据库服务器 (DBSvr)    端口:无").forEach { name ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val light = label("●", 16f, if (running) Color.GREEN else Color.GRAY, true)
            serviceLights.add(light)
            line.addView(light, LinearLayout.LayoutParams(dp(24), dp(31)))
            line.addView(label(name, 11.5f, Color.WHITE), LinearLayout.LayoutParams(0, dp(31), 1f))
            val state = label(if (running) "运行中" else "已停止", 11f, if (running) Color.GREEN else Color.LTGRAY)
            serviceStateLabels.add(state); line.addView(state); status.addView(line)
        }
        body.addView(status)
        val info = card("运行信息")
        info.addView(label("运行模式：本地模拟监控（尚未连接真实 M2 进程）", 11f, Color.rgb(255, 207, 110)))
        info.addView(label("在线人物：$simulatedPlayers 人     怪物活动：$simulatedMonsters 只", 12f, Color.WHITE, true))
        info.addView(label("统计值为演示数据；接入真实服务端后才显示实际在线与刷怪数据。", 10f, Color.LTGRAY))
        body.addView(info)
        val logCard = card("实时日志输出")
        logCard.addView(label("双击日志窗口放大；在放大页再次双击即可缩小。", 10.5f, Color.rgb(255, 224, 145)))
        val logScroll = ScrollView(this).apply {
            background = GradientDrawable().apply { setColor(Color.rgb(12, 11, 10)); cornerRadius = dp(3).toFloat(); setStroke(dp(1), Color.rgb(154, 112, 61)) }
            setPadding(dp(7), dp(5), dp(7), dp(5)); isFillViewport = true
        }
        logText = label("", 10.5f, Color.rgb(125, 211, 236)).apply {
            typeface = Typeface.MONOSPACE; setPadding(dp(3), dp(3), dp(3), dp(3))
            setOnTouchListener { _, ev ->
                if (ev.action == MotionEvent.ACTION_UP) {
                    val t = SystemClock.elapsedRealtime()
                    if (t - lastTap < 350) openExpandedLog()
                    lastTap = t
                }
                true
            }
        }
        logScroll.addView(logText)
        logCard.addView(logScroll, LinearLayout.LayoutParams(-1, dp(235)))
        val auto = check("日志自动滚动", "log_auto_scroll", true)
        autoScroll = prefs.getBoolean("log_auto_scroll", true); auto.isChecked = autoScroll
        auto.setOnCheckedChangeListener { _, checked -> autoScroll = checked; saveAllSettings() }
        logCard.addView(auto); body.addView(logCard)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("启动服务", true) { startLocalServices() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        actions.addView(button("停止服务") { stopLocalServices() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(7) })
        body.addView(actions)
        scroll.addView(body); return scroll
    }

    private fun showPage(index: Int) {
        page = index
        tabButtons.forEachIndexed { i, tab ->
            tab.background = skinTab(i, i == index)
        }
        content.removeAllViews()
        val selected = when (index) { 0 -> clientPage; 1 -> m2Page; else -> servicePage }
        content.addView(selected, FrameLayout.LayoutParams(-1, -1))
        if (index == 2) renderLog()
    }
    private fun clock() = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    private fun appendLog(s: String) {
        logs.add("[" + clock() + "] " + s)
        if (logs.size > 1200) logs.removeAt(0)
        if (::logText.isInitialized) renderLog()
    }
    private fun renderLog() {
        if (!::logText.isInitialized) return
        logText.text = logs.joinToString("\n")
        if (autoScroll) logText.post { (logText.parent as? ScrollView)?.fullScroll(View.FOCUS_DOWN) }
    }
    private fun openExpandedLog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(14, 12, 11)); setPadding(dp(12), dp(12), dp(12), dp(12)) }
        box.addView(label("龍  服务运行日志  ·  双击缩小", 17f, Color.rgb(255, 224, 145), true), LinearLayout.LayoutParams(-1, dp(44)))
        val sc = ScrollView(this).apply { isFillViewport = true }
        val full = label(logs.joinToString("\n"), 12f, Color.rgb(125, 211, 236)).apply {
            typeface = Typeface.MONOSPACE; setPadding(dp(7), dp(7), dp(7), dp(7))
            setOnTouchListener { _, ev ->
                if (ev.action == MotionEvent.ACTION_UP) {
                    val t = SystemClock.elapsedRealtime()
                    if (t - lastTap < 350) dialog.dismiss()
                    lastTap = t
                }; true
            }
        }
        sc.addView(full); box.addView(sc, LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setContentView(box); dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        full.post { sc.fullScroll(View.FOCUS_DOWN) }
    }

    private fun startGameClient() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            footer.text = "客户端状态：需要授予素材目录访问权限"
            appendLog("首次启动需要允许访问 /storage/emulated/0/mir2。请在系统页面开启“允许访问所有文件”后返回，再点击启动游戏。")
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
            return
        }
        val assetRoot = prefs.getString("asset_root", "/storage/emulated/0/mir2") ?: "/storage/emulated/0/mir2"
        val rootDir = File(assetRoot)
        val requiredDirs = listOf("Data", "Map", "Wav")
        val invalidDirs = requiredDirs.filter { name ->
            try {
                val dir = File(rootDir, name)
                !dir.exists() || !dir.isDirectory || !dir.canRead()
            } catch (_: SecurityException) {
                true
            }
        }
        if (!rootDir.isDirectory || !rootDir.canRead() || invalidDirs.isNotEmpty()) {
            val detail = if (!rootDir.isDirectory || !rootDir.canRead())
                "素材根目录不可访问：$assetRoot"
            else "以下资源目录缺失或不可读：${invalidDirs.joinToString(", ")}"
            footer.text = "客户端状态：资源目录检查未通过"
            appendLog(detail)
            android.app.AlertDialog.Builder(this)
                .setTitle("Mir2 资源目录检查")
                .setMessage(detail + "\\n请确认目录结构为 mir2/Data、mir2/Map、mir2/Wav，并授予文件访问权限。")
                .setPositiveButton("确定", null)
                .show()
            return
        }
        appendLog("资源目录检查通过：Data / Map / Wav。启动阶段不执行全盘扫描。")
        val intent = Intent(this, NativeGameActivity::class.java).apply {
            putExtra("asset_root", assetRoot)
            putExtra("client_host", prefs.getString("client_host", "127.0.0.1"))
            putExtra("client_port", prefs.getString("client_port", "7000"))
        }
        footer.text = "客户端状态：正在启动原生游戏引擎"
        appendLog("进入原生 C++ / OpenGL ES 游戏画布。素材目录：" + assetRoot)
        startActivity(intent)
    }

    private fun startLocalServices() {
        if (running) { appendLog("启动请求忽略：本地模拟服务已在运行。"); return }
        running = true; generation++
        simulatedPlayers = 1; simulatedMonsters = 12
        refreshServiceUi(); startStatusBlink()
        val token = generation
        footer.text = "服务状态：正在加载资源（本地模拟）"
        appendLog("M2Server 启动请求。")
        appendLog("读取服务器配置：" + prefs.getString("m2_host", "127.0.0.1") + ":" + prefs.getString("m2_port", "7000"))
        val rootDir = File(prefs.getString("asset_root", "/storage/emulated/0/mir2") ?: "/storage/emulated/0/mir2")
        val mapDir = File(prefs.getString("map_path", "./mir2/map") ?: "./mir2/map")
        val stages = listOf("初始化服务运行环境...", "正在读取物品数据库配置...", "正在加载地图索引与地图目录...",
            "正在加载怪物刷新配置...", "正在加载 NPC 与任务配置...", "正在初始化登录网关 LoginGate...",
            "正在初始化游戏网关 GameGate...", "正在初始化选服网关 SelGate...",
            "正在初始化 LoginSvr / GameSvr...", "启动流程完成（本地模拟模式，未创建真实服务器进程）。")
        stages.forEachIndexed { i, message ->
            handler.postDelayed({
                if (token != generation || !running) return@postDelayed
                appendLog(message)
                if (i == 2) {
                    appendLog("素材根目录：" + rootDir.absolutePath + "；存在=" + rootDir.exists())
                    appendLog("地图目录：" + mapDir.absolutePath + "；存在=" + mapDir.exists())
                    if (!rootDir.isDirectory || !rootDir.canRead()) {
                        appendLog("警告：素材根目录不可用或不可读，请检查 /mir2 目录权限。")
                    } else {
                        listOf("Data", "Map", "Wav").forEach { name ->
                            val folder = File(rootDir, name)
                            val readable = try {
                                folder.exists() && folder.isDirectory && folder.canRead()
                            } catch (_: SecurityException) {
                                false
                            }
                            appendLog("资源目录 " + name + "：" +
                                if (readable) "存在且可读" else "缺失、类型错误或不可读")
                        }
                        appendLog("启动阶段仅完成目录校验；WIL/WIX、MAP、WAV 均按需读取，不执行全盘预扫描。")
                    }
                }
                if (i == stages.lastIndex) {
                    footer.text = "服务状态：本地模拟运行中    ·    " + clock()
                    appendLog("模拟统计初始化：在线人物 $simulatedPlayers 人，活动怪物 $simulatedMonsters 只。")
                    startSimulationCounters()
                    appendLog("说明：当前日志和统计为模拟数据，不是原版 M2 实际输出。")
                }
            }, i * 650L)
        }
    }
    private var counterTick = 0
    private val counterRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            counterTick++
            simulatedPlayers = 1 + (counterTick / 3) % 8
            simulatedMonsters = 12 + (counterTick * 3) % 47
            if (page == 2) { servicePage = buildServicePage(); showPage(2) }
            if (counterTick % 2 == 0) appendLog("模拟运行统计：在线人物 $simulatedPlayers 人，地图活动怪物 $simulatedMonsters 只。")
            handler.postDelayed(this, 5000L)
        }
    }
    private fun startSimulationCounters() { handler.removeCallbacks(counterRunnable); handler.postDelayed(counterRunnable, 5000L) }
    private val blinkRunnable = object : Runnable {
        override fun run() {
            if (!running) {
                serviceLights.forEach { it.setTextColor(Color.GRAY); it.alpha = 1f }
                serviceStateLabels.forEach { it.setTextColor(Color.LTGRAY) }
                return
            }
            blinkPhase++
            serviceLights.forEachIndexed { i, light ->
                val period = intArrayOf(2, 3, 4, 2, 5, 6)[i % 6]
                val on = blinkPhase % period != 0
                light.setTextColor(if (on) Color.rgb(46, 255, 65) else Color.rgb(20, 76, 25))
                light.alpha = if (on) 1f else 0.45f
            }
            serviceStateLabels.forEach { it.setTextColor(Color.rgb(72, 255, 84)) }
            handler.postDelayed(this, 300L)
        }
    }
    private fun startStatusBlink() { handler.removeCallbacks(blinkRunnable); handler.post(blinkRunnable) }
    private fun refreshServiceUi() {
        m2Status?.text = if (running) "当前状态：模拟运行中" else "当前状态：已停止（本地模拟管理）"
        m2Status?.setTextColor(if (running) Color.GREEN else Color.rgb(255, 207, 110))
        if (::servicePage.isInitialized && page == 2) {
            servicePage = buildServicePage()
            showPage(2)
        }
    }
    private fun stopLocalServices() {
        generation++
        if (!running) { appendLog("停止请求：服务当前未运行。"); return }
        running = false
        handler.removeCallbacks(counterRunnable); handler.removeCallbacks(blinkRunnable)
        simulatedPlayers = 0; simulatedMonsters = 0
        footer.text = "连接状态：已停止"; refreshServiceUi()
        appendLog("收到停止命令，正在关闭本地模拟服务...")
        appendLog("LoginGate / GameGate / SelGate 已停止。")
        appendLog("M2Server 模拟运行流程已结束。")
    }
    override fun onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy() }
    override fun onBackPressed() { if (page != 0) showPage(0) else super.onBackPressed() }
}

private class DragonArt(context: android.content.Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.save(); canvas.scale(width / 100f, height / 88f)
        val gold = Color.rgb(224, 176, 88)
        val dark = Color.rgb(91, 49, 23)
        val head = Path().apply {
            moveTo(12f, 62f); cubicTo(18f, 48f, 31f, 43f, 44f, 46f)
            cubicTo(39f, 38f, 37f, 31f, 43f, 23f); cubicTo(49f, 28f, 54f, 30f, 62f, 27f)
            cubicTo(57f, 37f, 59f, 43f, 69f, 47f); cubicTo(79f, 43f, 84f, 37f, 89f, 30f)
            cubicTo(88f, 45f, 80f, 56f, 68f, 60f); cubicTo(54f, 68f, 37f, 65f, 28f, 73f)
            cubicTo(22f, 69f, 17f, 66f, 12f, 62f); close()
        }
        paint.style = Paint.Style.FILL; paint.color = Color.argb(95, 0, 0, 0); canvas.drawPath(head, paint)
        paint.style = Paint.Style.STROKE; paint.strokeJoin = Paint.Join.ROUND; paint.strokeWidth = 2.6f; paint.color = dark; canvas.drawPath(head, paint)
        paint.strokeWidth = 1.35f; paint.color = gold; canvas.drawPath(head, paint)
        val curves = listOf(
            Path().apply { moveTo(43f, 24f); cubicTo(34f, 12f, 23f, 13f, 17f, 4f); cubicTo(35f, 7f, 43f, 12f, 48f, 22f) },
            Path().apply { moveTo(60f, 28f); cubicTo(68f, 14f, 82f, 15f, 94f, 7f); cubicTo(87f, 23f, 77f, 28f, 63f, 34f) },
            Path().apply { moveTo(16f, 60f); cubicTo(3f, 54f, 4f, 44f, 1f, 36f); cubicTo(13f, 41f, 19f, 48f, 24f, 54f) },
            Path().apply { moveTo(31f, 70f); cubicTo(39f, 81f, 53f, 82f, 66f, 74f); cubicTo(75f, 68f, 84f, 70f, 94f, 80f) },
            Path().apply { moveTo(50f, 48f); cubicTo(56f, 42f, 65f, 43f, 68f, 50f); cubicTo(64f, 58f, 55f, 58f, 50f, 52f) },
            Path().apply { moveTo(26f, 55f); cubicTo(35f, 49f, 43f, 51f, 48f, 57f) }
        )
        curves.forEach { paint.strokeWidth = 1.5f; paint.color = gold; canvas.drawPath(it, paint) }
        paint.style = Paint.Style.FILL; paint.color = Color.rgb(255, 221, 139); canvas.drawCircle(55f, 39f, 2.1f, paint)
        paint.color = Color.rgb(45, 17, 9); canvas.drawCircle(55f, 39f, .9f, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f; paint.color = gold
        canvas.drawArc(22f, 42f, 52f, 68f, 195f, 125f, false, paint)
        canvas.restore()
    }
}


private class DragonStoneDrawable : android.graphics.drawable.Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val shader = LinearGradient(0f, 0f, 0f, h,
            Color.rgb(65, 51, 39), Color.rgb(20, 17, 15), Shader.TileMode.CLAMP)
        paint.shader = shader
        paint.style = Paint.Style.FILL
        canvas.drawRect(b, paint)
        paint.shader = null
        // Subtle stone grain and chiseled veins.
        paint.strokeWidth = 0.65f
        for (i in 0..9) {
            val y = h * (i + 1) / 11f
            paint.color = Color.argb(if (i % 2 == 0) 25 else 14, 225, 187, 129)
            canvas.drawLine(5f, y, w - 5f, y + ((i % 3) - 1) * 1.4f, paint)
        }
        // Double engraved gold frame.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.rgb(91, 62, 37)
        canvas.drawRect(1f, 1f, w - 1f, h - 1f, paint)
        paint.strokeWidth = 0.9f
        paint.color = Color.rgb(205, 160, 83)
        canvas.drawRect(4f, 4f, w - 4f, h - 4f, paint)
        paint.strokeWidth = 0.55f
        paint.color = Color.rgb(112, 79, 46)
        canvas.drawRect(7f, 7f, w - 7f, h - 7f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        val corners = arrayOf(
            floatArrayOf(12f, 12f, 0f), floatArrayOf(w - 12f, 12f, 90f),
            floatArrayOf(w - 12f, h - 12f, 180f), floatArrayOf(12f, h - 12f, 270f)
        )
        corners.forEach { corner ->
            val cx = corner[0]; val cy = corner[1]
            canvas.save()
            canvas.rotate(corner[2], cx, cy)
            val dragon = Path().apply {
                moveTo(cx - 1f, cy + 14f)
                cubicTo(cx - 12f, cy + 8f, cx - 12f, cy - 2f, cx - 3f, cy - 8f)
                cubicTo(cx + 1f, cy - 13f, cx + 8f, cy - 10f, cx + 12f, cy - 15f)
                cubicTo(cx + 10f, cy - 5f, cx + 3f, cy - 2f, cx + 1f, cy + 3f)
                cubicTo(cx + 10f, cy + 1f, cx + 15f, cy + 6f, cx + 15f, cy + 12f)
                cubicTo(cx + 7f, cy + 7f, cx + 3f, cy + 8f, cx - 1f, cy + 14f)
            }
            paint.strokeWidth = 2.2f
            paint.color = Color.rgb(76, 43, 22)
            canvas.drawPath(dragon, paint)
            paint.strokeWidth = 1.05f
            paint.color = Color.rgb(229, 184, 99)
            canvas.drawPath(dragon, paint)
            val whisker = Path().apply {
                moveTo(cx + 1f, cy + 5f)
                cubicTo(cx + 8f, cy + 12f, cx + 15f, cy + 8f, cx + 17f, cy + 2f)
                moveTo(cx - 2f, cy - 5f)
                cubicTo(cx - 9f, cy - 12f, cx - 15f, cy - 9f, cx - 18f, cy - 15f)
            }
            paint.strokeWidth = 0.9f
            canvas.drawPath(whisker, paint)
            canvas.restore()
        }
        paint.style = Paint.Style.FILL
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}
