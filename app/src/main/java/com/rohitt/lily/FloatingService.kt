
package com.rohitt.lily

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class FloatingService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private var character: ImageView? = null
    private var panel: LinearLayout? = null

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onCreate() {
        super.onCreate()

        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        character = ImageView(this).apply {
            setImageResource(R.drawable.lily_character)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.TRANSPARENT)
        }

        params = WindowManager.LayoutParams(
            dp(88),
            dp(124),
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

                    if (abs(dx) > 8 || abs(dy) > 8) {
                        moved = true
                    }

                    params.x = startX + dx
                    params.y = startY + dy
                    character?.let {
                        wm.updateViewLayout(it, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }

                else -> true
            }
        }

        wm.addView(character, params)
    }

    private fun togglePanel() {
        if (panel != null) {
            closePanel()
            return
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 22, 28, 22)
            setBackgroundColor(Color.rgb(255, 235, 245))
        }

        val title = TextView(this).apply {
            text = "Lily 💗"
            textSize = 23f
            setTextColor(Color.rgb(120, 45, 90))
            typeface = Typeface.DEFAULT_BOLD
        }

        val message = TextView(this).apply {
            text = "Hey! I'm Lily. What are we doing today?"
            textSize = 16f
            setTextColor(Color.DKGRAY)
            setPadding(0, 18, 0, 18)
        }

        val openChat = Button(this).apply {
            text = "Open Lily chat"
            setOnClickListener {
                try {
                    val intent = Intent(this@FloatingService, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    startActivity(intent)
                    closePanel()
                } catch (e: Exception) {
                    message.text = "I couldn't open the chat. Please open Lily from your apps."
                }
            }
        }

        val close = Button(this).apply {
            text = "Close"
            setOnClickListener { closePanel() }
        }

        layout.addView(title)
        layout.addView(message)
        layout.addView(openChat)
        layout.addView(close)

        val panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 30
            y = 350
        }

        panel = layout
        wm.addView(layout, panelParams)
    }

    private fun closePanel() {
        panel?.let {
            wm.removeView(it)
            panel = null
        }
    }

    override fun onDestroy() {
        closePanel()

        character?.let {
            if (it.isAttachedToWindow) {
                wm.removeView(it)
            }
        }

        character = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
