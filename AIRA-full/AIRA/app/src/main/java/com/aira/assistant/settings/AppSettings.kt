package com.aira.assistant.settings

import com.aira.assistant.security.SecureStore

/** User settings, stored encrypted. The app token never appears in source code. */
class AppSettings(private val store: SecureStore) {

    var backendUrl: String
        get() = store.getString("backend_url")
        set(v) = store.putString("backend_url", v.trim())

    var appToken: String
        get() = store.getString("app_token")
        set(v) = store.putString("app_token", v.trim())

    var voiceReplies: Boolean
        get() = store.getString("voice_replies", "true") == "true"
        set(v) = store.putString("voice_replies", v.toString())

    var languageTag: String
        get() = store.getString("language", "en-IN")
        set(v) = store.putString("language", v)

    val isAiConfigured: Boolean
        get() = backendUrl.startsWith("https://") && appToken.isNotBlank()
}
