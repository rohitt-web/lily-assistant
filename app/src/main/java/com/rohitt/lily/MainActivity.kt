
package com.rohitt.lily

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.graphics.Color
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.ViewGroup
import android.widget.*
import android.Manifest
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var chatLayout: LinearLayout
    private lateinit var input: EditText
    private lateinit var scrollView: ScrollView

    private var recognitionErrorShown = false

    private val microphoneRequest = 101
    private val contactsRequest = 303
    private var pendingDirectContactName: String? = null
    private var pendingDirectMessageText: String? = null
    private var awaitingDirectAppChoice = false
    private var awaitingDirectNumberChoice = false
    private var awaitingDirectMessageContent = false
    private var pendingDirectMessageContact: String? = null
    private var pendingDirectAppPackage: String? = null
    private var pendingDirectNumbers = mutableListOf<Pair<String, String>>()
   private var speechRecognizer: SpeechRecognizer? = null
private var awaitingAppChoice = false
private var awaitingShareDestination = false
private var awaitingMessageContent = false
private var pendingMessageApp: String? = null
private var pendingPhotoPackage: String? = null
private var pendingPhotoAppLabel: String? = null
private val photoPickerRequest = 202

private var recognitionResultReceived = false
private var restartingForReply = false
private var replyListenRetries = 0
private val maxReplyListenRetries = 2
private val mainHandler = Handler(Looper.getMainLooper()) 
private var textToSpeech: TextToSpeech? = null
private var ttsReady = false
private var voiceRepliesEnabled = true
private var speechOutputInProgress = false
private var detectedLanguageForCurrentUtterance: String? = null
private var replyLanguageTag = "en-IN"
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
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, event ->
                val sendByIme = actionId == EditorInfo.IME_ACTION_SEND ||
                    actionId == EditorInfo.IME_ACTION_DONE ||
                    actionId == EditorInfo.IME_ACTION_GO
                val sendByEnter = event?.let {
                    it.keyCode == android.view.KeyEvent.KEYCODE_ENTER &&
                        it.action == android.view.KeyEvent.ACTION_DOWN
                } == true
                if (sendByIme || sendByEnter) {
                    sendMessage()
                    true
                } else {
                    false
                }
            }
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

        val voiceButton = Button(this).apply {
            text = "Voice: On"
            setOnClickListener {
                voiceRepliesEnabled = !voiceRepliesEnabled
                text = if (voiceRepliesEnabled) "Voice: On" else "Voice: Off"
                if (!voiceRepliesEnabled) {
                    textToSpeech?.stop()
                    speechOutputInProgress = false
                    if (restartingForReply) scheduleReplyListening()
                }
            }
        }
        inputRow.addView(voiceButton)

        val sendButton = Button(this).apply {
            text = "Send"
            setOnClickListener { sendMessage() }
        }
        inputRow.addView(sendButton)

        root.addView(inputRow)
        setContentView(root)
        initializeTextToSpeech()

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

        } else if (requestCode == contactsRequest) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                val name = pendingDirectContactName
                val body = pendingDirectMessageText
                pendingDirectContactName = null
                pendingDirectMessageText = null
                if (!name.isNullOrBlank() && !body.isNullOrBlank()) openWhatsAppChatForContact(name, body)
            } else {
                pendingDirectContactName = null
                pendingDirectMessageText = null
                pendingDirectAppPackage = null
                addMessage("Lily", "Contacts permission is needed to find the recipient.")
            }
        }
    }

