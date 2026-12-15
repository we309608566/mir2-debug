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
    external fun nativeGetTextureRect(slot: Int): IntArray
    external fun nativeHitTest(screenX: Float, screenY: Float): Int
    external fun nativeRender()
    external fun nativeLoadBichMap(rootPath: String): String
    fun loadBichMap(): String = nativeLoadBichMap(assetRoot)
    external fun nativeEnterWorld()
    external fun nativeSetMovement(x: Float, y: Float, running: Boolean)
    external fun nativeSetCollisionDebug(enabled: Boolean)
    external fun nativeSetUiScreen(mode: Int)
    external fun nativeSetPressedHit(hit: Int)
    external fun nativeSetCharacterAssetPath(path: String)
    external fun nativeSetCharacterSlot(slot: Int, valid: Boolean, job: Int, gender: Int, selected: Boolean)

    fun restoreLoginUi(): Boolean {
        val background = File(assetRoot, "ChrSel.wil").absolutePath
        val ui = File(assetRoot, "Prguse.wil").absolutePath
        // Restore the known-good login pair without touching the independent post-login slots.
        nativeSetCharacterAssetPath(background)
        val backgroundLoaded = nativeLoadWilFrame(background, 22, 0, 0, 0)
        val panelLoaded = nativeLoadWilFrame(ui, 60, 1, 252, 173)
        nativeSetUiScreen(0)
        return backgroundLoaded && panelLoaded
    }

    fun loadServerSelectionUi(): Boolean {
        val slab = File(assetRoot, "Prguse2.wil").absolutePath
        // Ten-year client mapping: Prguse2[256] is the server slab.
        // ui3[0] is an alternate slab, not a second overlay to stack on top.
        val panelLoaded = nativeLoadWilFrame(slab, 256, 16, -1, -1)
        val panel = nativeGetTextureRect(16)
        val px = panel.getOrElse(0) { 250 }
        val py = panel.getOrElse(1) { 75 }
        // Delphi FState.pas:812-831: server buttons are panel-local (65,100)/(65,145).
        // Only frame IDs are adapted to the ten-year Prguse2 mapping.
        val buttonX = px + 65
        val firstY = py + 100
        val secondY = py + 145
        // Use the confirmed close-button frame as a separate decoded texture.
        // Its actual WIL dimensions become the shared draw and hit-test bounds.
        val closeLoaded = nativeLoadWilFrame(
            File(assetRoot, "Prguse.wil").absolutePath, 64, 22, px + 245, py + 31
        )
        val frames = listOf(
            panelLoaded,
            nativeLoadWilFrame(slab, 286, 17, buttonX, firstY),
            nativeLoadWilFrame(slab, 286, 18, buttonX, secondY),
            nativeLoadWilFrame(slab, 287, 20, buttonX, firstY),
            nativeLoadWilFrame(slab, 287, 21, buttonX, secondY),
            closeLoaded
        )
        nativeSetUiScreen(3)
        return frames.all { it }
    }

    fun loadAnnouncementUi(): Boolean {
        val path = File(assetRoot, "Prguse.wil").absolutePath
        val panelLoaded = nativeLoadWilFrame(path, 380, 20, -1, -1)
        val panel = nativeGetTextureRect(20)
        val px = panel.getOrElse(0) { 250 }
        val py = panel.getOrElse(1) { 130 }
        val okLoaded = nativeLoadWilFrame(path, 361, 21, px + 105, py + 305)
        nativeSetUiScreen(4)
        return panelLoaded && okLoaded
    }

    fun loadDeleteConfirmationUi(): Boolean {
        val path = File(assetRoot, "Prguse.wil").absolutePath
        // Delphi FState.pas:1940, 2000-2078: DMessageDlg (size 1),
        // XBase=324; [Yes,No,Cancel] resolve to local X=104,214,324 at Y=126.
        val panelLoaded = nativeLoadWilFrame(path, 360, 20, -1, -1)
        val panel = nativeGetTextureRect(20)
        val px = panel.getOrElse(0) { 210 }
        val py = panel.getOrElse(1) { 210 }
        val buttons = listOf(
            nativeLoadWilFrame(path, 363, 21, px + 104, py + 126),
            nativeLoadWilFrame(path, 367, 22, px + 214, py + 126),
            nativeLoadWilFrame(path, 365, 23, px + 324, py + 126)
        )
        nativeSetUiScreen(5)
        return panelLoaded && buttons.all { it }
    }

    fun loadCharacterSelectionUi(characters: JSONArray, selectedIndex: Int): Boolean {
        val path = File(assetRoot, "Prguse.wil").absolutePath
        // Delphi FState.pas:900-925: full-screen selection root, centered 800x600
        // background, then controls at their actual Left/Top values.
        val frames = listOf(
            nativeLoadWilFrame(path, 65, 2, -1, -1),
            // Ten-year Delphi FState.pas:900-925: exact control origins in 800x600.
            nativeLoadWilFrame(path, 66, 3, 134, 424),
            nativeLoadWilFrame(path, 67, 4, 602, 424),
            nativeLoadWilFrame(path, 68, 5, 374, 427),
            nativeLoadWilFrame(path, 69, 6, 349, 467),
            nativeLoadWilFrame(path, 70, 7, 349, 505),
            nativeLoadWilFrame(path, 72, 8, 349, 543)
        )
        val loaded = frames.all { it }
        for (slot in 0 until 2) {
            val character = characters.optJSONObject(slot)
            val job = when (character?.optString("job")) { "法师" -> 1; "道士" -> 2; else -> 0 }
            val gender = if (character?.optString("gender") == "女") 1 else 0
            nativeSetCharacterSlot(slot, character != null, job, gender, slot == selectedIndex)
        }
        nativeSetUiScreen(1)
        return loaded
    }

    fun loadCharacterCreationUi(createIndex: Int, jobIndex: Int, genderIndex: Int): Boolean {
        val path = File(assetRoot, "Prguse.wil").absolutePath
        // Delphi IntroScn.pas:1273-1284 chooses the panel side; FState.pas:933-965
        // defines child controls in panel-local coordinates. Add the parent origin once.
        val panelX = if (createIndex == 0) 469 else 87
        val panelY = 63
        val jobLefts = intArrayOf(36, 103, 168)
        val genderLefts = intArrayOf(70, 137)
        val job = jobIndex.coerceIn(0, 2)
        val gender = genderIndex.coerceIn(0, 1)
        val frames = listOf(
            // Keep the login panel in slot 1 untouched; create dialog owns slot 19.
            nativeLoadWilFrame(path, 73, 19, panelX, panelY),
            // These frames provide exact hit rectangles; their icon art is baked into #73.
            nativeLoadWilFrame(path, 74, 9, panelX + 36, panelY + 139),
            nativeLoadWilFrame(path, 75, 10, panelX + 103, panelY + 139),
            nativeLoadWilFrame(path, 76, 11, panelX + 168, panelY + 139),
            nativeLoadWilFrame(path, 77, 12, panelX + 70, panelY + 211),
            nativeLoadWilFrame(path, 78, 13, panelX + 137, panelY + 211),
            nativeLoadWilFrame(path, 51, 14, panelX + 46, panelY + 273),
            nativeLoadWilFrame(path, 52, 15, panelX + 138, panelY + 273),
            // Selection highlight overlays use the original Delphi highlight frames.
            nativeLoadWilFrame(path, 55 + job, 16, panelX + jobLefts[job], panelY + 139),
            nativeLoadWilFrame(path, 58 + gender, 17, panelX + genderLefts[gender], panelY + 211)
        )
        nativeSetCharacterSlot(createIndex.coerceIn(0, 1), true, job, gender, true)
        nativeSetUiScreen(2)
        return frames.all { it }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        nativeInit(800, 600)
        val bgPath = File(assetRoot, "ChrSel.wil").absolutePath
        val uiPath = File(assetRoot, "Prguse.wil").absolutePath
        nativeSetCharacterAssetPath(bgPath)
        val backgroundLoaded = nativeLoadWilFrame(bgPath, 22, 0, 0, 0)
        val panelLoaded = nativeLoadWilFrame(uiPath, 60, 1, 252, 173)
        onAssetStatus(backgroundLoaded && panelLoaded)
    }
    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { nativeResize(width, height) }
    override fun onDrawFrame(gl: GL10?) { nativeRender() }
    companion object { init { System.loadLibrary("mir2engine") } }
}

