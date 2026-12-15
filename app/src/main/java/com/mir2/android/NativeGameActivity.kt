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
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.Button
import android.graphics.Color
import android.text.InputType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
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
    external fun nativeLoadBichMap(rootPath: String): String
    fun loadBichMap(): String = nativeLoadBichMap(assetRoot)
    external fun nativeEnterWorld()
    external fun nativeSetMovement(x: Float, y: Float, running: Boolean)
    external fun nativeSetCollisionDebug(enabled: Boolean)
    external fun nativeSetUiScreen(mode: Int)

    fun loadCharacterSelectionUi(): Boolean {
        val path = File(assetRoot, "Prguse.wil").absolutePath
        val frames = listOf(
            nativeLoadWilFrame(path, 65, 2, 230, 125),
            nativeLoadWilFrame(path, 66, 3, 275, 380),
            nativeLoadWilFrame(path, 67, 4, 465, 380),
            nativeLoadWilFrame(path, 68, 5, 350, 448),
            nativeLoadWilFrame(path, 69, 6, 245, 448),
            nativeLoadWilFrame(path, 70, 7, 455, 448)
        )
        val loaded = frames.all { it }
        nativeSetUiScreen(1)
        return loaded
    }

    fun loadCharacterCreationUi(): Boolean {
        val path = File(assetRoot, "Prguse.wil").absolutePath
        val frames = listOf(
            nativeLoadWilFrame(path, 73, 8, 230, 135),
            nativeLoadWilFrame(path, 74, 9, 270, 285),
            nativeLoadWilFrame(path, 75, 10, 358, 285),
            nativeLoadWilFrame(path, 76, 11, 446, 285),
            nativeLoadWilFrame(path, 77, 12, 330, 375),
            nativeLoadWilFrame(path, 78, 13, 410, 375),
            nativeLoadWilFrame(path, 68, 14, 350, 455),
            nativeLoadWilFrame(path, 64, 15, 500, 150)
        )
        val loaded = frames.all { it }
        nativeSetUiScreen(2)
        return loaded
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        nativeInit(800, 600)
        val bgPath = File(assetRoot, "ChrSel.wil").absolutePath
        val uiPath = File(assetRoot, "Prguse.wil").absolutePath
        val backgroundLoaded = nativeLoadWilFrame(bgPath, 22, 0, 0, 0)
        val panelLoaded = nativeLoadWilFrame(uiPath, 60, 1, 252, 173)
        onAssetStatus(backgroundLoaded && panelLoaded)
    }
    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { nativeResize(width, height) }
    override fun onDrawFrame(gl: GL10?) { nativeRender() }
    companion object { init { System.loadLibrary("mir2engine") } }
}

