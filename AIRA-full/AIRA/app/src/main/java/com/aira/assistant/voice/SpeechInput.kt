package com.aira.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Speech-to-text using Android's SpeechRecognizer.
 * Must be used from the main thread. Listens only between [start] and
 * [finish]/[cancel]; nothing is recorded in the background.
 */
class SpeechInput(
    private val context: Context,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onPartial(text: String)
        fun onResult(text: String)
        /** [permissionProblem] is true when the microphone permission is the cause. */
        fun onError(message: String, permissionProblem: Boolean)
    }

    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(languageTag: String) {
        cancel()
        val rec = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = rec
        rec.setRecognitionListener(listenerFor(rec))

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        rec.startListening(intent)
    }

    /** Stop capturing audio and deliver whatever was heard as a result. */
    fun finish() {
        recognizer?.stopListening()
    }

    /** Abort immediately and release the recognizer. No callbacks follow. */
    fun cancel() {
        val rec = recognizer ?: return
        recognizer = null
        rec.setRecognitionListener(null)
        rec.cancel()
        rec.destroy()
    }

    fun destroy() = cancel()

    private fun release(rec: SpeechRecognizer) {
        if (recognizer === rec) {
            recognizer = null
            rec.setRecognitionListener(null)
            rec.destroy()
        }
    }

    private fun listenerFor(rec: SpeechRecognizer) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            if (recognizer !== rec) return
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull().orEmpty()
            if (text.isNotBlank()) callbacks.onPartial(text)
        }

        override fun onResults(results: Bundle?) {
            if (recognizer !== rec) return
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull().orEmpty()
            release(rec)
            if (text.isBlank()) {
                callbacks.onError("I didn't catch that. Please try again.", false)
            } else {
                callbacks.onResult(text)
            }
        }

        override fun onError(error: Int) {
            if (recognizer !== rec) return
            release(rec)
            val permission = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't hear anything. Tap the mic and try again."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition needs an internet connection for this language, or the offline language pack is missing."
                SpeechRecognizer.ERROR_AUDIO -> "There was a problem with the microphone."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognition is busy. Try again in a moment."
                SpeechRecognizer.ERROR_SERVER -> "The speech service had an error. Try again."
                12, 13 -> "This language isn't available for speech recognition on this device."
                else -> "Speech recognition failed (code $error)."
            }
            callbacks.onError(message, permission)
        }
    }
}
