package com.dongyimanhuang.engine

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.util.Log

/** Launcher only: routes users to the game client or the standalone resource preview. */
class HomeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(32), dp(28), dp(32))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xff171914.toInt(), 0xff080a08.toInt())
            )
        }
        val title = TextView(this).apply {
            text = "东夷蛮荒"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xffffe3ad.toInt())
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "客户端入口"
            textSize = 14f
            setTextColor(0xffb8ad96.toInt())
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(-1, dp(58)))
        root.addView(subtitle, LinearLayout.LayoutParams(-1, dp(34)))

        root.addView(entryButton("进入游戏", "启动正式客户端流程") {
            startActivity(Intent(this, MainActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(42) })

        root.addView(entryButton("素材预览", "独立浏览 WIL / WIX 客户端素材") {
            startActivity(Intent(this, ResourcePreviewActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(18) })

        val footer = TextView(this).apply {
            text = "游戏客户端与素材预览相互独立"
            textSize = 12f
            setTextColor(0xff77786e.toInt())
            gravity = Gravity.CENTER
        }
        root.addView(footer, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(32) })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                Log.w("Mir2Home", "Unable to open all-files access settings", e)
            }
        }
    }

    private fun entryButton(title: String, detail: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = "$title\n$detail"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xffffedc6.toInt())
            background = GradientDrawable().apply {
                orientation = GradientDrawable.Orientation.TOP_BOTTOM
                colors = intArrayOf(0xff796447.toInt(), 0xff30271d.toInt())
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), 0xffb59a68.toInt())
            }
            setOnClickListener { action() }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
