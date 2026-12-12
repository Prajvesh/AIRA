package com.aira.assistant.automation

enum class AppTarget(val label: String, val packages: List<String>) {
    WhatsApp("WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b")),
    YouTube("YouTube", listOf("com.google.android.youtube")),
    Instagram("Instagram", listOf("com.instagram.android"))
}

enum class MediaAction { Play, Pause, Next, Previous }

sealed interface Command {
    data class OpenApp(val app: AppTarget) : Command
    data object OpenSettings : Command
    data object OpenCamera : Command
    data object OpenPhone : Command
    data class Flashlight(val on: Boolean) : Command
    data object DateTime : Command
    data class Timer(val seconds: Int, val message: String) : Command
    data class Alarm(val hour: Int, val minute: Int, val message: String) : Command
    data class Navigate(val place: String) : Command
    data class Call(val target: String) : Command
    data class WhatsAppMessage(val target: String, val body: String?) : Command
    data class Media(val action: MediaAction) : Command
    data class Remember(val text: String) : Command

    /** Sensitive actions must be confirmed by the user before they run. */
    val needsConfirmation: Boolean
        get() = this is Call || this is WhatsAppMessage
}
