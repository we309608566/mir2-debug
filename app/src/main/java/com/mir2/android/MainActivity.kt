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
    private val bg = Color.rgb(28, 25, 22)
    private val panel = Color.rgb(49, 43, 36)
    private val gold = Color.rgb(211, 177, 112)
    private val cream = Color.rgb(232, 220, 194)
    private lateinit var body: LinearLayout
    private lateinit var nav: LinearLayout
    private var page = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(20, 18, 16)
        window.navigationBarColor = Color.rgb(20, 18, 16)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(20, 16, 20, 12)
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.rgb(72,58,42), Color.rgb(37,32,27)))
        }
        header.addView(label("東夷蛮荒 · 控制中心", 21, gold, true))
        header.addView(label("MIR2 MOBILE CONSOLE     ·     v0.0.1", 10, Color.LTGRAY))
        root.addView(header)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 14, 16, 18) }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(body) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(6, 8, 6, 8)
            setBackgroundColor(Color.rgb(20,18,16))
        }
        root.addView(nav)
        setContentView(root)
        showPage(0)
    }

    private fun label(text: String, size: Int, color: Int = cream, bold: Boolean = false): TextView =
        TextView(this).apply { this.text=text; textSize=size.toFloat(); setTextColor(color); if(bold) setTypeface(null, Typeface.BOLD) }

    private fun card(title: String, subtitle: String? = null): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(14, 13, 14, 13)
            background = GradientDrawable().apply { setColor(panel); cornerRadius=12f; setStroke(1, Color.rgb(105,87,62)) }
        }
        box.addView(label(title, 15, gold, true))
        if (subtitle != null) { val s=label(subtitle,11,Color.LTGRAY); s.setPadding(0,4,0,0); box.addView(s) }
        val lp=LinearLayout.LayoutParams(-1,-2); lp.bottomMargin=10
        body.addView(box,lp)
        return box
    }

    private fun field(parent: LinearLayout, caption: String, value: String, hint: String = "") {
        parent.addView(label(caption,12,cream,true).apply { setPadding(0,10,0,5) })
        parent.addView(EditText(this).apply {
            setSingleLine(true); setText(value); textSize=14f; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); this.hint=hint
            setPadding(12,10,12,10)
            background=GradientDrawable().apply { setColor(Color.rgb(32,29,26)); cornerRadius=8f; setStroke(1,Color.rgb(111,91,62)) }
        }, LinearLayout.LayoutParams(-1,-2))
    }

    private fun action(parent: LinearLayout, text: String, onClick: (() -> Unit)? = null) {
        val b=TextView(this).apply {
            this.text=text; textSize=14f; gravity=Gravity.CENTER; setTextColor(Color.rgb(31,26,20))
            setPadding(14,12,14,12); background=GradientDrawable().apply { setColor(gold); cornerRadius=8f }
            setOnClickListener { onClick?.invoke() }
        }
        val lp=LinearLayout.LayoutParams(-1,-2); lp.topMargin=12; parent.addView(b,lp)
    }

    private fun row(parent: LinearLayout, name: String, desc: String, state: String = "待配置") {
        val line=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(0,12,0,12) }
        line.addView(label(name,14,cream,true))
        line.addView(label("$desc    ·    $state",11,Color.LTGRAY))
        parent.addView(line)
        val divider=View(this).apply { setBackgroundColor(Color.rgb(83,73,60)) }
        parent.addView(divider,LinearLayout.LayoutParams(-1,1))
    }

    private fun showPage(which: Int) {
        page=which; body.removeAllViews(); nav.removeAllViews()
        when(which) {
            0 -> clientSettings()
            1 -> serverSettings()
            else -> management()
        }
        val names=listOf("客户端设置","M2 服务端","服务管理")
        names.forEachIndexed { i,n ->
            val v=TextView(this).apply {
                text=n; gravity=Gravity.CENTER; textSize=12f
                setTextColor(if(i==page) gold else Color.LTGRAY)
                setPadding(4,10,4,10)
                setOnClickListener { showPage(i) }
            }
            nav.addView(v,LinearLayout.LayoutParams(0,-2,1f))
        }
    }

    private fun clientSettings() {
        card("连接设置","配置手机客户端连接的 PC 游戏服务端")
        val c=body.getChildAt(0) as LinearLayout
        field(c,"服务器地址","127.0.0.1","例如 192.168.1.100")
        field(c,"服务端口","7000")
        action(c,"保存连接配置") { Toast.makeText(this,"界面原型：配置保存功能待接入",Toast.LENGTH_SHORT).show() }
        val a=card("游戏素材目录","默认读取设备存储根目录下的 mir2")
        field(a,"素材根目录","/storage/emulated/0/mir2")
        action(a,"选择素材目录") { Toast.makeText(this,"目录选择器待接入",Toast.LENGTH_SHORT).show() }
        val b=card("客户端启动")
        row(b,"资源检查","检查 WIL / WIX / MAP / WAV 文件","待接入")
        row(b,"客户端版本","东夷蛮荒 Android","0.0.1")
        action(b,"进入游戏客户端") { Toast.makeText(this,"客户端启动流程正在开发",Toast.LENGTH_SHORT).show() }
    }

    private fun serverSettings() {
        card("M2 服务端配置","此处编辑 PC 服务端配置；服务程序运行在 PC，不运行于手机")
        val items=listOf(
            Triple("M2 主程序","游戏逻辑、角色与地图服务","未连接"),
            Triple("DBServer","角色与数据库服务","未连接"),
            Triple("LoginServer","账号登录服务","未连接"),
            Triple("LoginGate","登录网关","未连接"),
            Triple("SelGate","选人网关","未连接"),
            Triple("GameGate","游戏网关","未连接"),
            Triple("日志与路径","日志目录、数据目录、备份目录","未配置")
        )
        items.forEach { (n,d,s) ->
            val c=card(n,d); row(c,"配置状态",d,s)
            action(c,"编辑 $n 配置") { Toast.makeText(this,"$n 配置编辑界面待接入",Toast.LENGTH_SHORT).show() }
        }
    }

    private fun management() {
        card("服务管理","手机远程管理 PC 服务端 · 当前为 UI 原型")
        val items=listOf(
            Triple("服务总览","M2 与各子程序运行状态","未连接"),
            Triple("启动 / 停止","按依赖顺序启动、停止服务组","未接入"),
            Triple("实时日志","登录、网关、游戏服务日志","未接入"),
            Triple("在线玩家","角色、地图、坐标与连接信息","未接入"),
            Triple("GM 管理","账号权限、封禁、踢人、公告","未接入"),
            Triple("数据库管理","备份、恢复、连接状态","未接入"),
            Triple("地图 / 怪物 / 物品","服务端数据维护入口","未接入")
        )
        items.forEach { (n,d,s) ->
            val c=card(n,d); row(c,"功能状态",d,s)
            action(c,"打开 $n") { Toast.makeText(this,"$n 页面尚未连接 PC 服务端",Toast.LENGTH_SHORT).show() }
        }
    }
}