private fun startSpeechRecognition() {
    if (!SpeechRecognizer.isRecognitionAvailable(this)) {
        addMessage("Lily", "No speech recognition service is available on this device.")
        return
    }

    try {
        speechRecognizer?.destroy()

        // Use Android's configured recognition service. This can use an
        // installed online or offline engine when on-device Hindi is missing.
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)

        recognitionResultReceived = false
recognitionErrorShown = false

        speechRecognizer?.setRecognitionListener(
            object : RecognitionListener {

                override fun onReadyForSpeech(params: Bundle?) {
                    addMessage("Lily", "I'm listening...")
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

override fun onError(error: Int) {
    if (recognitionResultReceived || recognitionErrorShown) return

    recognitionErrorShown = true

    if (restartingForReply &&
        (error == SpeechRecognizer.ERROR_NO_MATCH ||
         error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
    ) {
        scheduleReplyListening()
        return
    }

    if (error == SpeechRecognizer.ERROR_NO_MATCH ||
        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
    ) {
        return
    }

    if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
        if (restartingForReply) {
            scheduleReplyListening()
        } else {
            addMessage("Lily", "The speech service is still busy. Wait a moment, then tap the microphone again.")
        }
    } else {
        addMessage("Lily", "Speech recognition error (code $error). Try again.")
    }
}

                override fun onResults(results: Bundle?) {
                    recognitionResultReceived = true
                    replyListenRetries = 0

                    val spokenText = results
                        ?.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION
                        )
                        ?.firstOrNull()

                    if (!spokenText.isNullOrBlank()) {
                        val detected = detectedLanguageForCurrentUtterance
                        replyLanguageTag = if (!detected.isNullOrBlank()) normalizeSpeechLanguage(detected)
                            else inferSpeechLanguage(spokenText)
                        input.setText(spokenText)
                        sendMessage()

                        if (awaitingAppChoice || awaitingShareDestination || awaitingMessageContent || awaitingDirectAppChoice || awaitingDirectNumberChoice || awaitingDirectMessageContent) {
                            scheduleReplyListening()
                        } else {
                            restartingForReply = false
                        }
                    } else {
                        addMessage("Lily", "I didn't catch that.")
                    }
                }

                override fun onLanguageDetection(results: Bundle) {
                    if (Build.VERSION.SDK_INT >= 34) {
                        val detected = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                        if (!detected.isNullOrBlank()) {
                            detectedLanguageForCurrentUtterance = detected
                            replyLanguageTag = normalizeSpeechLanguage(detected)
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            }
        )

        detectedLanguageForCurrentUtterance = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)

            if (Build.VERSION.SDK_INT >= 34) {
                putExtra(
                    RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                    RecognizerIntent.LANGUAGE_SWITCH_BALANCED
                )

                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                    arrayListOf("en-IN", "hi-IN", "ja-JP")
                )
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    arrayListOf("en-IN", "hi-IN", "ja-JP")
                )
            }
        }

        speechRecognizer?.startListening(intent)

    } catch (e: Exception) {
        addMessage("Lily", "I couldn't start speech recognition.")
    }
}
    private fun scheduleReplyListening() {
    if (speechOutputInProgress) {
        restartingForReply = true
        return
    }
    if (!awaitingAppChoice && !awaitingShareDestination && !awaitingMessageContent && !awaitingDirectAppChoice && !awaitingDirectNumberChoice && !awaitingDirectMessageContent) {
        restartingForReply = false
        replyListenRetries = 0
        return
    }

    if (replyListenRetries >= maxReplyListenRetries) {
        restartingForReply = false
        replyListenRetries = 0
        addMessage("Lily", "I couldn't hear your choice. You can type it instead.")
        return
    }

    replyListenRetries++
    restartingForReply = true

    mainHandler.postDelayed({
        if (!isFinishing && !isDestroyed &&
            (awaitingAppChoice || awaitingShareDestination || awaitingMessageContent || awaitingDirectAppChoice || awaitingDirectNumberChoice || awaitingDirectMessageContent)
        ) {
            startSpeechRecognition()
        } else {
            restartingForReply = false
            replyListenRetries = 0
        }
    }, 1400)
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
        if (sender == "Lily" && message != "I'm listening...") speakReply(message)
    }

    private fun initializeTextToSpeech() {
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                textToSpeech?.language = Locale("en", "IN")
                textToSpeech?.setSpeechRate(1.0f)
                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        runOnUiThread { speechOutputInProgress = true }
                    }
                    override fun onDone(utteranceId: String?) {
                        runOnUiThread {
                            if (textToSpeech?.isSpeaking != true) {
                                speechOutputInProgress = false
                                if (restartingForReply) scheduleReplyListening()
                            }
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        runOnUiThread {
                            speechOutputInProgress = false
                            if (restartingForReply) scheduleReplyListening()
                        }
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        onError(utteranceId)
                    }
                })
            }
        }
    }

    private fun normalizeSpeechLanguage(languageTag: String): String {
        return when (languageTag.substringBefore("-").lowercase(Locale.ROOT)) {
            "hi" -> "hi-IN"
            "ja" -> "ja-JP"
            else -> "en-IN"
        }
    }

    private fun inferSpeechLanguage(text: String): String {
        return when {
            Regex("[\\u0900-\\u097F]").containsMatchIn(text) -> "hi-IN"
            Regex("[\\u3040-\\u30FF]").containsMatchIn(text) -> "ja-JP"
            else -> "en-IN"
        }
    }

    private fun speakReply(message: String) {
        if (!voiceRepliesEnabled || !ttsReady || message.isBlank()) return
        val locale = when (replyLanguageTag) {
            "hi-IN" -> Locale("hi", "IN")
            "ja-JP" -> Locale.JAPAN
            else -> Locale("en", "IN")
        }
        val available = textToSpeech?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_NOT_SUPPORTED
        if (available < TextToSpeech.LANG_AVAILABLE) {
            speechOutputInProgress = false
            if (restartingForReply) scheduleReplyListening()
            return
        }
        textToSpeech?.language = locale
        speechOutputInProgress = true
        val utteranceId = "lily-" + System.currentTimeMillis()
        textToSpeech?.speak(message, TextToSpeech.QUEUE_ADD, Bundle(), utteranceId)
    }

    

