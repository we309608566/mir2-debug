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
    private val onHitTest: (String, Float, Float) -> String?,
    private val onPointer: (String, Float, Float, Boolean) -> Unit,
    private val onTextureRect: (Int) -> IntArray,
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
        paint.setShadowLayer(3f, 1f, 2f, 0xFF120B06.toInt())
        when (screen) {
            "server" -> {
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = 19f
                canvas.drawText(title, 400f, 132f, paint)
                paint.textSize = 12f
                lines.take(2).forEachIndexed { index, line ->
                    canvas.drawText(line, 400f, 153f + index * 16f, paint)
                }
                // Labels follow the decoded button rectangles, not a separate guessed layout.
                paint.textSize = 14f
                listOf("server_primary", "server_secondary").forEachIndexed { index, id ->
                    val rect = onTextureRect(17 + index)
                    if (rect.size >= 4 && rect[2] > 0 && rect[3] > 0) {
                        val label = actions[id].orEmpty()
                        if (label.isNotEmpty()) {
                            canvas.drawText(label, rect[0] + rect[2] / 2f,
                                rect[1] + rect[3] / 2f + 5f, paint)
                        }
                    }
                }
            }
            "delete" -> {
                // Delphi DMessageDlg size=1: text origin is modal-local (39,38).
                val rect = onTextureRect(20)
                val x = rect.getOrElse(0) { 210 } + 39f
                val y = rect.getOrElse(1) { 210 } + 38f
                paint.textAlign = Paint.Align.LEFT
                paint.textSize = 14f
                lines.forEachIndexed { index, line -> canvas.drawText(line, x, y + index * 16f, paint) }
            }
            "announcement" -> {
                // Delphi FState.pas:2033-2038 places the notice text at modal-local (23,20).
                val rect = onTextureRect(20)
                val x = rect.getOrElse(0) { 250 } + 23f
                val y = rect.getOrElse(1) { 130 } + 20f
                paint.textAlign = Paint.Align.LEFT
                paint.textSize = 13f
                lines.forEachIndexed { index, line -> canvas.drawText(line, x, y + index * 14f, paint) }
            }
            // Character names are positioned by the source-derived labelX/labelY entries below.
            // The create panel's captions/icons are baked into Prguse[73].
        }
        val zones = hitZones.optJSONArray("buttons")
        if (zones != null) for (i in 0 until zones.length()) {
            val zone = zones.optJSONObject(i) ?: continue
            val id = zone.optString("id")
            val label = actions[id] ?: continue
            paint.textAlign = if (zone.optString("labelAlign") == "left") Paint.Align.LEFT else Paint.Align.CENTER
            paint.textSize = if (id.startsWith("character_")) 14f else 16f
            val serverSlot = if (screen == "server") when (id) {
                "server_primary" -> 17
                "server_secondary" -> 18
                else -> -1
            } else -1
            val buttonRect = if (serverSlot >= 0) onTextureRect(serverSlot) else intArrayOf()
            val x = if (serverSlot >= 0) {
                buttonRect.getOrElse(0) { 0 } + buttonRect.getOrElse(2) { 0 } / 2f
            } else zone.optDouble("labelX", zone.optDouble("x", 0.0) + zone.optDouble("w", 0.0) / 2.0).toFloat()
            val y = if (serverSlot >= 0) {
                buttonRect.getOrElse(1) { 0 } + buttonRect.getOrElse(3) { 0 } / 2f + 5f
            } else zone.optDouble("labelY", zone.optDouble("y", 0.0) + zone.optDouble("h", 0.0) / 2.0 + 5.0).toFloat()
            canvas.drawText(label, x, y, paint)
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
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { onPointer(screen, event.x, event.y, true); return true }
            MotionEvent.ACTION_MOVE -> { onPointer(screen, event.x, event.y, true); return true }
            MotionEvent.ACTION_CANCEL -> { onPointer(screen, event.x, event.y, false); return true }
            MotionEvent.ACTION_UP -> onPointer(screen, event.x, event.y, false)
            else -> return true
        }
        if (scale <= 0f) return true
        // nativeHitTest() converts surface-pixel coordinates into the 800x600
        // virtual canvas using the GL viewport. Do not pass the already-normalized
        // canvas coordinates here: that would apply the aspect-ratio transform twice.
        val nativeAction = onHitTest(screen, event.x, event.y)
        if (nativeAction != null && actions.containsKey(nativeAction)) {
            onAction(nativeAction)
            performClick()
            return true
        }

        // Configured Delphi-layout zones are a fallback when a WIL child frame
        // failed to decode or its texture bounds are not yet available. This keeps
        // the server and character-slot controls usable without inventing new UI.
        val drawScale = min(width / 800f, height / 600f)
        if (drawScale > 0f) {
            val ox = (width - 800f * drawScale) / 2f
            val oy = (height - 600f * drawScale) / 2f
            val vx = (event.x - ox) / drawScale
            val vy = (event.y - oy) / drawScale
            val zones = hitZones.optJSONArray("buttons")
            if (zones != null) for (i in 0 until zones.length()) {
                val zone = zones.optJSONObject(i) ?: continue
                val id = zone.optString("id")
                if (!actions.containsKey(id)) continue
                val left = zone.optDouble("x", 0.0).toFloat()
                val top = zone.optDouble("y", 0.0).toFloat()
                val right = left + zone.optDouble("w", 0.0).toFloat()
                val bottom = top + zone.optDouble("h", 0.0).toFloat()
                if (vx >= left && vx < right && vy >= top && vy < bottom) {
                    onAction(id)
                    performClick()
                    return true
                }
            }
        }
        performClick()
        return true
    }
}
