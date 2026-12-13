package com.mir2.android

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(28, 24, 20))
            setPadding(28, 24, 28, 24)
        }
        val title = TextView(this).apply {
            text = "东夷蛮荒"
            textSize = 30f
            setTextColor(Color.rgb(218, 190, 132))
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "Android 客户端重建工程\n第一阶段：资源目录与 WIL/WIX 加载基础"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 0)
        }
        root.addView(title)
        root.addView(subtitle)
        setContentView(root)
    }
}