private fun sendMessage() {
    val message = input.text.toString().trim()
    if (message.isEmpty()) return

    addMessage("You", message)
    input.text.clear()

    var cleaned = message.lowercase()
        .replace(Regex("[?.!,]+$"), "")
        .trim()

    // Remove common conversational wrappers so requests do not need
    // to begin with an exact command phrase.
    val wrappers = listOf(
        "hey lily ", "lily ", "please ", "can you ", "could you ",
        "would you ", "will you ", "i want you to ", "i need you to ",
        "i want to ", "i need to ", "please "
    )
    var removedWrapper = true
    while (removedWrapper) {
        removedWrapper = false
        for (wrapper in wrappers) {
            if (cleaned.startsWith(wrapper)) {
                cleaned = cleaned.removePrefix(wrapper).trim()
                removedWrapper = true
                break
            }
        }
    }

    // Treat photo, picture, tasveer and tasvir as the same concept.
    // Keep the action words (take, share, send, view) to distinguish intent.
    cleaned = cleaned
        .replace("तस्वीर", "photo")
        .replace("तस्वीरें", "photo")
        .replace("फोटो", "photo")
        .replace(Regex("(?i)\\b(photo|picture|tasveer|tasvir)\\b"), "photo")
        .replace(Regex("\\s+"), " ")
        .trim()

    // Convert common Hindi and Hinglish commands.
    val hindiCommands = listOf(
        "मुझे किसी को मैसेज करना है" to "i want to message someone",
        "किसी को मैसेज भेजना है" to "i want to message someone",
        "मुझे किसी से बात करनी है" to "i want to message someone",
        "मुझे फोटो शेयर करनी है" to "i want to share a photo",
        "मुझे तस्वीर भेजनी है" to "i want to send a photo",
        "यूट्यूब खोलो" to "open youtube",
        "इंस्टाग्राम खोलो" to "open instagram",
        "व्हाट्सएप खोलो" to "open whatsapp",
        "मुझे यूट्यूब देखना है" to "i want to watch youtube",
        "फोटो शेयर करो" to "i want to share a photo",
        "मैसेज करना है" to "i want to message someone",
        "कैमरा खोलो" to "open camera",
        "कैमरा चालू करो" to "open camera",
        "मुझे फोटो खींचनी है" to "take a picture",
        "फोटो लेना है" to "take a picture",
        "तस्वीर लेनी है" to "take a picture",
        "टेलीग्राम खोलो" to "open telegram"
    )

    val hinglishCommands = listOf(
        "mujhe kisi ko message karna hai" to "i want to message someone",
        "kisi ko message bhejna hai" to "i want to message someone",
        "mujhe kisi se baat karni hai" to "i want to message someone",
        "mujhe photo share karni hai" to "i want to share a photo",
        "photo share karni hai" to "i want to share a photo",
        "mujhe tasveer bhejni hai" to "i want to send a photo",
        "youtube kholo" to "open youtube",
        "instagram kholo" to "open instagram",
        "whatsapp kholo" to "open whatsapp",
        "mujhe youtube dekhna hai" to "i want to watch youtube",
        "camera kholo" to "open camera",
        "camera khol do" to "open camera",
        "camera chalu karo" to "open camera",
        "camera chalukaro" to "open camera",
        "photo lena hai" to "take a picture",
        "mujhe photo leni hai" to "take a picture",
        "mujhe photo khinchni hai" to "take a picture",
        "mujhe photo kheenchni hai" to "take a picture",
        "photo khinchni hai" to "take a picture",
        "photo kheenchni hai" to "take a picture",
        "mujhe tasveer khinchni hai" to "take a picture",
        "mujhe tasveer kheenchni hai" to "take a picture",
        "mujhe tasvir khinchni hai" to "take a picture",
        "mujhe tasvir kheenchni hai" to "take a picture",
        "tasvir khinchni hai" to "take a picture",
        "tasvir kheenchni hai" to "take a picture",
        "mujhe tasveer dekhni hai" to "open gallery",
        "mujhe tasvir dekhni hai" to "open gallery",
        "tasvir dekhni hai" to "open gallery",
        "tasveer leni hai" to "take a picture",
        "camera color" to "open camera",
        "telegram kholo" to "open telegram",
        "telegram khol do" to "open telegram",
        "telegram holo" to "open telegram"
    )

    hindiCommands.firstOrNull { cleaned.contains(it.first) }?.let {
        cleaned = it.second
    }

    hinglishCommands.firstOrNull { cleaned.contains(it.first) }?.let {
        cleaned = it.second
    }

    // Normalise app names spoken in Hindi.
    val appAliases = mapOf(
        "इंस्टाग्राम" to "instagram",
        "व्हाट्सएप" to "whatsapp",
        "व्हाट्सऐप" to "whatsapp",
        "यूट्यूब" to "youtube",
        "फायरफॉक्स" to "firefox",
        "क्रोम" to "chrome",
        "गैलरी" to "gallery",
        "कैमरा" to "camera",
        "सेटिंग्स" to "settings"
    )

    appAliases.forEach { (alias, name) ->
        cleaned = cleaned.replace(alias, name)
    }


    // Capture the actual message content for a named contact.
    if (awaitingDirectMessageContent) {
        if (cleaned in listOf("cancel", "never mind", "nevermind", "रद्द करो")) {
            awaitingDirectMessageContent = false
            pendingDirectMessageContact = null
            restartingForReply = false
            addMessage("Lily", "Message cancelled.")
            return
        }

        val contactName = pendingDirectMessageContact
        val messageBody = message.replace(
            Regex("(?i)^(?:please\\s+)?(?:say|tell)\\s+(?:her|him|them)\\s+to\\s+", RegexOption.IGNORE_CASE),
            ""
        ).replace(
            Regex("(?i)^(?:please\\s+)?(?:say|tell)\\s+(?:that\\s+)?", RegexOption.IGNORE_CASE),
            ""
        ).trim()

        awaitingDirectMessageContent = false
        pendingDirectMessageContact = null
        restartingForReply = false
        if (contactName.isNullOrBlank() || messageBody.isBlank()) {
            addMessage("Lily", "I couldn't understand the message. Please repeat it.")
        } else {
            requestWhatsAppContactMessage(contactName, messageBody)
        }
        return
    }


    val directMessageRequest = Regex("""(?i)^(?:(?:hey lily|please|can you|could you)\s+)*(?:message|text|send a message to|ask)\s+(.+?)(?:\s+(?:on|using|through|via)\s+(.+))?$""").find(message)
    if (directMessageRequest != null) {
        val contactName = directMessageRequest.groupValues[1].trim()
        if (contactName.isNotBlank() && !contactName.equals("someone", true) &&
            !contactName.equals("somebody", true)) {
            pendingDirectMessageContact = contactName
            awaitingDirectMessageContent = true
            restartingForReply = false
            addMessage("Lily", "What should I say to $contactName?")
            return
        }
    }

    val directTellMatch = Regex("""(?i)^(?:(?:hey lily|please|can you|could you)\s+)*(?:tell|say)\s+(.+?)(?:\s+on\s+whatsapp)?\s+to\s+(.+)$""").find(message)
    if (directTellMatch != null) {
        val contactName = directTellMatch.groupValues[1].trim()
        val messageText = directTellMatch.groupValues[2].trim()
        if (contactName.isNotBlank() && messageText.isNotBlank()) {
            requestWhatsAppContactMessage(contactName, messageText)
            return
        }
    }

    // Choose the messaging app before resolving the recipient's phone number.
    if (awaitingDirectAppChoice) {
        if (cleaned in listOf("cancel", "never mind", "nevermind", "रद्द करो")) {
            awaitingDirectAppChoice = false
            pendingDirectContactName = null
            pendingDirectMessageText = null
            restartingForReply = false
            addMessage("Lily", "Message cancelled.")
            return
        }

        // Resolve the spoken app name against installed app labels.
        // For example, "WhatsApp" should match "WhatsApp Business" when
        // that is the only installed WhatsApp variant.
        val installedWhatsAppApps = listOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business"
        ).filter { packageManager.getLaunchIntentForPackage(it.first) != null }

        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
        val smsAvailable = packageManager.resolveActivity(smsIntent, PackageManager.MATCH_DEFAULT_ONLY) != null
        val whatsappChoice = cleaned in listOf("whatsapp", "whatsaapp", "watsapp", "what's app", "normal whatsapp", "personal whatsapp")
        val whatsappBusinessChoice = cleaned in listOf("whatsapp business", "whatsaapp business", "watsapp business", "business whatsapp", "business")
        val smsChoice = cleaned in listOf("message", "messages", "sms", "sms app", "text", "texting", "text message", "text messages", "default messages", "messaging")
        if (cleaned in listOf("chat", "msg", "message app", "messaging app")) {
            val choices = buildList {
                if (smsAvailable) add("Messages (SMS)")
                installedWhatsAppApps.forEach { add(it.second) }
            }.joinToString(" or ")
            addMessage("Lily", "Which app do you mean: $choices? Say Messages, SMS, WhatsApp, or WhatsApp Business.")
            return
        }

        val selectedPackage = when {
            smsChoice && smsAvailable -> "sms"
            whatsappBusinessChoice && packageManager.getLaunchIntentForPackage("com.whatsapp.w4b") != null -> "com.whatsapp.w4b"
            whatsappChoice && packageManager.getLaunchIntentForPackage("com.whatsapp") != null -> "com.whatsapp"
            whatsappChoice && packageManager.getLaunchIntentForPackage("com.whatsapp.w4b") != null -> "com.whatsapp.w4b"
            else -> null
        }
        if (selectedPackage == null ||
            (selectedPackage != "sms" && packageManager.getLaunchIntentForPackage(selectedPackage) == null)
        ) {
            val installedChoices = buildList {
                if (smsAvailable) add("Messages (SMS)")
                installedWhatsAppApps.forEach { add(it.second) }
            }.joinToString(" or ")
            addMessage("Lily", "I couldn't match that to an available messaging app. Choose $installedChoices, or say cancel.")
            return
        }

        awaitingDirectAppChoice = false
        pendingDirectAppPackage = selectedPackage
        restartingForReply = false
        val name = pendingDirectContactName
        val body = pendingDirectMessageText
        if (!name.isNullOrBlank() && !body.isNullOrBlank()) {
            if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), contactsRequest)
            } else {
                openWhatsAppChatForContact(name, body)
            }
        } else {
            addMessage("Lily", "I lost the contact details. Please repeat the message command.")
        }
        return
    }

    // Choose the intended phone number when a contact has more than one.
    if (awaitingDirectNumberChoice) {
        if (cleaned in listOf("cancel", "never mind", "nevermind", "रद्द करो")) {
            awaitingDirectNumberChoice = false
            pendingDirectNumbers.clear()
            pendingDirectAppPackage = null
            pendingDirectContactName = null
            pendingDirectMessageText = null
            restartingForReply = false
            addMessage("Lily", "Message cancelled.")
            return
        }

        val selected = cleaned.toIntOrNull()?.let { index ->
            pendingDirectNumbers.getOrNull(index - 1)
        } ?: pendingDirectNumbers.firstOrNull { it.second.filter { ch -> ch.isDigit() }.takeLast(4) == cleaned.filter { ch -> ch.isDigit() } }
        if (selected == null) {
            addMessage("Lily", "Reply with the number of the option you want, or its last four digits.")
            return
        }
        awaitingDirectNumberChoice = false
        pendingDirectNumbers.clear()
        val body = pendingDirectMessageText
        val pkg = pendingDirectAppPackage
        if (body.isNullOrBlank() || pkg.isNullOrBlank()) {
            addMessage("Lily", "I lost the message details. Please repeat the command.")
            return
        }
        openSelectedWhatsAppNumber(selected.first, selected.second, body, pkg)
        return
    }

    // Handle pending photo destination.
    if (awaitingShareDestination) {
        if (cleaned in listOf("cancel", "never mind", "nevermind", "रद्द करो")) {
            awaitingShareDestination = false
            addMessage("Lily", "Alright, cancelled.")
            return
        }

        val destination = cleaned
            .removePrefix("to ")
            .removePrefix("on ")
            .removePrefix("through ")
            .removePrefix("using ")
            .trim()

        val destinationApp = findInstalledApp(destination)
        if (destinationApp != null) {
            awaitingShareDestination = false
            restartingForReply = false
            launchPhotoPicker(destinationApp.packageName)
        } else {
            addMessage("Lily", "I couldn't find that app. Please choose an installed app or say cancel.")
        }
        return
    }

    // Handle the message text after the user has selected an app.
    if (awaitingMessageContent) {
        if (cleaned in listOf("cancel", "never mind", "nevermind", "रद्द करो")) {
            awaitingMessageContent = false
            pendingMessageApp = null
            restartingForReply = false
            addMessage("Lily", "Message cancelled.")
            return
        }

        val destinationApp = pendingMessageApp
        if (destinationApp.isNullOrBlank()) {
            awaitingMessageContent = false
            addMessage("Lily", "I lost the selected app. Start the message command again.")
            return
        }

        if (shareTextToApp(destinationApp, message)) {
            awaitingMessageContent = false
            pendingMessageApp = null
            restartingForReply = false
        } else {
            addMessage("Lily", "I couldn't open the message composer in $destinationApp. Try another messaging app.")
        }
        return
    }

    // Handle pending app choice.
    if (awaitingAppChoice) {
        if (cleaned in listOf("cancel", "never mind", "nevermind", "रद्द करो")) {
            awaitingAppChoice = false
            restartingForReply = false
            addMessage("Lily", "Alright, cancelled.")
            return
        }

        val appName = cleaned
            .removePrefix("from ")
            .removePrefix("on ")
            .removePrefix("using ")
            .removePrefix("through ")
            .trim()

        if (findInstalledApp(appName) != null) {
            awaitingAppChoice = false
            startMessageComposition(appName)
        } else {
            addMessage("Lily", "I couldn't find that app. Which app would you like to use?")
        }
        return
    }

    // Intent signals use combinations of action + object, rather than
    // requiring one exact sentence. Keep the categories distinct to avoid
    // treating a photo share as a text message or a camera request.
    val wantsCamera = containsAny(cleaned, listOf(
        "take a picture", "take picture", "take a photo", "take photo",
        "capture a photo", "capture photo", "capture picture", "open camera",
        "camera on", "camera kholo", "camera khol", "camera chalu",
        "photo lena", "photo leni", "photo khinch", "photo kheench",
        "फोटो लेना", "फोटो खींच", "कैमरा खोल", "कैमरा चालू"
    ))
    val wantsPhotoShare = containsAny(cleaned, listOf(
        "share", "send", "forward", "upload", "bhej", "bhejna", "bhejo",
        "bhej do", "share kar", "send kar", "forward kar",
        "भेज", "भेजनी", "भेजना", "भेजो", "भेज दो", "शेयर", "शेयर करनी", "शेयर करो", "फॉरवर्ड", "फॉरवर्ड करो", "अपलोड", "अपलोड करो"
    )) && containsAny(cleaned, listOf(
        "photo", "picture", "image", "pic"
    ))
    val wantsMessage = cleaned in listOf("message", "messages") || (
        containsAny(cleaned, listOf(
            "message", "text", "chat", "talk", "msg", "मैसेज", "संदेश"
        )) && containsAny(cleaned, listOf(
            "someone", "somebody", "friend", "person", "kisi ko",
            "kisi se", "किसी को", "किसी से", "message", "text", "chat",
            "मैसेज", "संदेश"
        ))
    ) || containsAny(cleaned, listOf(
        "kisi ko message", "kisi ko msg", "kisi se baat",
        "message bhejna", "msg bhejna", "मैसेज भेज", "संदेश भेज",
        "किसी को मैसेज", "किसी से बात"
    ))

    when {
        // Taking a picture means opening the camera, not sharing an existing photo.
        wantsCamera -> {
            openApp("camera")
        }

        // Photo sharing.
        wantsPhotoShare -> {

            awaitingShareDestination = true
            addMessage(
                "Lily",
                "Where would you like to share it? Instagram, WhatsApp, or another app?"
            )
        }

        // Messaging.
        wantsMessage || cleaned.contains("send a message") -> {

            val requestedApp = Regex(
                "\\b(?:from|on|using|through)\\s+(.+)$"
            ).find(cleaned)?.groupValues?.get(1)

            if (!requestedApp.isNullOrBlank()) {
                val appName = requestedApp.trim()
                if (findInstalledApp(appName) != null) {
                    startMessageComposition(appName)
                } else {
                    addMessage("Lily", "I couldn't find $appName. Which messaging app should I use?")
                    awaitingAppChoice = true
                }
            } else {
                awaitingAppChoice = true
                addMessage(
                    "Lily",
                    "Which app would you like to use? You can say WhatsApp, WhatsApp Business, or another app."
                )
            }
        }

        // Video requests.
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

        // Explicit app launching.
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

        // Web searches.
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


private fun containsAny(text: String, terms: List<String>): Boolean {
    return terms.any { term ->
        Regex("(^|\\s)" + Regex.escape(term) + "($|\\s)").containsMatchIn(text)
    }
}

private fun launchPhotoPicker(packageName: String) {
    val app = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        .firstOrNull { it.packageName == packageName } ?: run {
        addMessage("Lily", "That app is no longer available.")
        return
    }
    pendingPhotoPackage = app.packageName
    pendingPhotoAppLabel = packageManager.getApplicationLabel(app).toString()

    val pickerIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
        type = "image/*"
        addCategory(Intent.CATEGORY_OPENABLE)
    }

    try {
        startActivityForResult(
            Intent.createChooser(pickerIntent, "Choose a photo"),
            photoPickerRequest
        )
    } catch (e: Exception) {
        pendingPhotoPackage = null
        pendingPhotoAppLabel = null
        addMessage("Lily", "I couldn't open the photo picker.")
    }
}

