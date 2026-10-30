package com.rohitt.lily

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(40, 40, 40, 40)
        }

        val title = TextView(this).apply {
            text = "Meet Lily 🐱"
            textSize = 30f
            gravity = Gravity.CENTER
        }

        val description = TextView(this).apply {
            text = "Your little AI companion"
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 40)
        }

        val startButton = Button(this).apply {
            text = "Bring Lily to my screen"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    startService(Intent(this@MainActivity, FloatingService::class.java))
                } else {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            }
        }

        layout.addView(title)
        layout.addView(description)
        layout.addView(startButton)

        setContentView(layout)
    }
}
