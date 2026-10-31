private fun sendMessage() {
    val message = input.text.toString().trim()
    if (message.isEmpty()) return

    addMessage(message, true)
    input.text.clear()

    val command = message.lowercase()

    when {
        command.startsWith("open ") -> {
            val target = message.substringAfter("open ").trim()
            openAppOrWebsite(target)
        }

        command.startsWith("search for ") -> {
            val query = message.substringAfter("search for ").trim()
            searchInFirefox(query)
        }

        else -> {
            addMessage(
                "I don't know how to do that yet. I'm still learning phone commands.",
                false
            )
        }
    }
}

private fun openAppOrWebsite(target: String) {
    val app = target.lowercase()

    val packages = mapOf(
        "youtube" to "com.google.android.youtube",
        "firefox" to "org.mozilla.firefox",
        "chrome" to "com.android.chrome",
        "settings" to "com.android.settings",
        "camera" to "com.sec.android.app.camera",
        "gallery" to "com.sec.android.gallery3d"
    )

    val packageName = packages[app]

    try {
        if (packageName != null) {
            val launchIntent =
                packageManager.getLaunchIntentForPackage(packageName)

            if (launchIntent != null) {
                startActivity(launchIntent)
                addMessage("Opening $target.", false)
            } else {
                addMessage("$target isn't installed or can't be opened.", false)
            }
        } else {
            val url = if (
                target.startsWith("http://") ||
                target.startsWith("https://")
            ) target else "https://$target"

            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            intent.setPackage("org.mozilla.firefox")
            startActivity(intent)
            addMessage("Opening $target in Firefox.", false)
        }
    } catch (e: Exception) {
        addMessage("I couldn't open $target.", false)
    }
}

private fun searchInFirefox(query: String) {
    try {
        val url = "https://www.google.com/search?q=" +
            Uri.encode(query)

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.setPackage("org.mozilla.firefox")
        startActivity(intent)

        addMessage("Searching for $query in Firefox.", false)
    } catch (e: Exception) {
        addMessage("I couldn't start Firefox.", false)
    }
}
