package com.rohitt.lily

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast

class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private var character: TextView? = null
    private lateinit var params: WindowManager.LayoutParams

    override fun onCreate() {
        super.onCreate()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        character = TextView(this).apply {
            text = "🐱"
            textSize = 48f
            gravity = Gravity.CENTER
            setPadding(12, 12, 12, 12)
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 30
            y = 250
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        character?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()

                    if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) {
                        moved = true
                    }

                    params.x = startX + dx
                    params.y = startY + dy

                    character?.let {
                        windowManager.updateViewLayout(it, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        Toast.makeText(
                            this,
                            "Hey! I'm Lily. Nice to see you! 💗",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    true
                }

                else -> true
            }
        }

        windowManager.addView(character, params)
    }

    override fun onDestroy() {
        character?.let {
            if (it.isAttachedToWindow) {
                windowManager.removeView(it)
            }
        }
        character = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
