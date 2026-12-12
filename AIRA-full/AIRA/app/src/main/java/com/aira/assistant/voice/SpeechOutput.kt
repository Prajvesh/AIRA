package com.aira.assistant.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Text-to-speech using Android's TextToSpeech. Main thread only.
 * Callbacks for an utterance are ignored once [stop] has been called, so a
 * stale "done" can never overwrite newer state.
 */
class SpeechOutput(context: Context) {

    enum class Problem { NoEngine, VoiceMissing, Failed }

    interface Listener {
        fun onStart()
        fun onDone()
        fun onProblem(problem: Problem)
    }

    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var status = INITIALIZING
    private var pending: Triple<String, String, Listener>? = null

    private var activeId: String? = null
    private var activeListener: Listener? = null
    private var counter = 0L

    init {
        tts = TextToSpeech(context.applicationContext) { result ->
            main.post {
                if (result == TextToSpeech.SUCCESS) {
                    status = READY
                    tts?.setOnUtteranceProgressListener(progress)
                    pending?.let { pending = null; speak(it.first, it.second, it.third) }
                } else {
                    status = FAILED
                    pending?.let { pending = null; it.third.onProblem(Problem.NoEngine) }
                }
            }
        }
    }

    fun speak(text: String, languageTag: String, listener: Listener) {
        when (status) {
            INITIALIZING -> { pending = Triple(text, languageTag, listener); return }
            FAILED -> { listener.onProblem(Problem.NoEngine); return }
        }
        val engine = tts ?: run { listener.onProblem(Problem.NoEngine); return }

        val locale = Locale.forLanguageTag(languageTag)
        var result = engine.setLanguage(locale)
        if (result < 0) result = engine.setLanguage(Locale(locale.language)) // e.g. "en" instead of "en-IN"
        if (result < 0) { listener.onProblem(Problem.VoiceMissing); return }

        stop()
        val id = "aira-${++counter}"
        activeId = id
        activeListener = listener
        val body = text.take(maxOf(1, minOf(TextToSpeech.getMaxSpeechInputLength(), 3900)))
        if (engine.speak(body, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.ERROR) {
            activeId = null
            activeListener = null
            listener.onProblem(Problem.Failed)
        }
    }

    /** Interrupt speech immediately. */
    fun stop() {
        activeId = null
        activeListener = null
        pending = null
        tts?.stop()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }

    private fun dispatch(id: String?, finish: Boolean, block: (Listener) -> Unit) {
        main.post {
            val l = activeListener
            if (id != null && id == activeId && l != null) {
                if (finish) { activeId = null; activeListener = null }
                block(l)
            }
        }
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = dispatch(utteranceId, false) { it.onStart() }
        override fun onDone(utteranceId: String?) = dispatch(utteranceId, true) { it.onDone() }
        override fun onStop(utteranceId: String?, interrupted: Boolean) =
            dispatch(utteranceId, true) { it.onDone() }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) =
            dispatch(utteranceId, true) { it.onProblem(Problem.Failed) }

        override fun onError(utteranceId: String?, errorCode: Int) =
            dispatch(utteranceId, true) { it.onProblem(Problem.Failed) }
    }

    private companion object {
        const val INITIALIZING = 0
        const val READY = 1
        const val FAILED = 2
    }
}