override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)

    if (requestCode != photoPickerRequest) return

    val photoUri = if (resultCode == Activity.RESULT_OK) data?.data else null
    val targetPackage = pendingPhotoPackage
    val targetLabel = pendingPhotoAppLabel
    pendingPhotoPackage = null
    pendingPhotoAppLabel = null

    if (photoUri == null || targetPackage.isNullOrBlank()) {
        addMessage("Lily", "Photo selection cancelled.")
        return
    }

    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/*"
        putExtra(Intent.EXTRA_STREAM, photoUri)
        clipData = android.content.ClipData.newUri(contentResolver, "Selected photo", photoUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        setPackage(targetPackage)
    }

    try {
        if (shareIntent.resolveActivity(packageManager) == null) {
            addMessage("Lily", "$targetLabel cannot receive a photo through Android sharing.")
            return
        }
        startActivity(shareIntent)
        addMessage("Lily", "Photo opened in $targetLabel. Review it, choose the recipient, and tap Send there.")
    } catch (e: Exception) {
        addMessage("Lily", "I couldn't share that photo with $targetLabel.")
    }
}


private fun requestWhatsAppContactMessage(contactName: String, messageText: String) {
    pendingDirectContactName = contactName
    pendingDirectMessageText = messageText
    val availableApps = listOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business"
    ).filter { packageManager.getLaunchIntentForPackage(it.first) != null }
    val smsAvailable = packageManager.resolveActivity(
        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
        PackageManager.MATCH_DEFAULT_ONLY
    ) != null

    if (availableApps.isEmpty() && !smsAvailable) {
        pendingDirectContactName = null
        pendingDirectMessageText = null
        addMessage("Lily", "I couldn't find an installed SMS or WhatsApp messaging app.")
        return
    }

    awaitingDirectAppChoice = true
    restartingForReply = false
    val choices = buildList {
        if (smsAvailable) add("Messages (SMS)")
        availableApps.forEach { add(it.second) }
    }.joinToString(" or ")
    addMessage("Lily", "Which app should I use to message $contactName: $choices? Say Messages for your phone's SMS app.")
}

private fun openWhatsAppChatForContact(contactName: String, messageText: String) {
    data class ContactNumber(val name: String, val number: String, val isDefault: Boolean)
    val found = mutableListOf<ContactNumber>()
    val fields = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY
    )
    try {
        contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, fields, null, null, null)?.use { c ->
            val ni = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val pi = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val di = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY)
            while (c.moveToNext()) {
                val n = c.getString(ni) ?: continue
                val p = c.getString(pi) ?: continue
                val normalizedName = n.lowercase().filter { it.isLetterOrDigit() }
                val normalizedQuery = contactName.lowercase().filter { it.isLetterOrDigit() }
                val nameTokens = n.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
                    .map { token -> token.filter { it.isLetterOrDigit() } }
                    .filter { it.isNotBlank() }
                val fuzzyNameMatch = normalizedQuery.length >= 5 &&
                    nameTokens.any { token -> editDistanceAtMostOne(token, normalizedQuery) }
                if (n.equals(contactName, true) || n.contains(contactName, true) ||
                    normalizedName == normalizedQuery || normalizedName.contains(normalizedQuery) ||
                    fuzzyNameMatch) {
                    val clean = p.filter { it.isDigit() || it == '+' }
                    if (clean.isNotBlank()) {
                        val isDefault = di >= 0 && c.getInt(di) == 1
                        val existingIndex = found.indexOfFirst { it.number == clean }
                        if (existingIndex < 0) {
                            found.add(ContactNumber(n, clean, isDefault))
                        } else if (isDefault && !found[existingIndex].isDefault) {
                            found[existingIndex] = ContactNumber(n, clean, true)
                        }
                    }
                }
            }
        }
    } catch (e: Exception) {
        addMessage("Lily", "I couldn't read your contacts. Check Lily's Contacts permission.")
        return
    }
    if (found.isEmpty()) {
        addMessage("Lily", "I couldn't find '$contactName' in your contacts.")
        return
    }

    // Android marks the preferred phone row with IS_SUPER_PRIMARY.
    // Use it only when exactly one distinct matching number is marked default.
    val defaults = found.filter { it.isDefault }
    val selectedNumber = if (defaults.size == 1) defaults.first() else null
    if (selectedNumber != null) {
        openSelectedWhatsAppNumber(
            selectedNumber.name,
            selectedNumber.number,
            messageText,
            pendingDirectAppPackage.orEmpty()
        )
        return
    }

    if (found.size > 1) {
        pendingDirectNumbers = found.map { it.name to it.number }.toMutableList()
        awaitingDirectNumberChoice = true
        restartingForReply = false
        val options = found.mapIndexed { index, entry ->
            val lastFour = entry.number.filter { it.isDigit() }.takeLast(4)
            "${index + 1}: ${entry.name} (ending in $lastFour)"
        }.joinToString("\n")
        addMessage("Lily", "I couldn't identify one unique default number for '$contactName'. Which number should I use?\n$options\nReply with an option number or the last four digits.")
        return
    }
    openSelectedWhatsAppNumber(found.first().name, found.first().number, messageText, pendingDirectAppPackage.orEmpty())
}

private fun editDistanceAtMostOne(first: String, second: String): Boolean {
    if (kotlin.math.abs(first.length - second.length) > 1) return false
    var i = 0
    var j = 0
    var differences = 0
    while (i < first.length && j < second.length) {
        if (first[i] == second[j]) {
            i++
            j++
        } else {
            differences++
            if (differences > 1) return false
            if (first.length > second.length) i++
            else if (second.length > first.length) j++
            else {
                i++
                j++
            }
        }
    }
    if (i < first.length || j < second.length) differences++
    return differences <= 1
}

private fun openSelectedWhatsAppNumber(contactLabel: String, rawNumber: String, messageText: String, pkg: String) {
    if (pkg == "sms") {
        val phone = rawNumber.trim().filter { it.isDigit() || it == '+' }
        if (phone.count { it.isDigit() } < 5) {
            addMessage("Lily", "That contact's phone number doesn't look valid for SMS.")
            return
        }
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phone, null)).apply {
            putExtra("sms_body", messageText)
        }
        try {
            if (smsIntent.resolveActivity(packageManager) == null) {
                addMessage("Lily", "I couldn't find an SMS app to open this message.")
                return
            }
            startActivity(smsIntent)
            addMessage("Lily", "Opened a text message to $contactLabel with your message ready. Review it and tap Send.")
            pendingDirectContactName = null
            pendingDirectMessageText = null
            pendingDirectAppPackage = null
        } catch (e: Exception) {
            addMessage("Lily", "I couldn't open the SMS composer.")
        }
        return
    }

    var phone = rawNumber.filter { it.isDigit() }
    if (phone.length == 10) phone = "91$phone"
    if (phone.length < 10) {
        addMessage("Lily", "That contact's number doesn't look valid for WhatsApp.")
        return
    }
    if (packageManager.getLaunchIntentForPackage(pkg) == null) {
        addMessage("Lily", "The selected messaging app is no longer installed.")
        return
    }
    val link = Uri.parse("https://wa.me/$phone?text=${Uri.encode(messageText)}")
    try {
        startActivity(Intent(Intent.ACTION_VIEW, link).setPackage(pkg))
        val appLabel = if (pkg == "com.whatsapp.w4b") "WhatsApp Business" else "WhatsApp"
        addMessage("Lily", "Opened $contactLabel in $appLabel with your message ready. Review it and tap Send.")
        pendingDirectContactName = null
        pendingDirectMessageText = null
        pendingDirectAppPackage = null
    } catch (e: Exception) {
        addMessage("Lily", "I couldn't open that chat in the selected app.")
    }
}

private fun startMessageComposition(appName: String) {
    pendingMessageApp = appName
    awaitingMessageContent = true
    restartingForReply = false
    addMessage("Lily", "What should the message say? You can type it or tell me. Say cancel to stop.")
}

private fun findInstalledApp(target: String): android.content.pm.ApplicationInfo? {
    if (target.isBlank()) return null
    val apps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
    val searchName = target.trim().lowercase()
    return apps.firstOrNull {
        packageManager.getApplicationLabel(it).toString().lowercase() == searchName
    } ?: apps.firstOrNull {
        packageManager.getApplicationLabel(it).toString().lowercase().contains(searchName)
    }
}

private fun shareTextToApp(target: String, text: String): Boolean {
    if (text.isBlank()) {
        addMessage("Lily", "The message is empty. Tell me what to send, or say cancel.")
        return false
    }

    val app = findInstalledApp(target) ?: return false
    val label = packageManager.getApplicationLabel(app).toString()
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        setPackage(app.packageName)
    }

    return try {
        if (intent.resolveActivity(packageManager) == null) return false
        startActivity(intent)
        addMessage("Lily", "Opening $label with your message. Choose the recipient and press Send in that app.")
        true
    } catch (e: Exception) {
        addMessage("Lily", "I couldn't open $label's message composer.")
        false
    }
}

private fun openApp(target: String): Boolean {
    if (target.isBlank()) return false

    val apps = packageManager.getInstalledApplications(
        PackageManager.GET_META_DATA
    )

    val searchName = target.trim().lowercase()

    val match = apps.firstOrNull { app ->
        packageManager.getApplicationLabel(app)
            .toString().lowercase() == searchName
    } ?: apps.firstOrNull { app ->
        packageManager.getApplicationLabel(app)
            .toString().lowercase().contains(searchName)
    }

    if (match == null) return false

    val launchIntent =
        packageManager.getLaunchIntentForPackage(match.packageName)
            ?: return false

    return try {
        startActivity(launchIntent)

        addMessage(
            "Lily",
            "Opening ${packageManager.getApplicationLabel(match)}."
        )

        true
    } catch (e: Exception) {
        addMessage("Lily", "I couldn't launch that app.")
        false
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
        mainHandler.removeCallbacksAndMessages(null)
restartingForReply = false
        awaitingMessageContent = false
        pendingMessageApp = null
        awaitingDirectMessageContent = false
        pendingDirectMessageContact = null
        pendingPhotoPackage = null
        pendingPhotoAppLabel = null
        speechRecognizer?.destroy()
        speechRecognizer = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        super.onDestroy()
    }
}