class NativeGameActivity : Activity() {
    private val sceneManager = SceneManager()
    private lateinit var surface: GLSurfaceView
    private lateinit var status: TextView
    private lateinit var userInput: EditText
    private lateinit var passInput: EditText
    private lateinit var renderer: NativeGameRenderer
    private lateinit var rootLayout: FrameLayout
    private var movementOverlay: MovementOverlayView? = null
    private var flowOverlay: Mir2FlowOverlayView? = null
    private var characterNameInput: EditText? = null
    private var selectedCharacterIndex = -1
    private var selectedJobIndex = 0
    private var selectedGenderIndex = 0
    private var pendingCreateSlot = 0
    private var createPanelX = 469
    private val createPanelY = 63
    private var pendingCharacterName: String = ""
    private val localData by lazy { getSharedPreferences("mir2_single_player", MODE_PRIVATE) }
    private var activeAccount: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sceneManager.activate(SceneId.LOGIN)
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
        val flowConfig = assets.open("ui/post-login-flow.json").bufferedReader().use { JSONObject(it.readText()) }
        flowOverlay = Mir2FlowOverlayView(this, flowConfig,
            { screenName, x, y ->
                // Overlay and GL surface are siblings, but Android may apply different
                // insets/layout offsets. Convert overlay-local touch coordinates to
                // GLSurfaceView-local pixels before the native viewport transform.
                val overlayLocation = IntArray(2)
                val surfaceLocation = IntArray(2)
                flowOverlay?.getLocationOnScreen(overlayLocation)
                surface.getLocationOnScreen(surfaceLocation)
                val sx = x + overlayLocation[0] - surfaceLocation[0]
                val sy = y + overlayLocation[1] - surfaceLocation[1]
                flowActionForHit(screenName, renderer.nativeHitTest(sx, sy))
            },
            { screenName, x, y, down ->
                val overlayLocation = IntArray(2)
                val surfaceLocation = IntArray(2)
                flowOverlay?.getLocationOnScreen(overlayLocation)
                surface.getLocationOnScreen(surfaceLocation)
                val sx = x + overlayLocation[0] - surfaceLocation[0]
                val sy = y + overlayLocation[1] - surfaceLocation[1]
                val hit = renderer.nativeHitTest(sx, sy)
                renderer.nativeSetPressedHit(if (down) hit else 0)
            },
            { slot -> renderer.nativeGetTextureRect(slot) }
        ) { action -> handleFlowAction(action) }.apply {
            visibility = View.GONE
        }
        root.addView(flowOverlay, FrameLayout.LayoutParams(-1, -1))
        characterNameInput = makeInput(false).apply {
            hint = "输入人物名称"
            setTextColor(Color.rgb(245, 220, 175))
            setHintTextColor(Color.rgb(180, 150, 115))
            setBackgroundColor(Color.argb(150, 24, 17, 12))
            visibility = View.GONE
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE) { hideKeyboard(); true } else false
            }
        }
        root.addView(characterNameInput)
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
        surface.post { positionLoginInputs(); positionCharacterNameInput() }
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
        val transform = VirtualCanvasTransform(surface.width, surface.height)
        fun place(view: EditText, x: Int, y: Int, w: Int, h: Int) {
            val rect = transform.toViewRect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat())
            val params = FrameLayout.LayoutParams(rect.width().roundToInt().coerceAtLeast(1),
                rect.height().roundToInt().coerceAtLeast(1))
            params.leftMargin = rect.left.roundToInt()
            params.topMargin = rect.top.roundToInt()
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

    private fun showFlowScreen(screen: String, title: String, lines: List<String>, actions: Map<String, String>) {
        sceneManager.activate(when (screen) {
            "server" -> SceneId.SERVER_SELECTION
            "characters" -> SceneId.CHARACTER_SELECTION
            "create" -> SceneId.CHARACTER_CREATION
            "delete" -> SceneId.DELETE_CONFIRMATION
            "announcement" -> SceneId.ANNOUNCEMENT
            else -> SceneId.LOGIN
        })
        userInput.visibility = View.GONE
        passInput.visibility = View.GONE
        status.visibility = View.GONE
        characterNameInput?.visibility = if (screen == "create") View.VISIBLE else View.GONE
        flowOverlay?.visibility = View.VISIBLE
        flowOverlay?.show(screen, title, lines, actions)
        if (screen == "create") positionCharacterNameInput()
    }

    private fun positionCharacterNameInput() {
        val field = characterNameInput ?: return
        if (surface.width <= 0 || surface.height <= 0) return
        val transform = VirtualCanvasTransform(surface.width, surface.height)
        // Delphi IntroScn.pas:1285-1288: name edit is panel-local (63,79), 129x21.
        val rect = transform.toViewRect((createPanelX + 63).toFloat(),
            (createPanelY + 79).toFloat(), 129f, 21f)
        val p = FrameLayout.LayoutParams(rect.width().roundToInt().coerceAtLeast(1),
            rect.height().roundToInt().coerceAtLeast(1))
        p.leftMargin = rect.left.roundToInt()
        p.topMargin = rect.top.roundToInt()
        field.layoutParams = p
    }

    private fun flowActionForHit(screenName: String, hit: Int): String? = when (screenName) {
        "server" -> when (hit) {
            30 -> "server_primary"
            31 -> "server_secondary"
            32 -> "back_login"
            else -> null
        }
        "characters" -> when (hit) {
            1 -> "character_0"
            2 -> "character_1"
            3 -> "enter_world"
            4 -> "create_character"
            5 -> "delete_character"
            6 -> "exit_character_selection"
            else -> null
        }
        "create" -> when (hit) {
            10 -> "job_0"
            11 -> "job_1"
            12 -> "job_2"
            13 -> "gender_0"
            14 -> "gender_1"
            15 -> "create_confirm"
            16 -> "create_cancel"
            else -> null
        }
        "announcement" -> if (hit == 40) "announcement_enter" else null
        "delete" -> when (hit) {
            50 -> "confirm_delete"
            51, 52 -> "cancel_delete"
            else -> null
        }
        else -> null
    }

    private fun handleFlowAction(action: String) {
        when {
            action == "server_primary" || action == "server_secondary" -> {
                localData.edit().putInt("last_server", if (action == "server_primary") 0 else 1).apply()
                showCharacterSelection()
            }
            action == "exit_character_selection" -> finish()
            action == "back_login" -> {
                flowOverlay?.visibility = View.GONE
                characterNameInput?.visibility = View.GONE
                userInput.visibility = View.VISIBLE
                passInput.visibility = View.VISIBLE
                status.visibility = View.VISIBLE
                surface.queueEvent { renderer.restoreLoginUi() }
                surface.post { positionLoginInputs() }
            }
            action == "name_field" -> {
                characterNameInput?.requestFocus()
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                    .showSoftInput(characterNameInput, InputMethodManager.SHOW_IMPLICIT)
            }
            action == "create_character" -> showCreateCharacter()
            action.startsWith("character_") -> {
                selectedCharacterIndex = action.substringAfter("_").toIntOrNull() ?: -1
                showCharacterSelection()
            }
            action == "delete_character" -> {
                if (selectedCharacterIndex !in 0 until characters().length()) {
                    toast("请先选择要删除的人物")
                } else {
                    val name = characters().optJSONObject(selectedCharacterIndex)?.optString("name") ?: "该人物"
                    surface.queueEvent { renderer.loadDeleteConfirmationUi(); runOnUiThread { flowOverlay?.invalidate() } }
                    showFlowScreen("delete", "", listOf("确定删除角色「$name」？"),
                        mapOf("confirm_delete" to "确认删除", "cancel_delete" to "取消"))
                }
            }
            action == "confirm_delete" -> {
                val current = characters()
                if (selectedCharacterIndex in 0 until current.length()) {
                    val updated = JSONArray()
                    for (i in 0 until current.length()) if (i != selectedCharacterIndex) updated.put(current.get(i))
                    saveCharacters(updated)
                }
                selectedCharacterIndex = -1
                showCharacterSelection()
            }
            action == "cancel_delete" -> showCharacterSelection()
            action == "enter_world" -> {
                if (selectedCharacterIndex !in 0 until characters().length()) toast("请先选择一个人物")
                else {
                    val character = characters().optJSONObject(selectedCharacterIndex) ?: JSONObject()
                    pendingCharacterName = character.optString("name")
                    showAnnouncement(pendingCharacterName)
                }
            }
            action == "back_server" -> showServerSelection()
            action.startsWith("job_") -> {
                selectedJobIndex = (action.substringAfter("_").toIntOrNull() ?: 0).coerceIn(0, 2)
                showCreateCharacter(preserveInput = true)
            }
            action.startsWith("gender_") -> {
                selectedGenderIndex = (action.substringAfter("_").toIntOrNull() ?: 0).coerceIn(0, 1)
                showCreateCharacter(preserveInput = true)
            }
            action == "create_confirm" -> {
                val characterName = characterNameInput?.text?.toString()?.trim().orEmpty()
                val chars = characters()
                when {
                    characterName.length !in 1..14 -> toast("人物名称长度需为 1–14 个字符")
                    chars.length() >= 2 -> toast("每个账号最多创建 2 个角色")
                    (0 until chars.length()).any { chars.optJSONObject(it)?.optString("name") == characterName } ->
                        toast("该人物名称已存在")
                    else -> {
                        val jobs = listOf("战士", "法师", "道士")
                        val genders = listOf("男", "女")
                        chars.put(JSONObject().put("name", characterName).put("job", jobs[selectedJobIndex])
                            .put("gender", genders[selectedGenderIndex]).put("level", 1))
                        saveCharacters(chars)
                        selectedCharacterIndex = chars.length() - 1
                        showCharacterSelection()
                    }
                }
            }
            action == "create_cancel" -> showCharacterSelection()
            action == "announcement_back" -> showCharacterSelection()
            action == "announcement_enter" -> enterMainCity(pendingCharacterName)
        }
    }

    private fun showServerSelection() {
        surface.queueEvent { renderer.loadServerSelectionUi(); runOnUiThread { flowOverlay?.invalidate() } }
        showFlowScreen("server", "选择服务器",
            listOf("请选择一个本地单机服务器", "无需连接互联网，角色数据保存在本机。"),
            mapOf("server_primary" to "单机体验服", "server_secondary" to "本地测试服", "back_login" to "返回登录"))
    }

    private fun characterKey() = "characters_" + digest(activeAccount).take(20)
    private fun characters() = try {
        JSONArray(localData.getString(characterKey(), "[]") ?: "[]")
    } catch (_: Exception) { JSONArray() }
    private fun saveCharacters(list: JSONArray) {
        localData.edit().putString(characterKey(), list.toString()).apply()
    }

    private fun showCharacterSelection() {
        val list = characters()
        if (selectedCharacterIndex !in 0 until list.length()) selectedCharacterIndex = if (list.length() > 0) 0 else -1
        surface.queueEvent { renderer.loadCharacterSelectionUi(list, selectedCharacterIndex) }
        val actions = linkedMapOf<String, String>()
        for (i in 0 until 2) {
            val name = if (i < list.length()) list.optJSONObject(i)?.optString("name").orEmpty() else "空角色位"
            actions["character_$i"] = if (i < list.length()) {
                val c = list.optJSONObject(i) ?: JSONObject()
                "$name  ${c.optString("job")}·${c.optString("gender")}"
            } else name
        }
        actions["create_character"] = "创建人物"
        actions["enter_world"] = "进入游戏"
        actions["delete_character"] = "删除人物"
        actions["exit_character_selection"] = "退出游戏"
        val selectedName = if (selectedCharacterIndex >= 0) list.optJSONObject(selectedCharacterIndex)?.optString("name") else "无"
        showFlowScreen("characters", "选择角色  ${min(list.length(), 2)}/2",
            listOf("选择已有角色，或创建一个新角色。", "当前选中：$selectedName"), actions)
    }

    private fun showCreateCharacter(preserveInput: Boolean = false) {
        val current = characters()
        if (current.length() >= 2) { toast("每个账号最多创建 2 个角色"); return }
        pendingCreateSlot = if (current.length() == 0) 0 else 1
        selectedCharacterIndex = pendingCreateSlot
        createPanelX = if (pendingCreateSlot == 0) 469 else 87
        if (!preserveInput) {
            selectedJobIndex = 0
            selectedGenderIndex = 0
            characterNameInput?.setText("")
        }
        surface.queueEvent { renderer.loadCharacterCreationUi(pendingCreateSlot, selectedJobIndex, selectedGenderIndex) }
        val jobs = listOf("战士", "法师", "道士")
        val genders = listOf("男", "女")
        showFlowScreen("create", "创建人物",
            listOf("人物名称：点击输入框填写", "职业：${jobs[selectedJobIndex]}    性别：${genders[selectedGenderIndex]}"),
            mapOf(
                "name_field" to "人物名称",
                "job_0" to "战士", "job_1" to "法师", "job_2" to "道士",
                "gender_0" to "男", "gender_1" to "女",
                "create_confirm" to "确认创建", "create_cancel" to "返回选人"
            ))
    }

    private fun showAnnouncement(characterName: String) {
        surface.queueEvent { renderer.loadAnnouncementUi(); runOnUiThread { flowOverlay?.invalidate() } }
        showFlowScreen("announcement", "游戏公告",
            listOf("欢迎进入东夷蛮荒！", "当前为本地单机体验。", "角色：$characterName", "确认后加载本地比奇城地图并生成角色。"),
            mapOf("announcement_back" to "返回选人", "announcement_enter" to "确认进入"))
    }

    private fun enterMainCity(characterName: String) {
        flowOverlay?.visibility = View.GONE
        characterNameInput?.visibility = View.GONE
        surface.queueEvent { renderer.nativeSetUiScreen(0) }
        userInput.visibility = View.GONE
        passInput.visibility = View.GONE
        status.visibility = View.GONE
        surface.queueEvent {
            val result = renderer.loadBichMap()
            if (result.startsWith("OK:")) {
                renderer.nativeEnterWorld()
                runOnUiThread {
                    // The world is a first-class scene, not an implicit renderer mode.
                    sceneManager.activate(SceneId.WORLD)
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
                    showCharacterSelection()
                }
            }
        }
    }

    override fun onPause() {
        sceneManager.pause()
        if (::surface.isInitialized) surface.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::surface.isInitialized) surface.onResume()
        sceneManager.resume()
    }

    override fun onDestroy() {
        sceneManager.release()
        super.onDestroy()
    }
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
    private var runPointer = -1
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
                    return true
                }
                if (kotlin.math.hypot(event.x - bx, event.y - by) <= 46f * unit) {
                    runPointer = event.getPointerId(0)
                    running = !running
                    notifyControl()
                    invalidate()
                    return true
                }
                return false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                if (kotlin.math.hypot(event.getX(index) - bx, event.getY(index) - by) <= 46f * unit) {
                    runPointer = event.getPointerId(index)
                    running = !running
                    notifyControl()
                    invalidate()
                    return true
                }
                return joystickPointer >= 0 || runPointer >= 0
            }
            MotionEvent.ACTION_MOVE -> {
                val index = (0 until event.pointerCount).firstOrNull {
                    event.getPointerId(it) == joystickPointer
                }
                if (index != null) {
                    updateStick(event.getX(index), event.getY(index), jx, jy, r)
                    return true
                }
                return runPointer >= 0
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val pointerId = event.getPointerId(event.actionIndex)
                val wasCaptured = pointerId == joystickPointer || pointerId == runPointer
                if (pointerId == joystickPointer) {
                    joystickPointer = -1
                    axisX = 0f
                    axisY = 0f
                    notifyControl()
                    invalidate()
                }
                if (pointerId == runPointer) runPointer = -1
                return wasCaptured || joystickPointer >= 0 || runPointer >= 0
            }
            MotionEvent.ACTION_CANCEL -> {
                joystickPointer = -1
                runPointer = -1
                axisX = 0f
                axisY = 0f
                notifyControl()
                invalidate()
                return true
            }
        }
        return joystickPointer >= 0 || runPointer >= 0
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
