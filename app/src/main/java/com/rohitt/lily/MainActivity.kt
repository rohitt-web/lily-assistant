
package com.rohitt.lily

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.Manifest
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.os.Build

class MainActivity : Activity() {

    private lateinit var chatLayout: LinearLayout
    private lateinit var input: EditText
    private lateinit var scrollView: ScrollView

    private val microphoneRequest = 101
    private var speechRecognizer: SpeechRecognizer? = null
    private var awaitingAppChoice = false
    private var awaitingShareDestination = false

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

        val micButton = Button(this).apply {
            text = "🎙"
            setOnClickListener { requestMicrophone() }
        }
        inputRow.addView(micButton)

        val sendButton = Button(this).apply {
            text = "Send"
            setOnClickListener { sendMessage() }
        }
        inputRow.addView(sendButton)

        root.addView(inputRow)
        setContentView(root)

        addMessage("Lily", "I'm ready. Type a command or tap the microphone.")
    }

    private fun requestMicrophone() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                microphoneRequest
            )
        } else {
            startSpeechRecognition()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == microphoneRequest) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                startSpeechRecognition()
            } else {
                addMessage("Lily", "Microphone permission was denied.")
            }
        }
    }

    private fun startSpeechRecognition() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        ) {
            addMessage("Lily", "On-device speech recognition isn't available.")
            return
        }

        try {
            speechRecognizer?.destroy()

            speechRecognizer =
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)

            speechRecognizer?.setRecognitionListener(
                object : RecognitionListener {

                    override fun onReadyForSpeech(params: Bundle?) {
                        addMessage("Lily", "I'm listening...")
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        addMessage("Lily", "Processing your voice...")
                    }

                    override fun onError(error: Int) {
                       addMessage("Lily", "Speech recognition error code: $error")
                    }

                    override fun onResults(results: Bundle?) {
                        val spokenText = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()

                        if (!spokenText.isNullOrBlank()) {
                            input.setText(spokenText)
                            sendMessage()
                        } else {
                            addMessage("Lily", "I didn't catch that.")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                }
            )

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }

            speechRecognizer?.startListening(intent)

        } catch (e: Exception) {
            addMessage("Lily", "I couldn't start on-device speech recognition.")
        }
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
        .replace(Regex("[?.!,]+$"), "")
        .trim()

    val cleaned = command
        .removePrefix("hey lily ")
        .removePrefix("lily ")
        .removePrefix("please ")
        .trim()

// Handle pending conversations.
if (awaitingShareDestination) {
    awaitingShareDestination = false

    if (cleaned in listOf("cancel", "never mind", "nevermind")) {
        addMessage("Lily", "Alright, cancelled.")
        return
    }

    val destination = cleaned
        .removePrefix("to ")
        .removePrefix("on ")
        .removePrefix("through ")
        .removePrefix("using ")
        .trim()

    openApp(destination)
    return
}

if (awaitingAppChoice) {
    awaitingAppChoice = false

    if (cleaned in listOf("cancel", "never mind", "nevermind")) {
        addMessage("Lily", "Alright, cancelled.")
        return
    }

    val appName = cleaned
        .removePrefix("from ")
        .removePrefix("on ")
        .removePrefix("using ")
        .removePrefix("through ")
        .trim()

    openApp(appName)
    return
}


    when {

// Photo-sharing requests.
cleaned.contains("share a photo") ||
cleaned.contains("share photo") ||
cleaned.contains("share a picture") ||
cleaned.contains("send a photo") ||
cleaned.contains("send a picture") -> {

    awaitingShareDestination = true

    addMessage(
        "Lily",
        "Where would you like to share it? Instagram, WhatsApp, or another app?"
    )
}

        // Ask which app to use for messaging.
        cleaned.contains("message someone") ||
        cleaned.contains("message somebody") ||
        cleaned.contains("message a friend") ||
        cleaned.contains("send a message") ||
        cleaned.contains("text someone") ||
        cleaned.contains("chat with someone") ||
        cleaned.contains("talk to someone") -> {

            val requestedApp = listOf("from ", "on ", "using ","through ")
                .firstNotNullOfOrNull { prefix ->
                    cleaned.substringAfter(prefix, "")
                        .takeIf { cleaned.contains(prefix) }
                }
                val appName = cleaned
    .removePrefix("from ")
    .removePrefix("on ")
    .removePrefix("using ")
    .removePrefix("through ")
    .trim()

            if (!requestedApp.isNullOrBlank()) {
                openApp(requestedApp.trim())
            } else {
                awaitingAppChoice = true
                addMessage(
                    "Lily",
                    "Which app would you like to use? You can say WhatsApp, Instagram, or another app."
                )
            }
        }

        // Video and entertainment requests.
        cleaned.contains("watch") ||
        cleaned.contains("youtube") ||
        cleaned.contains("video") -> {
            openApp("youtube")
        }

        // Browser requests.
        cleaned.contains("browse the internet") ||
        cleaned.contains("open the internet") ||
        cleaned.contains("use the browser") -> {
            openApp("firefox")
        }

        // Explicit app-launch requests.
        cleaned.startsWith("open ") ||
        cleaned.startsWith("launch ") ||
        cleaned.startsWith("start ") -> {
            val target = cleaned
                .removePrefix("open ")
                .removePrefix("launch ")
                .removePrefix("start ")
                .trim()

            openApp(target)
        }

        // Website searches.
        cleaned.startsWith("search for ") ||
        cleaned.startsWith("search ") ||
        cleaned.startsWith("find information about ") ||
        cleaned.startsWith("look up ") ||
        cleaned.startsWith("find ") -> {
            val query = cleaned
                .removePrefix("search for ")
                .removePrefix("search ")
                .removePrefix("find information about ")
                .removePrefix("look up ")
                .removePrefix("find ")
                .trim()

            searchWeb(query)
        }

        // Website navigation.
        cleaned.startsWith("go to ") ||
        cleaned.startsWith("take me to ") ||
        cleaned.startsWith("visit ") -> {
            val target = cleaned
                .removePrefix("go to ")
                .removePrefix("take me to ")
                .removePrefix("visit ")
                .trim()

            openWebsite(target)
        }

        else -> addMessage(
            "Lily",
            "I'm not sure what you want yet. Try saying it another way."
        )
    }
}



    private fun openApp(target: String) {
    val apps = packageManager.getInstalledApplications(
        PackageManager.GET_META_DATA
    )

    val searchName = target.trim().lowercase()

    val match = apps.firstOrNull { app ->
        val label = packageManager
            .getApplicationLabel(app)
            .toString()
            .lowercase()

        label == searchName
    } ?: apps.firstOrNull { app ->
        val label = packageManager
            .getApplicationLabel(app)
            .toString()
            .lowercase()

        label.contains(searchName)
    }

    if (match != null) {
        val launchIntent = packageManager
            .getLaunchIntentForPackage(match.packageName)

        if (launchIntent != null) {
            try {
                startActivity(launchIntent)
                addMessage(
                    "Lily",
                    "Opening ${packageManager.getApplicationLabel(match)}."
                )
            } catch (e: Exception) {
                addMessage("Lily", "I couldn't launch that app.")
            }
        } else {
            addMessage("Lily", "That app doesn't have a normal launch screen.")
        }
    } else {
        addMessage("Lily", "I couldn't find an app named $target.")
    }
    }

    private fun searchWeb(query: String) {
        if (query.isBlank()) {
            addMessage("Lily", "What should I search for?")
            return
        }

        val url = "https://www.google.com/search?q=${Uri.encode(query)}"

        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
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

    override fun onDestroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }
}