class NativeGameActivity : Activity() {
    private lateinit var surface: GLSurfaceView
    private lateinit var status: TextView
    private lateinit var userInput: EditText
    private lateinit var passInput: EditText
    private lateinit var renderer: NativeGameRenderer
    private lateinit var rootLayout: FrameLayout
    private var movementOverlay: MovementOverlayView? = null
    private val localData by lazy { getSharedPreferences("mir2_single_player", MODE_PRIVATE) }
    private var activeAccount: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val assetRoot = intent.getStringExtra("asset_root") ?: "/storage/emulated/0/mir2"
        renderer = NativeGameRenderer(assetRoot) { loaded ->
            runOnUiThread {
                status.text = if (loaded) "ChrSel[22] 登录背景 + Prguse[60] 登录面板已加载"
                else "登录素材加载失败：请检查 data 目录内 ChrSel.wil/wix、Prguse.wil/wix"
            }
        }
        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2); setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        val root = FrameLayout(this)
        rootLayout = root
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
        root.addView(userInput); root.addView(passInput)
        status = TextView(this).apply {
            text = "正在读取十周年客户端登录素材…"; textSize = 12f
            setTextColor(Color.rgb(245, 210, 145)); setShadowLayer(4f, 1f, 1f, Color.BLACK)
            setPadding(18, 12, 18, 12); gravity = Gravity.TOP or Gravity.START
        }
        root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.TOP or Gravity.START))
        surface.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) when (renderer.nativeHitTest(event.x, event.y)) {
                3 -> submitLogin()
                4 -> showRegisterDialog()
                5 -> showChangePasswordDialog()
                6 -> finish()
                8 -> showCreateCharacter()
                16 -> showCharacterSelection()
            }
            true
        }
        setContentView(root)
        surface.post { positionLoginInputs() }
    }

    private fun makeInput(password: Boolean) = EditText(this).apply {
        setSingleLine(true); textSize = 10f
        setTextColor(Color.rgb(242, 222, 178)); setHintTextColor(Color.TRANSPARENT)
        setBackgroundColor(Color.TRANSPARENT); setPadding(2, 0, 2, 0)
        includeFontPadding = false; gravity = Gravity.CENTER_VERTICAL or Gravity.START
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
        place(userInput, 252 + 96, 173 + 85, 140, 17)
        place(passInput, 252 + 96, 173 + 117, 141, 17)
    }

    private fun hideKeyboard() {
        val target = currentFocus ?: passInput
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(target.windowToken, 0)
    }
    private fun digest(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
    private fun accounts() = try {
        JSONObject(localData.getString("accounts", "{}") ?: "{}")
    } catch (_: Exception) { JSONObject() }
    private fun saveAccounts(data: JSONObject) {
        localData.edit().putString("accounts", data.toString()).apply()
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun showRegisterDialog() {
        val account = EditText(this).apply { hint = "新账号"; setSingleLine(true) }
        val password = EditText(this).apply {
            hint = "设置密码"; setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val confirm = EditText(this).apply {
            hint = "确认密码"; setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val dialog = AlertDialog.Builder(this).setTitle("注册本地单机账号")
            .setView(formPanel(account, password, confirm)).setNegativeButton("取消", null)
            .setPositiveButton("注册", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = account.text.toString().trim()
                val pass = password.text.toString()
                val all = accounts()
                when {
                    name.length !in 3..20 -> toast("账号长度需为 3–20 位")
                    pass.length < 6 -> toast("密码至少需要 6 位")
                    pass != confirm.text.toString() -> toast("两次输入的密码不一致")
                    all.has(name) -> toast("该账号已经注册")
                    else -> {
                        all.put(name, digest(pass)); saveAccounts(all)
                        userInput.setText(name); passInput.setText("")
                        dialog.dismiss(); toast("注册成功，请使用新账号登录")
                    }
                }
            }
        }
        dialog.show()
    }

    private fun showChangePasswordDialog() {
        val account = EditText(this).apply { hint = "账号"; setSingleLine(true); setText(userInput.text.toString().trim()) }
        val oldPass = EditText(this).apply {
            hint = "原密码"; setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val newPass = EditText(this).apply {
            hint = "新密码（至少 6 位）"; setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val dialog = AlertDialog.Builder(this).setTitle("修改本地账号密码")
            .setView(formPanel(account, oldPass, newPass)).setNegativeButton("取消", null)
            .setPositiveButton("确认修改", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = account.text.toString().trim()
                val old = oldPass.text.toString()
                val fresh = newPass.text.toString()
                val all = accounts()
                when {
                    !all.has(name) -> toast("该账号尚未注册，请先注册")
                    all.optString(name) != digest(old) -> toast("原密码不正确")
                    fresh.length < 6 -> toast("新密码至少需要 6 位")
                    else -> {
                        all.put(name, digest(fresh)); saveAccounts(all)
                        if (userInput.text.toString().trim() == name) passInput.setText("")
                        dialog.dismiss(); toast("密码修改成功")
                    }
                }
            }
        }
        dialog.show()
    }

    private fun formPanel(vararg fields: EditText) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(28, 12, 28, 4)
        fields.forEach { addView(it, LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(7) }) }
    }

    private fun submitLogin() {
        val account = userInput.text.toString().trim()
        val password = passInput.text.toString()
        if (account.isEmpty() || password.isEmpty()) {
            toast("请输入账号和密码")
            if (account.isEmpty()) userInput.requestFocus() else passInput.requestFocus()
            return
        }
        val known = accounts()
        if (known.has(account) && known.optString(account) != digest(password)) {
            toast("账号或密码不正确"); passInput.requestFocus(); return
        }
        activeAccount = account
        hideKeyboard()
        status.text = "本地模拟登录成功 · 正在连接单机服务器"
        showServerSelection()
    }

    private fun showServerSelection() {
        val servers = arrayOf("单机体验服  ·  本地模拟服务器", "本地测试服  ·  离线数据")
        AlertDialog.Builder(this).setTitle("选择服务器")
            .setSingleChoiceItems(servers, localData.getInt("last_server", 0)) { dialog, which ->
                localData.edit().putInt("last_server", which).apply()
                dialog.dismiss(); showCharacterSelection()
            }
            .setNegativeButton("返回登录", null).setCancelable(false).show()
    }

    private fun characterKey() = "characters_" + digest(activeAccount).take(20)
    private fun characters() = try {
        JSONArray(localData.getString(characterKey(), "[]") ?: "[]")
    } catch (_: Exception) { JSONArray() }
    private fun saveCharacters(list: JSONArray) {
        localData.edit().putString(characterKey(), list.toString()).apply()
    }

    private fun showCharacterSelection() {
        surface.queueEvent {
            val loaded = renderer.loadCharacterSelectionUi()
            runOnUiThread { status.text = if (loaded) "角色选择界面 WIL 素材已加载（65–70）" else "角色选择界面素材不完整：请检查 Prguse.wil/wix" }
        }
        val list = characters()
        val names = ArrayList<String>()
        for (i in 0 until list.length()) {
            val c = list.optJSONObject(i) ?: JSONObject()
            names.add("${c.optString("name")}    ${c.optString("job")} / ${c.optString("gender")}")
        }
        val selected = intArrayOf(if (names.isNotEmpty()) 0 else -1)
        val listView = ListView(this).apply {
            choiceMode = ListView.CHOICE_MODE_SINGLE
            adapter = ArrayAdapter(this@NativeGameActivity, android.R.layout.simple_list_item_single_choice, names)
            if (selected[0] >= 0) setItemChecked(selected[0], true)
            setOnItemClickListener { _, _, position, _ -> selected[0] = position }
        }
        val createButton = Button(this).apply { text = "创建人物"; isAllCaps = false }
        val deleteButton = Button(this).apply { text = "删除选中人物"; isAllCaps = false }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(createButton, LinearLayout.LayoutParams(0, dp(48), 1f))
            addView(deleteButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(listView, LinearLayout.LayoutParams(-1, dp(205)))
            addView(actions, LinearLayout.LayoutParams(-1, dp(52)))
        }
        val dialog = AlertDialog.Builder(this).setTitle("选择角色  ·  ${names.size}/3")
            .setView(content).setNegativeButton("返回选服", null)
            .setPositiveButton("进入游戏", null).setCancelable(false).create()
        dialog.setOnShowListener {
            createButton.setOnClickListener {
                if (characters().length() >= 3) { toast("每个账号最多创建 3 个角色"); return@setOnClickListener }
                dialog.dismiss(); showCreateCharacter()
            }
            deleteButton.setOnClickListener {
                val index = selected[0]
                if (index !in 0 until characters().length()) {
                    toast("请先选择要删除的人物")
                } else {
                    dialog.dismiss(); confirmDeleteCharacter(index) { showCharacterSelection() }
                }
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val current = characters()
                val index = selected[0]
                if (index !in 0 until current.length()) { toast("请先选择一个人物"); return@setOnClickListener }
                val character = current.optJSONObject(index) ?: JSONObject()
                dialog.dismiss(); showAnnouncement(character.optString("name"))
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                dialog.dismiss(); showServerSelection()
            }
        }
        dialog.show()
    }

    private fun showCreateCharacter() {
        surface.queueEvent {
            val loaded = renderer.loadCharacterCreationUi()
            runOnUiThread { status.text = if (loaded) "创建人物界面 WIL 素材已加载（64、68、73–78）" else "创建人物界面素材加载不完整：请检查 Prguse.wil/wix" }
        }
        val name = EditText(this).apply { hint = "人物名称（2–12 个字符）"; setSingleLine(true) }
        val jobs = Spinner(this).apply {
            adapter = ArrayAdapter(this@NativeGameActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("战士", "法师", "道士"))
        }
        val genders = Spinner(this).apply {
            adapter = ArrayAdapter(this@NativeGameActivity, android.R.layout.simple_spinner_dropdown_item, listOf("男", "女"))
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), dp(4))
            addView(name, LinearLayout.LayoutParams(-1, dp(48)))
            addView(TextView(this@NativeGameActivity).apply { text = "职业" })
            addView(jobs, LinearLayout.LayoutParams(-1, dp(48)))
            addView(TextView(this@NativeGameActivity).apply { text = "性别" })
            addView(genders, LinearLayout.LayoutParams(-1, dp(48)))
        }
        val dialog = AlertDialog.Builder(this).setTitle("创建人物").setView(panel)
            .setNegativeButton("取消", null).setPositiveButton("创建", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                dialog.dismiss()
                showCharacterSelection()
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val characterName = name.text.toString().trim()
                val chars = characters()
                when {
                    characterName.length !in 2..12 -> toast("人物名称长度需为 2–12 个字符")
                    chars.length() >= 3 -> toast("每个账号最多创建 3 个角色")
                    (0 until chars.length()).any { chars.optJSONObject(it)?.optString("name") == characterName } ->
                        toast("该人物名称已存在")
                    else -> {
                        chars.put(JSONObject().put("name", characterName).put("job", jobs.selectedItem.toString())
                            .put("gender", genders.selectedItem.toString()).put("level", 1))
                        saveCharacters(chars); dialog.dismiss(); showCharacterSelection()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun confirmDeleteCharacter(index: Int, onDone: () -> Unit) {
        val list = characters()
        if (index !in 0 until list.length()) { toast("人物不存在"); onDone(); return }
        val name = list.optJSONObject(index)?.optString("name") ?: "该人物"
        AlertDialog.Builder(this).setTitle("删除人物")
            .setMessage("确定删除「$name」吗？此操作会从本地角色列表移除。")
            .setNegativeButton("取消") { _, _ -> onDone() }
            .setPositiveButton("确认删除") { _, _ ->
                val latest = characters()
                if (index in 0 until latest.length()) {
                    val updated = JSONArray()
                    for (i in 0 until latest.length()) if (i != index) updated.put(latest.get(i))
                    saveCharacters(updated)
                }
                onDone()
            }.show()
    }

    private fun showAnnouncement(characterName: String) {
        AlertDialog.Builder(this).setTitle("游戏公告")
            .setMessage("欢迎进入东夷蛮荒！\n\n当前为本地单机模拟流程。角色：$characterName\n\n地图、战斗和真实服务器通信将在后续引擎阶段接入。")
            .setCancelable(false)
            .setNegativeButton("返回选人") { _, _ -> showCharacterSelection() }
            .setPositiveButton("确认进入") { _, _ ->
                enterMainCity(characterName)
            }.show()
    }

    private fun enterMainCity(characterName: String) {
        surface.queueEvent { renderer.nativeSetUiScreen(0) }
        userInput.visibility = View.GONE
        passInput.visibility = View.GONE
        status.visibility = View.GONE
        surface.queueEvent {
            val result = renderer.loadBichMap()
            if (result.startsWith("OK:")) {
                renderer.nativeEnterWorld()
                runOnUiThread {
                    if (movementOverlay == null) {
                        movementOverlay = MovementOverlayView(this) { x, y, running ->
                            surface.queueEvent {
                                renderer.nativeSetMovement(x, y, running)
                                renderer.nativeSetCollisionDebug(false)
                            }
                        }
                        rootLayout.addView(movementOverlay, FrameLayout.LayoutParams(-1, -1))
                    } else movementOverlay?.visibility = View.VISIBLE
                    toast("$characterName · ${result.removePrefix("OK:")}")
                }
            } else {
                runOnUiThread {
                    toast(result)
                    userInput.visibility = View.VISIBLE
                    passInput.visibility = View.VISIBLE
                }
            }
        }
    }

    override fun onPause() { if (::surface.isInitialized) surface.onPause(); super.onPause() }
    override fun onResume() { super.onResume(); if (::surface.isInitialized) surface.onResume() }
}


private class MovementOverlayView(
    context: Context,
    private val onControl: (Float, Float, Boolean) -> Unit
) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var axisX = 0f
    private var axisY = 0f
    private var running = false
    private var joystickPointer = -1
    private var joystickX = 0f
    private var joystickY = 0f
    private var radius = 0f
    private var knobX = 0f
    private var knobY = 0f

    private fun notifyControl() = onControl(axisX, axisY, running)

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val unit = resources.displayMetrics.density
        radius = 58f * unit
        joystickX = 92f * unit
        joystickY = height - 92f * unit
        val buttonX = width - 92f * unit
        val buttonY = height - 94f * unit
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = 0x55333333
        canvas.drawCircle(joystickX, joystickY, radius, paint)
        paint.color = 0x887A684E.toInt()
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 2f * unit
        canvas.drawCircle(joystickX, joystickY, radius, paint)
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = 0xCCB9A17B.toInt()
        canvas.drawCircle(knobX.takeIf { joystickPointer >= 0 } ?: joystickX,
            knobY.takeIf { joystickPointer >= 0 } ?: joystickY, 22f * unit, paint)

        paint.color = if (running) 0xDD4F8A42.toInt() else 0xBB554638.toInt()
        canvas.drawCircle(buttonX, buttonY, 34f * unit, paint)
        paint.color = 0xFFF4E4C6.toInt()
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.textSize = 13f * unit
        canvas.drawText(if (running) "跑步" else "走路", buttonX, buttonY + 5f * unit, paint)

    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val unit = resources.displayMetrics.density
        val jx = 92f * unit
        val jy = height - 92f * unit
        val r = 66f * unit
        val bx = width - 92f * unit
        val by = height - 94f * unit
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val dx = event.x - jx
                val dy = event.y - jy
                if (dx * dx + dy * dy <= r * r) {
                    joystickPointer = event.getPointerId(0)
                    updateStick(event.x, event.y, jx, jy, r)
                } else if (kotlin.math.hypot(event.x - bx, event.y - by) <= 42f * unit) {
                    running = !running
                    notifyControl()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                if (kotlin.math.hypot(event.getX(index) - bx, event.getY(index) - by) <= 46f * unit) {
                    running = !running
                    notifyControl()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val index = (0 until event.pointerCount).firstOrNull { event.getPointerId(it) == joystickPointer }
                if (index != null) updateStick(event.getX(index), event.getY(index), jx, jy, r)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == joystickPointer) {
                    joystickPointer = -1
                    axisX = 0f; axisY = 0f
                    notifyControl(); invalidate()
                }
                return true
            }
        }
        return true
    }

    private fun updateStick(x: Float, y: Float, cx: Float, cy: Float, limit: Float) {
        var dx = x - cx
        var dy = y - cy
        val length = kotlin.math.hypot(dx, dy)
        if (length > limit) { dx *= limit / length; dy *= limit / length }
        knobX = cx + dx; knobY = cy + dy
        axisX = (dx / limit).coerceIn(-1f, 1f)
        axisY = (dy / limit).coerceIn(-1f, 1f)
        notifyControl(); invalidate()
    }
}
