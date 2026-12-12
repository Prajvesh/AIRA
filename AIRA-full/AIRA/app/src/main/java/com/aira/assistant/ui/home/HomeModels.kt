package com.aira.assistant.ui.home

import com.aira.assistant.automation.Command

enum class AssistantState(val label: String) {
    Idle("READY"),
    Listening("LISTENING…"),
    Thinking("THINKING…"),
    Speaking("SPEAKING…")
}

/** Languages AIRA supports. [tag] is the BCP-47 tag for speech recognition and text-to-speech. */
enum class AiraLanguage(val label: String, val tag: String) {
    English("English", "en-IN"),
    Telugu("తెలుగు", "te-IN"),
    Hindi("हिन्दी", "hi-IN")
}

data class ChatMessage(
    val id: Long,
    val text: String,
    val fromUser: Boolean
)

enum class NoticeAction { None, AppSettings, TtsSettings }

data class Notice(val text: String, val action: NoticeAction = NoticeAction.None)

/** A sensitive action waiting for the user's Yes/No. */
data class Confirmation(val prompt: String, val command: Command)

sealed interface UiEvent {
    data class RequestPermission(val permission: String) : UiEvent
}

const val GREETING = "Hello, I'm AIRA. Tap the mic and speak, or type a command."

data class HomeUiState(
    val state: AssistantState = AssistantState.Idle,
    val language: AiraLanguage = AiraLanguage.English,
    /** Live text while the user is still speaking. */
    val partial: String = "",
    val notice: Notice? = null,
    val confirm: Confirmation? = null,
    val messages: List<ChatMessage> = listOf(ChatMessage(0, GREETING, false))
)
