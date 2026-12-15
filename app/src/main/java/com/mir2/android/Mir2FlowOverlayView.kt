package com.mir2.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import org.json.JSONObject
import kotlin.math.min

class Mir2FlowOverlayView(
    context: Context,
    private val config: JSONObject,
    private val onAction: (String) -> Unit
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var screen = "server"
    private var title = ""
    private var lines: List<String> = emptyList()
    private var actions: Map<String, String> = emptyMap()
    private var hitZones = JSONObject()
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    init { isClickable = true; setWillNotDraw(false) }

    fun show(screenName: String, heading: String, content: List<String>, buttons: Map<String, String>) {
        screen = screenName
        title = heading
        lines = content
        actions = buttons
        hitZones = config.optJSONObject(screenName) ?: JSONObject()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        scale = min(width / 800f, height / 600f)
        offsetX = (width - 800f * scale) / 2f
        offsetY = (height - 600f * scale) / 2f
        val save = canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)
        paint.color = 0xFFFFE4BD.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 21f
        paint.setShadowLayer(3f, 1f, 2f, 0xFF120B06.toInt())
        canvas.drawText(title, 400f, titleY(), paint)
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 15f
        lines.forEachIndexed { index, line -> canvas.drawText(line, 275f, contentY(index), paint) }
        val zones = hitZones.optJSONArray("buttons")
        if (zones != null) for (i in 0 until zones.length()) {
            val zone = zones.optJSONObject(i) ?: continue
            val id = zone.optString("id")
            val label = actions[id] ?: continue
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = if (id.startsWith("character_")) 14f else 16f
            val x = zone.optDouble("x", 0.0).toFloat()
            val y = zone.optDouble("y", 0.0).toFloat()
            val w = zone.optDouble("w", 0.0).toFloat()
            val h = zone.optDouble("h", 0.0).toFloat()
            canvas.drawText(label, x + w / 2f, y + h / 2f + 5f, paint)
        }
        paint.clearShadowLayer()
        canvas.restoreToCount(save)
    }

    private fun titleY() = when (screen) {
        "server" -> 220f
        "characters", "create" -> 205f
        "announcement" -> 220f
        "delete" -> 245f
        else -> 210f
    }

    private fun contentY(index: Int) = when (screen) {
        "server" -> 245f + index * 25f
        "characters" -> 235f + index * 24f
        "create" -> 235f + index * 23f
        "announcement" -> 265f + index * 24f
        "delete" -> 285f + index * 25f
        else -> 260f + index * 24f
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_UP) return true
        if (scale <= 0f) return true
        val x = (event.x - offsetX) / scale
        val y = (event.y - offsetY) / scale
        val zones = hitZones.optJSONArray("buttons") ?: return true
        for (i in 0 until zones.length()) {
            val z = zones.optJSONObject(i) ?: continue
            val id = z.optString("id")
            if (!actions.containsKey(id)) continue
            val left = z.optDouble("x", 0.0).toFloat()
            val top = z.optDouble("y", 0.0).toFloat()
            val right = left + z.optDouble("w", 0.0).toFloat()
            val bottom = top + z.optDouble("h", 0.0).toFloat()
            if (x >= left && x <= right && y >= top && y <= bottom) {
                onAction(id)
                return true
            }
        }
        return true
    }
}
