package com.mir2.android

import android.graphics.RectF
import kotlin.math.min

/**
 * Single source of truth for mapping the Delphi virtual scene to the Android view.
 * The reference scene remains 800x600 until the ten-year client source/assets prove
 * a different logical canvas. Drawing, overlay hit zones and Android EditText bounds
 * must all use this same letterboxed transform.
 */
internal class VirtualCanvasTransform(
    viewWidth: Int,
    viewHeight: Int,
    val logicalWidth: Float = LOGICAL_WIDTH,
    val logicalHeight: Float = LOGICAL_HEIGHT
) {
    val scale: Float = if (viewWidth > 0 && viewHeight > 0)
        min(viewWidth / logicalWidth, viewHeight / logicalHeight) else 0f
    val offsetX: Float = (viewWidth - logicalWidth * scale) / 2f
    val offsetY: Float = (viewHeight - logicalHeight * scale) / 2f

    data class Point(val x: Float, val y: Float)

    fun toVirtual(viewX: Float, viewY: Float): Point? {
        if (scale <= 0f) return null
        val x = (viewX - offsetX) / scale
        val y = (viewY - offsetY) / scale
        if (x < 0f || y < 0f || x >= logicalWidth || y >= logicalHeight) return null
        return Point(x, y)
    }

    fun toViewRect(x: Float, y: Float, width: Float, height: Float): RectF =
        RectF(offsetX + x * scale, offsetY + y * scale,
            offsetX + (x + width) * scale, offsetY + (y + height) * scale)

    companion object {
        const val LOGICAL_WIDTH = 800f
        const val LOGICAL_HEIGHT = 600f
    }
}
