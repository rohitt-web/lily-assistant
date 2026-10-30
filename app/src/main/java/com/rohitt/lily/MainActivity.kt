
package com.rohitt.lily

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {

    private lateinit var messages: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var input: EditText

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(12))
            setBackgroundColor(Color.rgb(250, 245, 249))
        }

        val header = TextView(this).apply {
            text = "Lily 💗"
            textSize = 28f
            setTextColor(Color.rgb(120, 45, 90))
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(12))
        }

        val floatButton = Button(this).apply {
            text = "Bring Lily to my screen"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    startService(
                        Intent(this@MainActivity, FloatingService::class.java)
                    )
                } else {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            }
        }

        scrollView = ScrollView(this).apply {
            isFillViewport = true
        }

        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(12), dp(4), dp(12))
        }

        scrollView.addView(messages)

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        input = EditText(this).apply {
            hint = "Message Lily..."
            textSize = 16f
            maxLines = 4
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(Color.WHITE)
        }

        val sendButton = Button(this).apply {
            text = "Send"
            setOnClickListener { sendMessage() }
        }

        inputRow.addView(
            input,
            LinearLayout.LayoutParams(0, dp(55), 1f)
        )

        inputRow.addView(
            sendButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(55)
            )
        )

        root.addView(header)
        root.addView(floatButton)
        root.addView(
            scrollView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        root.addView(inputRow)

        setContentView(root)

        addMessage(
            "Hey! I'm Lily. What are we doing today?",
            false
        )
    }

    private fun sendMessage() {
        val message = input.text.toString().trim()

        if (message.isEmpty()) return

        addMessage(message, true)
        input.text.clear()

        addMessage(
            "I'm here! My AI brain isn't connected yet. 💗",
            false
        )
    }

    private fun addMessage(text: String, isUser: Boolean) {
        val bubble = TextView(this).apply {
            this.text = text
            textSize = 16f
            setTextColor(Color.rgb(45, 45, 45))
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(
                if (isUser) Color.rgb(220, 200, 245)
                else Color.WHITE
            )
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = if (isUser) Gravity.END else Gravity.START
            bottomMargin = dp(10)
            maxWidth = dp(280)
        }

        messages.addView(bubble, params)

        scrollView.post {
            scrollView.fullScroll(View.FOCUS_DOWN)
        }
    }
}
