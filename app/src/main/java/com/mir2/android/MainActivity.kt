package com.mir2.android

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private val stone = Color.rgb(31, 27, 23)
    private val stone2 = Color.rgb(48, 41, 34)
    private val stone3 = Color.rgb(24, 21, 18)
    private val gold = Color.rgb(232, 190, 91)
    private val cream = Color.rgb(241, 225, 190)
    private val red = Color.rgb(126, 24, 18)
    private val green = Color.rgb(53, 220, 68)
    private lateinit var content: LinearLayout
    private lateinit var tabs: LinearLayout
    private var selected = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = stone3
        window.navigationBarColor = stone3
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(stone3)
        }
        root.addView(makeHeader())
        tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(7, 6, 7, 8)
            setBackgroundColor(stone3)
        }
        root.addView(tabs)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 3, 10, 10)
            setBackgroundColor(stone3)
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(makeFooter())
        setContentView(root)
        showPage(0)
    }

    private fun makeHeader(): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(13, 8, 13, 8)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(66, 55, 43), Color.rgb(24, 21, 19))
            ).apply { setStroke(1, Color.rgb(126, 98, 59)) }
        }
        val emblem = TextView(this).apply {
            text = "龍"
            textSize = 42f
            gravity = Gravity.CENTER
            setTextColor(gold)
            typeface = Typeface.DEFAULT_BOLD
        }
        box.addView(emblem, LinearLayout.LayoutParams(58, 58))
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text("东夷蛮荒", 27, gold, true))
        titles.addView(text("ANDROID 控制中心     v0.0.2", 10, cream))
        box.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        return box
    }

    private fun makeFooter(): View {
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 8, 12, 8)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(53, 44, 35), Color.rgb(20, 18, 16))
            ).apply { setStroke(1, Color.rgb(126, 98, 59)) }
        }
        val status = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status.addView(text("● 连接状态：未连接", 12, green, true))
        status.addView(text("游戏版本：0.0.2", 11, cream))
        status.addView(text("资源目录：mir2", 11, cream))
        footer.addView(status, LinearLayout.LayoutParams(0, -2, 1f))
        val home = TextView(this).apply {
            text = "⌂\n返回首页"
            gravity = Gravity.CENTER
            textSize = 13f
            setTextColor(gold)
            setPadding(13, 5, 13, 5)
            background = frame(Color.rgb(43, 35, 27), gold)
            setOnClickListener { showPage(0) }
        }
        footer.addView(home, LinearLayout.LayoutParams(82, 58))
        return footer
    }

    private fun showPage(index: Int) {
        selected = index
        content.removeAllViews()
        tabs.removeAllViews()
        tabs.visibility = if (index == 3) View.GONE else View.VISIBLE
        val names = listOf("⚙ 客户端设置", "⚔ M2设置", "▤ 服务管理")
        names.forEachIndexed { i, name ->
            val tab = TextView(this).apply {
                text = name
                gravity = Gravity.CENTER
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (i == selected) gold else cream)
                setPadding(4, 13, 4, 13)
                background = frame(if (i == selected) red else stone2, if (i == selected) gold else Color.rgb(104, 83, 57))
                setOnClickListener { showPage(i) }
            }
            val lp = LinearLayout.LayoutParams(0, -2, 1f)
            lp.setMargins(2, 0, 2, 0)
            tabs.addView(tab, lp)
        }
        when (index) {
            0 -> clientPage()
            1 -> m2Page()
            2 -> servicePage()
            else -> logPage()
        }
    }

    private fun text(value: String, size: Int, color: Int = cream, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun frame(color: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = 5f
            setStroke(2, stroke)
        }

    private fun section(title: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(11, 9, 11, 11)
            background = GradientDrawable().apply {
                setColor(stone2)
                cornerRadius = 5f
                setStroke(1, Color.rgb(132, 103, 65))
            }
        }
        val heading = TextView(this).apply {
            text = "  $title"
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(gold)
            setPadding(8, 7, 8, 7)
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(red, Color.rgb(54, 35, 28), stone2)
            ).apply { setStroke(1, Color.rgb(133, 93, 54)) }
        }
        box.addView(heading)
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = 9
        content.addView(box, lp)
        return box
    }

    private fun caption(parent: LinearLayout, value: String) {
        parent.addView(text(value, 13, cream, true).apply { setPadding(1, 9, 1, 4) })
    }

    private fun editRow(parent: LinearLayout, name: String, value: String) {
        caption(parent, name)
        parent.addView(EditText(this).apply {
            setText(value)
            textSize = 14f
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setPadding(11, 8, 11, 8)
            background = frame(stone3, Color.rgb(145, 112, 68))
        }, LinearLayout.LayoutParams(-1, 43))
    }

    private fun choiceRow(parent: LinearLayout, name: String, options: String) {
        caption(parent, name)
        parent.addView(text(options, 13, cream).apply {
            setPadding(11, 11, 11, 11)
            background = frame(stone3, Color.rgb(145, 112, 68))
        })
    }

    private fun checkRow(parent: LinearLayout, name: String, checked: Boolean) {
        parent.addView(CheckBox(this).apply {
            text = name
            isChecked = checked
            textSize = 13f
            setTextColor(cream)
            buttonTintList = android.content.res.ColorStateList.valueOf(gold)
            isClickable = false
            isFocusable = false
        })
    }

    private fun actionRow(parent: LinearLayout, first: String, second: String? = null, onFirstClick: (() -> Unit)? = null) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun button(label: String): TextView = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(gold)
            setPadding(8, 11, 8, 11)
            background = frame(red, gold)
        }
        val firstButton = button(first)
        firstButton.setOnClickListener { onFirstClick?.invoke() }
        row.addView(firstButton, LinearLayout.LayoutParams(0, -2, 1f))
        if (second != null) {
            val spacer = View(this)
            row.addView(spacer, LinearLayout.LayoutParams(8, 1))
            row.addView(button(second), LinearLayout.LayoutParams(0, -2, 1f))
        }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = 12
        parent.addView(row, lp)
    }

    private fun infoRow(parent: LinearLayout, left: String, right: String, rightColor: Int = cream) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(2, 7, 2, 7)
        }
        row.addView(text(left, 13, cream), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(text(right, 13, rightColor, true))
        parent.addView(row)
        parent.addView(View(this).apply { setBackgroundColor(Color.rgb(91, 75, 57)) },
            LinearLayout.LayoutParams(-1, 1))
    }

    private fun clientPage() {
        var p = section("客户端设置")
        editRow(p, "服务器地址", "127.0.0.1")
        editRow(p, "服务器端口", "7000")
        editRow(p, "素材目录", "mir2")
        p = section("画面设置")
        choiceRow(p, "画面模式", "◉ 全屏模式        ○ 窗口模式")
        choiceRow(p, "画面质量", "高画质                         ▾")
        p = section("音效设置")
        checkRow(p, "背景音乐", true)
        checkRow(p, "游戏音效", true)
        caption(p, "音效音量：100%")
        p = section("其他设置")
        checkRow(p, "记住设置", true)
        checkRow(p, "自动登录", false)
        actionRow(p, "保存设置", "恢复默认")
    }

    private fun m2Page() {
        var p = section("M2服务器设置")
        infoRow(p, "服务状态", "● 未连接", Color.YELLOW)
        actionRow(p, "启动", "停止")
        actionRow(p, "重启")
        editRow(p, "监听地址", "127.0.0.1")
        editRow(p, "服务端口", "7000")
        p = section("数据库设置")
        editRow(p, "数据库路径", "./DB")
        choiceRow(p, "数据库类型", "SQLite                         ▾")
        p = section("游戏配置")
        editRow(p, "游戏名称", "东夷蛮荒")
        editRow(p, "游戏端口", "7100")
        editRow(p, "地图路径", "./mir2/map")
        checkRow(p, "自动启动", true)
        actionRow(p, "保存配置", "恢复默认")
        content.addView(text("以上均为静态界面示例，未连接任何服务端。", 11, Color.LTGRAY).apply {
            setPadding(5, 3, 5, 10)
        })
    }

    private fun servicePage() {
        var p = section("服务运行状态")
        listOf(
            "登录网关 (LoginGate)" to "端口：7000",
            "游戏网关 (GameGate)" to "端口：7200",
            "选服网关 (SelGate)" to "端口：7100",
            "登录服务器 (LoginSvr)" to "端口：5500",
            "游戏服务器 (GameSvr)" to "端口：5000",
            "数据库服务器 (DBSvr)" to "端口：无"
        ).forEach { (name, port) -> infoRow(p, "●  $name", port, Color.LTGRAY) }
        p = section("运行信息")
        infoRow(p, "在线人数", "0 人")
        infoRow(p, "连接总数", "0 个")
        infoRow(p, "运行时间", "--")
        infoRow(p, "数据库状态", "未连接", Color.YELLOW)
        p = section("日志输出")
        checkRow(p, "自动滚动", true)
        p.addView(text("[--:--:--] UI 原型已加载\n[--:--:--] 尚未连接服务端\n[--:--:--] 此页面仅用于布局检查", 12, Color.rgb(120, 205, 230)).apply {
            setPadding(8, 12, 8, 12)
            background = frame(stone3, Color.rgb(113, 90, 63))
        })
        actionRow(p, "放大日志 · 单页显示", "导出日志") { showPage(3) }
    }

    private fun logPage() {
        val p = section("日志放大显示")
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        toolbar.addView(text("服务运行日志（全屏阅读）", 12, cream),
            LinearLayout.LayoutParams(0, -2, 1f))
        val clear = text("清空日志", 12, gold, true).apply {
            gravity = Gravity.CENTER
            setPadding(10, 9, 10, 9)
            background = frame(stone3, gold)
        }
        toolbar.addView(clear)
        p.addView(toolbar)

        val logs = buildString {
            append("[--:--:--] UI 原型已加载\\n")
            append("[--:--:--] 尚未连接服务端\\n")
            append("[--:--:--] 服务状态为演示数据\\n")
            append("[--:--:--] 登录网关等待连接\\n")
            append("[--:--:--] 游戏网关等待连接\\n")
            append("[--:--:--] 登录服务器等待连接\\n")
            append("[--:--:--] 游戏服务器等待连接\\n")
            append("[--:--:--] 数据库服务器等待连接\\n")
            append("[--:--:--] 本页面仅用于 UI 布局测试")
        }
        p.addView(ScrollView(this).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(text(logs, 15, Color.rgb(117, 211, 235)).apply {
                setPadding(12, 14, 12, 14)
                setLineSpacing(5f, 1f)
                background = frame(stone3, Color.rgb(145, 112, 68))
            })
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        actionRow(p, "返回服务管理") { showPage(2) }
        content.addView(text("提示：当前为静态日志样例，不连接服务端、不采集真实日志。", 11, Color.LTGRAY).apply {
            setPadding(4, 8, 4, 4)
        })
    }
}
