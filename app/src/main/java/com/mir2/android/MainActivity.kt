package com.mir2.android

import android.app.Activity
import android.os.Bundle
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import java.util.Random
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(18, 15, 13)
        window.navigationBarColor = Color.rgb(18, 15, 13)
        window.decorView.systemUiVisibility = 0
        setContentView(StoneUi(this))
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        val v = window.decorView.findViewById<View>(android.R.id.content)
        if (v is StoneUi && v.back()) return
        super.onBackPressed()
    }
}

private class StoneUi(context: android.content.Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val gold = Color.rgb(235, 190, 83)
    private val paleGold = Color.rgb(255, 224, 145)
    private val ivory = Color.rgb(239, 222, 187)
    private val dark = Color.rgb(22, 18, 16)
    private val panel = Color.rgb(47, 37, 29)
    private val red = Color.rgb(111, 18, 14)
    private val green = Color.rgb(43, 225, 61)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("serif", Typeface.BOLD)
    }
    private val texture: BitmapShader = makeTexture()
    private var page = 0
    private var scrollY = 0f
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var moved = false
    private var viewW = 360f
    private var viewH = 700f
    private var logTapBounds = RectF()

    init { isFocusable = true }

    private fun makeTexture(): BitmapShader {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        val r = Random(2003)
        for (y in 0 until size) for (x in 0 until size) {
            val n = r.nextInt(31) - 15
            val vein = if ((x + y * 3) % 47 < 2) 12 else 0
            val base = 35 + n + vein
            bmp.setPixel(x, y, Color.rgb(
                (base + 8).coerceIn(0, 255),
                (base + 3).coerceIn(0, 255),
                base.coerceIn(0, 255)
            ))
        }
        return BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    private fun px(v: Float) = v * density
    private fun rect(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int, radius: Float = 0f) {
        p.shader = null
        p.color = color
        p.style = Paint.Style.FILL
        c.drawRoundRect(x, y, x + w, y + h, radius, radius, p)
    }

    private fun stroke(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int, sw: Float = 1f, radius: Float = 0f) {
        p.shader = null
        p.color = color
        p.style = Paint.Style.STROKE
        p.strokeWidth = sw
        c.drawRoundRect(x, y, x + w, y + h, radius, radius, p)
        p.style = Paint.Style.FILL
    }

    private fun gradient(c: Canvas, x: Float, y: Float, w: Float, h: Float, top: Int, bottom: Int, radius: Float = 0f) {
        p.shader = LinearGradient(x, y, x, y + h, top, bottom, Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL
        c.drawRoundRect(x, y, x + w, y + h, radius, radius, p)
        p.shader = null
    }

    private fun label(c: Canvas, s: String, x: Float, baseline: Float, size: Float, color: Int = ivory, bold: Boolean = false) {
        textPaint.textSize = size
        textPaint.color = color
        textPaint.typeface = if (bold) Typeface.create("serif", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        textPaint.setShadowLayer(if (bold) 1.4f else 0f, 1f, 1f, Color.BLACK)
        c.drawText(s, x, baseline, textPaint)
        textPaint.clearShadowLayer()
    }

    private fun center(c: Canvas, s: String, cx: Float, baseline: Float, size: Float, color: Int = ivory, bold: Boolean = true) {
        textPaint.textSize = size
        textPaint.typeface = if (bold) Typeface.create("serif", Typeface.BOLD) else Typeface.DEFAULT
        label(c, s, cx - textPaint.measureText(s) / 2f, baseline, size, color, bold)
    }

    private fun ornateBorder(c: Canvas, x: Float, y: Float, w: Float, h: Float) {
        stroke(c, x, y, w, h, Color.rgb(105, 78, 48), 2f)
        stroke(c, x + 3, y + 3, w - 6, h - 6, Color.rgb(205, 160, 83), 0.8f)
        stroke(c, x + 6, y + 6, w - 12, h - 12, Color.rgb(79, 57, 38), 0.7f)
        // Four carved dragon-head corner emblems: layered relief strokes, horns,
        // curled whiskers and an inset eye replace the former plain L-shaped lines.
        val corners = listOf(
            Triple(x + 8f, y + 8f, 0f),
            Triple(x + w - 8f, y + 8f, 90f),
            Triple(x + w - 8f, y + h - 8f, 180f),
            Triple(x + 8f, y + h - 8f, 270f)
        )
        for ((cx, cy, rotation) in corners) {
            c.save()
            c.rotate(rotation, cx, cy)
            val path = Path().apply {
                moveTo(cx, cy + 17f)
                cubicTo(cx + 2f, cy + 8f, cx + 9f, cy + 5f, cx + 17f, cy + 7f)
                cubicTo(cx + 13f, cy + 1f, cx + 10f, cy - 4f, cx + 13f, cy - 10f)
                cubicTo(cx + 5f, cy - 8f, cx + 1f, cy - 4f, cx - 1f, cy + 2f)
                cubicTo(cx - 5f, cy - 3f, cx - 10f, cy - 5f, cx - 16f, cy - 3f)
                cubicTo(cx - 10f, cy + 1f, cx - 8f, cy + 7f, cx - 10f, cy + 13f)
                cubicTo(cx - 4f, cy + 9f, cx + 1f, cy + 11f, cx, cy + 17f)
            }
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.1f
            p.color = Color.rgb(92, 58, 29)
            c.drawPath(path, p)
            p.strokeWidth = 1.05f
            p.color = paleGold
            c.drawPath(path, p)
            val curl = Path().apply {
                moveTo(cx - 9f, cy + 10f)
                cubicTo(cx - 2f, cy + 3f, cx + 4f, cy + 4f, cx + 7f, cy + 10f)
                cubicTo(cx + 9f, cy + 14f, cx + 4f, cy + 16f, cx + 2f, cy + 12f)
                moveTo(cx + 5f, cy - 5f)
                cubicTo(cx + 10f, cy - 12f, cx + 17f, cy - 11f, cx + 19f, cy - 16f)
            }
            p.strokeWidth = 1.25f
            p.color = gold
            c.drawPath(curl, p)
            p.style = Paint.Style.FILL
            p.color = Color.rgb(255, 218, 133)
            c.drawCircle(cx + 4f, cy + 1f, 1.7f, p)
            p.color = Color.rgb(50, 18, 10)
            c.drawCircle(cx + 4f, cy + 1f, .7f, p)
            c.restore()
        }
    }

    private fun button(c: Canvas, x: Float, y: Float, w: Float, h: Float, text: String, active: Boolean = false) {
        gradient(c, x, y, w, h, if (active) Color.rgb(166, 37, 23) else Color.rgb(83, 60, 42),
            if (active) Color.rgb(76, 8, 8) else Color.rgb(25, 21, 18), 4f)
        stroke(c, x, y, w, h, Color.rgb(16, 12, 10), 2f, 4f)
        stroke(c, x + 2, y + 2, w - 4, h - 4, gold, 1.2f, 3f)
        stroke(c, x + 5, y + 5, w - 10, h - 10, Color.rgb(122, 77, 42), 0.7f, 2f)
        rect(c, x + 7, y + 5, w - 14, 1f, Color.argb(100, 255, 220, 143))
        center(c, text, x + w / 2, y + h / 2 + 5, min(17f, h * .48f), if (active) paleGold else gold)
    }

    private fun section(c: Canvas, x: Float, y: Float, w: Float, h: Float, title: String) {
        gradient(c, x, y, w, h, Color.rgb(62, 49, 38), Color.rgb(29, 23, 19), 3f)
        p.shader = texture
        p.alpha = 105
        c.drawRoundRect(x + 1, y + 1, x + w - 1, y + h - 1, 3f, 3f, p)
        p.shader = null
        p.alpha = 255
        ornateBorder(c, x, y, w, h)
        gradient(c, x + 5, y + 5, w - 10, 31f, Color.rgb(113, 21, 17), Color.rgb(37, 25, 22), 2f)
        stroke(c, x + 5, y + 5, w - 10, 31f, Color.rgb(163, 117, 65), .8f)
        label(c, title, x + 15, y + 27, 17f, paleGold, true)
    }

    private fun field(c: Canvas, x: Float, y: Float, w: Float, caption: String, value: String) {
        label(c, caption, x, y + 13, 12.5f, ivory, true)
        val fx = x + 91
        val fw = w - 98
        gradient(c, fx, y - 1, fw, 27f, Color.rgb(13, 12, 11), Color.rgb(36, 29, 24), 3f)
        stroke(c, fx, y - 1, fw, 27f, Color.rgb(7, 6, 5), 2f, 3f)
        stroke(c, fx + 1, y, fw - 2, 25f, Color.rgb(154, 117, 70), .8f, 2f)
        label(c, value, fx + 8, y + 18, 13.5f, Color.WHITE, false)
    }

    private fun check(c: Canvas, x: Float, y: Float, text: String, checked: Boolean) {
        gradient(c, x, y, 17f, 17f, Color.rgb(255, 215, 111), Color.rgb(163, 95, 27), 2f)
        stroke(c, x, y, 17f, 17f, Color.rgb(38, 24, 14), 1f, 2f)
        if (checked) {
            p.color = Color.rgb(47, 38, 23)
            p.strokeWidth = 2.8f
            p.strokeCap = Paint.Cap.ROUND
            c.drawLine(x + 3, y + 9, x + 7, y + 13, p)
            c.drawLine(x + 7, y + 13, x + 14, y + 4, p)
        }
        label(c, text, x + 24, y + 14, 13f, ivory)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        viewW = width / density
        viewH = height / density
        val c = canvas
        c.save()
        c.scale(density, density)
        rect(c, 0f, 0f, viewW, viewH, dark)
        p.shader = texture
        p.alpha = 90
        c.drawRect(0f, 0f, viewW, viewH, p)
        p.shader = null
        p.alpha = 255

        if (page == 3) {
            drawLog(c)
        } else {
            drawHeader(c)
            drawTabs(c)
            drawFooter(c)
            val top = 133f
            val bottom = viewH - 72f
            c.save()
            c.clipRect(0f, top, viewW, bottom)
            c.translate(0f, top - scrollY)
            when (page) {
                0 -> drawClient(c)
                1 -> drawM2(c)
                else -> drawService(c)
            }
            c.restore()
        }
        c.restore()
    }

    private fun drawHeader(c: Canvas) {
        gradient(c, 0f, 0f, viewW, 88f, Color.rgb(68, 53, 39), Color.rgb(20, 17, 15))
        p.shader = texture
        p.alpha = 120
        c.drawRect(0f, 0f, viewW, 88f, p)
        p.shader = null
        p.alpha = 255
        ornateBorder(c, 1f, 1f, viewW - 2, 86f)
        label(c, "龍", 13f, 62f, 48f, paleGold, true)
        label(c, "东夷蛮荒", 76f, 48f, 29f, gold, true)
        label(c, "ANDROID 控制中心", 78f, 69f, 10.5f, ivory)
        label(c, "v0.0.4", viewW - 62f, 69f, 10.5f, paleGold, true)
    }

    private fun drawTabs(c: Canvas) {
        val y = 92f
        val gap = 3f
        val w = (viewW - 12f - gap * 2) / 3f
        val names = listOf("⚙ 客户端设置", "⚔ M2设置", "▤ 服务管理")
        for (i in 0..2) button(c, 6f + i * (w + gap), y, w, 40f, names[i], page == i)
    }

    private fun drawFooter(c: Canvas) {
        val y = viewH - 70f
        gradient(c, 0f, y, viewW, 70f, Color.rgb(61, 47, 35), Color.rgb(17, 15, 13))
        ornateBorder(c, 1f, y + 1, viewW - 2, 68f)
        label(c, "龍", 8f, y + 43f, 30f, gold, true)
        label(c, "连接状态：未连接", 43f, y + 23f, 11.5f, green, true)
        label(c, "游戏版本：0.0.4", 43f, y + 41f, 10.5f, ivory)
        label(c, "资源目录：mir2", 43f, y + 58f, 10.5f, ivory)
        button(c, viewW - 58f, y + 8f, 51f, 53f, "⌂", false)
    }

    private fun drawClient(c: Canvas) {
        val x = 7f; val w = viewW - 14f
        section(c, x, 0f, w, 151f, "客户端设置")
        field(c, 16f, 48f, w - 18f, "服务器地址：", "127.0.0.1")
        field(c, 16f, 84f, w - 18f, "服务器端口：", "7000")
        field(c, 16f, 120f, w - 18f, "素材目录：", "mir2")
        section(c, x, 160f, w, 105f, "画面设置")
        label(c, "画面模式：", 16f, 213f, 12.5f, ivory, true)
        label(c, "◉ 全屏模式", 104f, 213f, 12f, paleGold)
        label(c, "○ 窗口模式", 223f, 213f, 12f, ivory)
        label(c, "画面质量：", 16f, 246f, 12.5f, ivory, true)
        label(c, "高画质     ▾", 104f, 246f, 12.5f, paleGold)
        section(c, x, 274f, w, 104f, "音效设置")
        check(c, 18f, 325f, "背景音乐", true)
        check(c, 160f, 325f, "游戏音效", true)
        label(c, "音效音量：", 18f, 365f, 12f, ivory, true)
        gradient(c, 105f, 353f, w - 133f, 8f, Color.rgb(111, 62, 24), gold, 4f)
        section(c, x, 387f, w, 121f, "其他设置")
        check(c, 18f, 440f, "记住设置", true)
        check(c, 160f, 440f, "自动登录", false)
        button(c, 17f, 461f, (w - 43f) / 2f, 37f, "保存设置", true)
        button(c, 26f + (w - 43f) / 2f, 461f, (w - 43f) / 2f, 37f, "恢复默认")
    }

    private fun drawM2(c: Canvas) {
        val x = 7f; val w = viewW - 14f
        section(c, x, 0f, w, 213f, "M2服务器设置")
        label(c, "服务状态：", 16f, 54f, 12.5f, ivory, true)
        label(c, "● 运行中", 105f, 54f, 12.5f, green, true)
        button(c, w - 142f, 39f, 62f, 31f, "启动")
        button(c, w - 75f, 39f, 62f, 31f, "停止", true)
        button(c, w - 142f, 75f, 129f, 31f, "重启")
        field(c, 16f, 124f, w - 18f, "监听地址：", "127.0.0.1")
        field(c, 16f, 163f, w - 18f, "服务端口：", "7000")
        section(c, x, 221f, w, 112f, "数据库设置")
        field(c, 16f, 270f, w - 18f, "数据库路径：", "./DB")
        label(c, "数据库类型：", 16f, 320f, 12.5f, ivory, true)
        label(c, "SQLite      ▾", 108f, 320f, 12.5f, paleGold)
        section(c, x, 341f, w, 177f, "游戏配置")
        field(c, 16f, 390f, w - 18f, "游戏名称：", "东夷蛮荒")
        field(c, 16f, 429f, w - 18f, "游戏端口：", "7100")
        field(c, 16f, 468f, w - 18f, "地图路径：", "./mir2/map")
        check(c, 18f, 489f, "自动启动", true)
        button(c, 17f, 536f, (w - 43f) / 2f, 37f, "保存配置", true)
        button(c, 26f + (w - 43f) / 2f, 536f, (w - 43f) / 2f, 37f, "恢复默认")
        label(c, "以上仅为界面布局示例，未连接服务端。", 12f, 595f, 10.5f, ivory)
    }

    private fun drawService(c: Canvas) {
        val x = 7f; val w = viewW - 14f
        section(c, x, 0f, w, 285f, "服务运行状态")
        val names = listOf("登录网关 (LoginGate)", "游戏网关 (GameGate)", "选服网关 (SelGate)",
            "登录服务器 (LoginSvr)", "游戏服务器 (GameSvr)", "数据库服务器 (DBSvr)")
        val ports = listOf("7000", "7200", "7100", "5500", "5000", "无")
        for (i in names.indices) {
            val yy = 51f + i * 35f
            rect(c, 16f, yy - 10f, 9f, 9f, Color.rgb(46, 226, 50), 5f)
            label(c, names[i], 32f, yy, 11.2f, ivory)
            label(c, "端口：" + ports[i], w - 91f, yy, 10.5f, paleGold, true)
            if (i < 5) rect(c, 15f, yy + 10f, w - 30f, .6f, Color.rgb(91, 72, 53))
        }
        section(c, x, 293f, w, 166f, "运行信息")
        val info = listOf("在线人数：" to "3 人", "连接总数：" to "5 个", "运行时间：" to "0 天 00:03:27", "数据库状态：" to "正常")
        for (i in info.indices) {
            val yy = 348f + i * 27f
            label(c, info[i].first, 17f, yy, 12f, ivory)
            label(c, info[i].second, w - 116f, yy, 12f, if (i == 3) green else ivory, true)
            rect(c, 15f, yy + 8f, w - 30f, .5f, Color.rgb(91, 72, 53))
        }
        section(c, x, 467f, w, 211f, "日志输出")
        check(c, 17f, 516f, "自动滚动", true)
        rect(c, 15f, 545f, w - 30f, 85f, Color.rgb(17, 15, 14), 2f)
        stroke(c, 15f, 545f, w - 30f, 85f, Color.rgb(160, 119, 70), 1f, 2f)
        label(c, "[09:20:31] 服务启动完成！", 22f, 566f, 10.5f, Color.rgb(123, 211, 236))
        label(c, "[09:20:18] 正在启动游戏服务器...", 22f, 585f, 10.5f, Color.rgb(123, 211, 236))
        label(c, "[09:20:17] 正在启动数据库服务器...", 22f, 604f, 10.5f, Color.rgb(123, 211, 236))
        button(c, 16f, 638f, (w - 40f) / 2f, 32f, "放大日志 · 单页显示", true)
        button(c, 24f + (w - 40f) / 2f, 638f, (w - 40f) / 2f, 32f, "导出日志")
        logTapBounds.set(12f, 635f, viewW - 12f, 674f)
    }

    private fun drawLog(c: Canvas) {
        gradient(c, 0f, 0f, viewW, 55f, Color.rgb(73, 55, 39), Color.rgb(20, 17, 15))
        ornateBorder(c, 1f, 1f, viewW - 2, 53f)
        label(c, "‹ 返回", 14f, 34f, 15f, gold, true)
        center(c, "服务运行日志", viewW / 2, 34f, 19f, paleGold)
        section(c, 7f, 62f, viewW - 14f, viewH - 137f, "日志详细输出")
        val logs = listOf(
            "[09:20:31] 服务启动完成！", "[09:20:18] 正在启动游戏服务器...",
            "[09:20:17] 正在启动数据库服务器...", "[09:20:15] 服务初始化完成。",
            "[09:20:12] 登录网关等待连接。", "[09:20:10] 游戏网关等待连接。",
            "[09:20:08] 选服网关等待连接。", "[09:20:05] 登录服务器等待连接。",
            "[09:20:02] 数据库服务等待连接。", "[09:19:58] UI 原型已加载。",
            "[09:19:55] 当前内容为静态样例。"
        )
        var yy = 116f
        for (line in logs) {
            label(c, line, 18f, yy, 13f, Color.rgb(127, 215, 238))
            yy += 29f
        }
        label(c, "仅供 UI 布局验收，不采集真实日志。", 15f, viewH - 54f, 10.5f, ivory)
    }

    private fun contentHeight(): Float = when (page) {
        0 -> 520f
        1 -> 620f
        2 -> 690f
        else -> 0f
    }

    fun back(): Boolean {
        if (page == 3) {
            page = 2
            scrollY = 0f
            invalidate()
            return true
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x / density
        val y = event.y / density
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = x; downY = y; lastY = y; moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = lastY - y
                if (kotlin.math.abs(y - downY) > 5f) moved = true
                if (page != 3 && downY > 133f && downY < viewH - 72f) {
                    scrollY = (scrollY + dy).coerceIn(0f, max(0f, contentHeight() - (viewH - 205f)))
                    invalidate()
                }
                lastY = y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) {
                    if (page == 3) {
                        if (y < 55f) back()
                    } else if (y in 92f..132f) {
                        val w = (viewW - 18f) / 3f
                        page = ((x - 6f) / (w + 3f)).toInt().coerceIn(0, 2)
                        scrollY = 0f
                        invalidate()
                    } else if (y >= viewH - 70f && x > viewW - 65f) {
                        page = 0; scrollY = 0f; invalidate()
                    } else if (page == 2 && logTapBounds.contains(x, y - 133f + scrollY)) {
                        page = 3; scrollY = 0f; invalidate()
                    }
                }
                return true
            }
        }
        return true
    }
}
