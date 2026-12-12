package com.aira.assistant.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.aira.assistant.memory.MemoryItem
import com.aira.assistant.memory.MemoryStore
import com.aira.assistant.security.SecureStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SettingsUiState(
    val backendUrl: String = "",
    val token: String = "",
    val voiceReplies: Boolean = true,
    val memories: List<MemoryItem> = emptyList(),
    val message: String? = null
)

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val secure = SecureStore(app)
    private val settings = AppSettings(secure)
    private val memory = MemoryStore(secure)

    private val _ui = MutableStateFlow(
        SettingsUiState(
            backendUrl = settings.backendUrl,
            token = settings.appToken,
            voiceReplies = settings.voiceReplies,
            memories = memory.memories()
        )
    )
    val ui: StateFlow<SettingsUiState> = _ui.asStateFlow()

    fun saveBackend(url: String, token: String) {
        val u = url.trim()
        if (u.isNotEmpty() && !u.startsWith("https://")) {
            _ui.update { it.copy(message = "The backend address must start with https://") }
            return
        }
        settings.backendUrl = u
        settings.appToken = token
        _ui.update { it.copy(backendUrl = u, token = token.trim(), message = "Saved (stored encrypted).") }
    }

    fun setVoiceReplies(on: Boolean) {
        settings.voiceReplies = on
        _ui.update { it.copy(voiceReplies = on) }
    }

    fun addMemory(text: String) {
        if (text.isBlank()) return
        memory.add(text)
        refresh()
    }

    fun updateMemory(id: Long, text: String) {
        if (text.isBlank()) return
        memory.update(id, text)
        refresh()
    }

    fun deleteMemory(id: Long) {
        memory.delete(id)
        refresh()
    }

    private fun refresh() = _ui.update { it.copy(memories = memory.memories()) }
}
