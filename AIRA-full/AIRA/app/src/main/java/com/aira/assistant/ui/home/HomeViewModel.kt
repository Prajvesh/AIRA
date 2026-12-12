package com.aira.assistant.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aira.assistant.ai.AiClient
import com.aira.assistant.ai.DetectedLanguage
import com.aira.assistant.ai.LanguageDetector
import com.aira.assistant.automation.AutomationExecutor
import com.aira.assistant.automation.Command
import com.aira.assistant.automation.CommandParser
import com.aira.assistant.memory.MemoryStore
import com.aira.assistant.memory.StoredMessage
import com.aira.assistant.security.SecureStore
import com.aira.assistant.settings.AppSettings
import com.aira.assistant.voice.SpeechInput
import com.aira.assistant.voice.SpeechOutput
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Orchestrates one turn: speech/typed text -> language detection ->
 * (phone command | memory | AI backend) -> reply shown and spoken.
 */
class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val secure = SecureStore(app)
    private val settings = AppSettings(secure)
    private val memory = MemoryStore(secure)
    private val ai = AiClient(settings)
    private val executor = AutomationExecutor(app)

    private val saved = memory.history()
    private var nextId = saved.size + 1L

    private val _ui = MutableStateFlow(
        HomeUiState(
            language = AiraLanguage.entries.firstOrNull { it.tag == settings.languageTag } ?: AiraLanguage.English,
            messages = if (saved.isEmpty()) listOf(ChatMessage(0, GREETING, false))
            else saved.mapIndexed { i, m -> ChatMessage(i + 1L, m.text, m.fromUser) }
        )
    )
    val ui: StateFlow<HomeUiState> = _ui.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var replyJob: Job? = null
    private var commandAwaitingPermission: Command? = null

    private val speechIn = SpeechInput(app, object : SpeechInput.Callbacks {
        override fun onPartial(text: String) {
            _ui.update { it.copy(partial = text) }
        }

        override fun onResult(text: String) {
            _ui.update { it.copy(partial = "") }
            handleUserText(text)
        }

        override fun onError(message: String, permissionProblem: Boolean) {
            _ui.update { it.copy(partial = "", state = AssistantState.Idle) }
            showNotice(message, if (permissionProblem) NoticeAction.AppSettings else NoticeAction.None)
        }
    })

    private val speechOut = SpeechOutput(app)

    // ---- user actions ----------------------------------------------------

    /** Call only after RECORD_AUDIO has been granted. */
    fun onMicClick() {
        if (_ui.value.state == AssistantState.Listening) {
            setState(AssistantState.Thinking)
            speechIn.finish() // second tap = "I'm done talking"
        } else {
            startListening() // also interrupts speech or a pending reply
        }
    }

    fun onMicPermissionDenied() {
        showNotice(
            "AIRA needs microphone permission to hear you. You can allow it in app settings.",
            NoticeAction.AppSettings
        )
    }

    fun onSend(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        stopAll()
        handleUserText(clean)
    }

    fun onLanguage(language: AiraLanguage) {
        stopAll()
        setLanguage(language)
    }

    fun onConfirm(yes: Boolean) {
        val c = _ui.value.confirm ?: return
        _ui.update { it.copy(confirm = null) }
        if (yes) executeNow(c.command) else reply("Okay, cancelled.")
    }

    fun onPermissionResult(granted: Boolean) {
        val cmd = commandAwaitingPermission ?: return
        commandAwaitingPermission = null
        if (granted) executeNow(cmd)
        else reply("I need contacts access to find people by name. You can say the phone number instead.")
    }

    fun dismissNotice() = _ui.update { it.copy(notice = null) }

    fun clearConversation() {
        stopAll()
        memory.clearHistory()
        nextId = 1L
        _ui.update { it.copy(messages = listOf(ChatMessage(0, GREETING, false))) }
    }

    /** Stops all audio and drops any pending confirmation. Called when the app leaves the screen. */
    fun stopAll() {
        replyJob?.cancel()
        speechIn.cancel()
        speechOut.stop()
        _ui.update { it.copy(state = AssistantState.Idle, partial = "", confirm = null) }
    }

    // ---- turn handling ---------------------------------------------------

    private fun startListening() {
        if (!speechIn.isAvailable()) {
            showNotice("Speech recognition isn't available on this device. Make sure Google's speech services are installed and enabled.")
            return
        }
        replyJob?.cancel()
        speechOut.stop()
        _ui.update { it.copy(state = AssistantState.Listening, partial = "", notice = null, confirm = null) }
        speechIn.start(_ui.value.language.tag)
    }

    private fun handleUserText(text: String) {
        addMessage(text, fromUser = true)

        // Stage 4: follow the language the user actually used.
        when (LanguageDetector.detect(text)) {
            DetectedLanguage.Telugu -> setLanguage(AiraLanguage.Telugu)
            DetectedLanguage.Hindi -> setLanguage(AiraLanguage.Hindi)
            DetectedLanguage.English -> setLanguage(AiraLanguage.English)
            null -> {}
        }

        val cmd = CommandParser.parse(text)
        if (cmd == null) askAi() else handleCommand(cmd)
    }

    private fun handleCommand(cmd: Command) {
        when (cmd) {
            is Command.Remember -> {
                memory.add(cmd.text)
                reply("Okay, I'll remember that. You can view or delete it in Settings.")
            }
            is Command.Call -> confirm("Call ${cmd.target}?", cmd)
            is Command.WhatsAppMessage -> confirm(
                "Prepare a WhatsApp message to ${cmd.target}" +
                    (cmd.body?.let { " saying \"$it\"" } ?: "") +
                    "? You'll still press send yourself.",
                cmd
            )
            else -> executeNow(cmd)
        }
    }

    private fun confirm(prompt: String, cmd: Command) {
        _ui.update { it.copy(confirm = Confirmation(prompt, cmd)) }
        reply(prompt)
    }

    private fun executeNow(cmd: Command) {
        when (val r = executor.execute(cmd)) {
            is AutomationExecutor.Result.Done -> reply(r.message)
            is AutomationExecutor.Result.Failed -> reply(r.message)
            is AutomationExecutor.Result.NeedPermission -> {
                commandAwaitingPermission = cmd
                _events.tryEmit(UiEvent.RequestPermission(r.permission))
            }
        }
    }

    private fun askAi() {
        val lang = _ui.value.language
        if (!settings.isAiConfigured) {
            reply("AI answers aren't set up yet. Open Settings and enter your backend address and token.")
            return
        }
        replyJob?.cancel()
        replyJob = viewModelScope.launch {
            setState(AssistantState.Thinking)
            val turns = AiClient.toTurns(
                _ui.value.messages.filter { it.id != 0L }.map { it.text to it.fromUser }
            )
            val result = ai.chat(turns, lang.name, memory.memories().map { it.text })
            result
                .onSuccess { reply(it, lang.tag) }
                .onFailure { e ->
                    setState(AssistantState.Idle)
                    showNotice(
                        when (e) {
                            is UnknownHostException, is ConnectException, is SocketTimeoutException ->
                                "Couldn't reach the AI. Check your internet connection."
                            else -> e.message ?: "The AI request failed."
                        }
                    )
                }
        }
    }

    /** Shows a reply and, if voice replies are on, speaks it. System replies are English. */
    private fun reply(text: String, tag: String = "en-IN") {
        addMessage(text, fromUser = false)
        if (settings.voiceReplies) speak(text, tag) else setState(AssistantState.Idle)
    }

    private fun speak(text: String, tag: String) {
        speechOut.speak(text, tag, object : SpeechOutput.Listener {
            override fun onStart() = setState(AssistantState.Speaking)
            override fun onDone() = setState(AssistantState.Idle)
            override fun onProblem(problem: SpeechOutput.Problem) {
                setState(AssistantState.Idle)
                val label = AiraLanguage.entries.firstOrNull { it.tag == tag }?.label ?: tag
                when (problem) {
                    SpeechOutput.Problem.VoiceMissing -> showNotice(
                        "No $label voice is installed, so I can't read replies aloud in this language.",
                        NoticeAction.TtsSettings
                    )
                    SpeechOutput.Problem.NoEngine -> showNotice(
                        "No text-to-speech engine was found on this device.",
                        NoticeAction.TtsSettings
                    )
                    SpeechOutput.Problem.Failed -> showNotice("I couldn't speak that reply.")
                }
            }
        })
    }

    private fun setLanguage(l: AiraLanguage) {
        if (_ui.value.language == l) return
        settings.languageTag = l.tag
        _ui.update { it.copy(language = l) }
    }

    private fun showNotice(text: String, action: NoticeAction = NoticeAction.None) {
        _ui.update { it.copy(notice = Notice(text, action)) }
    }

    private fun setState(s: AssistantState) = _ui.update { it.copy(state = s) }

    private fun addMessage(text: String, fromUser: Boolean) {
        _ui.update { it.copy(messages = it.messages + ChatMessage(nextId++, text, fromUser)) }
        memory.saveHistory(
            _ui.value.messages.filter { it.id != 0L }.map { StoredMessage(it.text, it.fromUser) }
        )
    }

    override fun onCleared() {
        speechIn.destroy()
        speechOut.shutdown()
    }
}
