
package com.rohitt.lily

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {

    private lateinit var chatLayout: LinearLayout
    private lateinit var input: EditText
    private lateinit var scrollView: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
            setBackgroundColor(Color.rgb(248, 246, 250))
        }

        val title = TextView(this).apply {
            text = "Lily"
            textSize = 26f
            setTextColor(Color.rgb(65, 50, 85))
            gravity = Gravity.CENTER
        }
        root.addView(title)

        val overlayButton = Button(this).apply {
            text = "Bring Lily to my screen"
            setOnClickListener {
                try {
                    startService(Intent(this@MainActivity, FloatingService::class.java))
                    addMessage("Lily", "I'm on your screen now.")
                } catch (e: Exception) {
                    addMessage("Lily", "I couldn't start the floating character.")
                }
            }
        }
        root.addView(overlayButton)

        scrollView = ScrollView(this)
        chatLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 12, 4, 12)
        }

        scrollView.addView(chatLayout)
        root.addView(
            scrollView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        input = EditText(this).apply {
    hint = "Tell Lily what to do..."
    setSingleLine(true)
        }

        inputRow.addView(
            input,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )

        val sendButton = Button(this).apply {
            text = "Send"
            setOnClickListener { private fun sendMessage() {
    val message = input.text.toString().trim()
    if (message.isEmpty()) return

    addMessage("You", message)
    input.text.clear()

    var command = message.lowercase()
        .replace(Regex("[?.!,]+$"), "")
        .trim()

    // Remove common polite openings
    val openings = listOf(
        "can you ",
        "could you ",
        "would you ",
        "please ",
        "hey lily ",
        "lily "
    )

    var changed = true
    while (changed) {
        changed = false
        for (opening in openings) {
            if (command.startsWith(opening)) {
                command = command.removePrefix(opening).trim()
                changed = true
                break
            }
        }
    }

    when {
        command.startsWith("open ") ||
        command.startsWith("launch ") ||
        command.startsWith("start ") -> {
            val target = command
                .removePrefix("open ")
                .removePrefix("launch ")
                .removePrefix("start ")
                .trim()

            openApp(target)
        }

        command.startsWith("search for ") -> {
            searchWeb(message.substringAfter("search for ").trim())
        }

        command.startsWith("search ") -> {
            searchWeb(message.substringAfter("search ").trim())
        }

        command.startsWith("find information about ") -> {
            searchWeb(message.substringAfter("find information about ").trim())
        }

        command.startsWith("look up ") -> {
            searchWeb(message.substringAfter("look up ").trim())
        }

        command.startsWith("find ") -> {
            searchWeb(command.removePrefix("find ").trim())
        }

        command.startsWith("go to ") ||
        command.startsWith("take me to ") ||
        command.startsWith("visit ") -> {
            val target = command
                .removePrefix("go to ")
                .removePrefix("take me to ")
                .removePrefix("visit ")
                .trim()

            openWebsite(target)
        }

        else -> {
            addMessage(
                "Lily",
                "I don't understand that command yet. Try asking me to open an app or search for something."
            )
        }
    }
            } }
        }
        inputRow.addView(sendButton)

        root.addView(inputRow)
        setContentView(root)

        addMessage("Lily", "I'm ready. Try saying 'open YouTube' or 'search for cats'.")
    }

    private fun addMessage(sender: String, message: String) {
        val textView = TextView(this).apply {
            text = "$sender: $message"
            textSize = 16f
            setTextColor(Color.rgb(45, 40, 50))
            setPadding(12, 10, 12, 10)
        }

        chatLayout.addView(textView)
        scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun sendMessage() {
        val message = input.text.toString().trim()
        if (message.isEmpty()) return

        addMessage("You", message)
        input.text.clear()

        val command = message.lowercase()

        when {
            command.startsWith("open ") -> {
                openApp(command.removePrefix("open ").trim())
            }

            command.startsWith("search for ") -> {
                searchWeb(message.substringAfter("search for ").trim())
            }

            command.startsWith("search ") -> {
                searchWeb(message.substringAfter("search ").trim())
            }

            command.startsWith("go to ") -> {
                openWebsite(message.substringAfter("go to ").trim())
            }

            else -> {
                addMessage(
                    "Lily",
                    "I don't know how to do that yet. Try 'open Firefox' or 'search for something'."
                )
            }
        }
    }

    private fun openApp(target: String) {
        val packages = when (target) {
            "youtube" -> listOf("com.google.android.youtube", "app.revanced.android.youtube")
            "firefox" -> listOf("org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix")
            "chrome" -> listOf("com.android.chrome")
            "settings" -> listOf("com.android.settings")
            "camera" -> listOf("com.sec.android.app.camera")
            "gallery" -> listOf("com.sec.android.gallery3d")
            else -> emptyList()
        }

        for (packageName in packages) {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                startActivity(launchIntent)
                addMessage("Lily", "Opening $target.")
                return
            }
        }

        addMessage("Lily", "I couldn't find $target on your phone.")
    }

    private fun searchWeb(query: String) {
        if (query.isBlank()) {
            addMessage("Lily", "What should I search for?")
            return
        }

        val url = "https://www.google.com/search?q=${Uri.encode(query)}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))

        try {
            startActivity(intent)
            addMessage("Lily", "Opening a web search for: $query")
        } catch (e: Exception) {
            addMessage("Lily", "I couldn't open a browser.")
        }
    }

    private fun openWebsite(target: String) {
        if (target.isBlank()) {
            addMessage("Lily", "Which website should I open?")
            return
        }

        val address = if (
            target.startsWith("http://") || target.startsWith("https://")
        ) target else "https://$target"

        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
            addMessage("Lily", "Opening $target.")
        } catch (e: Exception) {
            addMessage("Lily", "I couldn't open that website.")
        }
    }
}
