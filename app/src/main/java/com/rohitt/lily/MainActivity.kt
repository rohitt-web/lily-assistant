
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
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {

    private lateinit var messages: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var input: EditText
    private lateinit var sendButton: Button

    private val workerUrl =
        "https://autumn-mountain-dec5.mr-rohit1508.workers.dev"

    private data class ChatMessage(
        val role: String,
        val text: String
    )

    private val conversation = mutableListOf<ChatMessage>()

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

        sendButton = Button(this).apply {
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
        conversation.add(ChatMessage("user", message))
        input.text.clear()

        sendButton.isEnabled = false
        addMessage("Thinking... 💭", false)

        Thread {
            var reply: String

            try {
                val history = JSONArray()

                // Keep only the latest 20 messages.
                val recentMessages = conversation.takeLast(20)

                for (item in recentMessages) {
                    history.put(
                        JSONObject()
                            .put("role", item.role)
                            .put("text", item.text)
                    )
                }

                val requestBody = JSONObject()
                    .put("messages", history)
                    .toString()

                val connection =
                    URL(workerUrl).openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 30000
                connection.readTimeout = 90000
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )

                connection.outputStream.use {
                    it.write(requestBody.toByteArray(Charsets.UTF_8))
                }

                val responseCode = connection.responseCode

                val responseStream =
                    if (responseCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }

                val responseText = responseStream
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: ""

                connection.disconnect()

                val json = JSONObject(responseText)

                if (responseCode in 200..299) {
                    reply = json.optString(
                        "reply",
                        "I couldn't understand the response."
                    )
                } else {
                    reply = "Server error: " +
                        json.optString("error", "Please try again.")
                }

            } catch (e: Exception) {
                reply = "Error: ${e.javaClass.simpleName}: ${e.message}"
            }

            runOnUiThread {
                if (messages.childCount > 0) {
                    messages.removeViewAt(messages.childCount - 1)
                }

                conversation.add(ChatMessage("model", reply))
                addMessage(reply, false)
                sendButton.isEnabled = true
            }

        }.start()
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
            dp(280),
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = if (isUser) Gravity.END else Gravity.START
            bottomMargin = dp(10)
        }

        messages.addView(bubble, params)

        scrollView.post {
            scrollView.fullScroll(View.FOCUS_DOWN)
        }
    }
}
