package com.bixbyruru.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * MVP engine built on the platform [SpeechRecognizer] (system / Samsung engine).
 *
 * Notes:
 *  - All processing goes through the device's configured recognition service;
 *    this app never uploads audio itself.
 *  - SpeechRecognizer is single-threaded and must be created/used on a Looper
 *    thread — we marshal everything onto the main looper via [Handler].
 *  - Only one instance may be active at a time, so previous instances are
 *    always destroyed before creating a new one.
 */
class SystemSpeechEngine(
    private val context: Context
) : SpeechEngine {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var pendingLocale: String = TARGET_LOCALE

    private val _state = MutableStateFlow(EngineState.IDLE)
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    private val _transcript = MutableStateFlow("")
    override val transcript: StateFlow<String> = _transcript.asStateFlow()

    private val _error = MutableStateFlow<RecognitionError?>(null)
    override val error: StateFlow<RecognitionError?> = _error.asStateFlow()

    /** True while the mic button should show "listening". */
    private var listening = false

    override suspend fun isAvailable(context: Context): Boolean {
        // 1. Is there any recognition service on the device?
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return false
        // 2. Does it claim to support ru-RU? (best-effort query)
        return try {
            val intent = Intent(RecognizerIntent.getVoiceDetailsIntent(context))
                ?: return true // No details intent exposed -> assume usable, runtime errors handled.
            val pm = context.packageManager
            val info = pm.resolveService(intent, 0)
            if (info == null) {
                true // Cannot query details; fall back to optimistic mode.
            } else {
                val meta: Bundle? = info.serviceInfo?.metaData
                val langs = meta?.getStringArrayList(
                    "android.speech.extra.SUPPORTED_LANGUAGES"
                ) ?: listOf("ru-RU", "ru_RU")
                langs.any { it.replace('_', '-').equals(TARGET_LOCALE, ignoreCase = true) } ||
                    langs.any { it.startsWith("ru") }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "isLanguageAvailable check failed, assuming available", t)
            true
        }
    }

    override fun start(locale: String) {
        mainHandler.post { startInternal(locale) }
    }

    private fun startInternal(locale: String) {
        _error.value = null

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            fail(RecognitionError.PermissionMissing)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            fail(RecognitionError.EngineUnavailable)
            return
        }

        pendingLocale = locale
        _transcript.value = ""

        // Ensure exactly one live recognizer.
        destroyRecognizer()

        try {
            val rec = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = rec
            rec.setRecognitionListener(listener)

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }

            listening = true
            _state.value = EngineState.LISTENING
            rec.startListening(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start recognition", t)
            destroyRecognizer()
            fail(RecognitionError.ServiceCrashed)
        }
    }

    override fun stop() {
        mainHandler.post {
            try {
                recognizer?.stopListening()
            } catch (t: Throwable) {
                Log.w(TAG, "stopListening failed", t)
            }
        }
    }

    override fun cancel() {
        mainHandler.post {
            listening = false
            try {
                recognizer?.cancel()
            } catch (t: Throwable) {
                Log.w(TAG, "cancel failed", t)
            }
            _state.value = EngineState.IDLE
        }
    }

    override fun destroy() {
        mainHandler.post {
            listening = false
            destroyRecognizer()
            _state.value = EngineState.IDLE
        }
    }

    private fun destroyRecognizer() {
        try {
            recognizer?.setRecognitionListener(null)
            recognizer?.destroy()
        } catch (t: Throwable) {
            Log.w(TAG, "recognizer.destroy() failed", t)
        } finally {
            recognizer = null
        }
    }

    private fun fail(err: RecognitionError) {
        listening = false
        _error.value = err
        _state.value = EngineState.ERROR
    }

    private val listener = object : RecognitionListener {

        override fun onReadyForSpeech(params: Bundle?) {
            _state.value = EngineState.LISTENING
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            // Keep LISTENING until final results arrive.
        }

        override fun onError(errorCode: Int) {
            Log.w(TAG, "SpeechRecognizer error: $errorCode")
            val mapped: RecognitionError = when (errorCode) {
                SpeechRecognizer.ERROR_AUDIO -> RecognitionError.AudioError
                SpeechRecognizer.ERROR_CLIENT -> RecognitionError.ClientError
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> RecognitionError.PermissionMissing
                SpeechRecognizer.ERROR_NETWORK -> RecognitionError.NetworkError
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> RecognitionError.NetworkError
                SpeechRecognizer.ERROR_NO_MATCH -> RecognitionError.NoMatch
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> RecognitionError.ServiceCrashed
                SpeechRecognizer.ERROR_SERVER -> RecognitionError.ServiceCrashed
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> RecognitionError.NoMatch
                else -> RecognitionError.Unknown(errorCode)
            }
            // NO_MATCH / SPEECH_TIMEOUT with an empty transcript are recoverable:
            // surface them as errors but leave partial text intact otherwise.
            fail(mapped)
            destroyRecognizer()
        }

        override fun onResults(results: Bundle?) {
            listening = false
            val texts =
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val best = texts.firstOrNull()?.trim().orEmpty()
            if (best.isNotEmpty()) {
                _transcript.value = best
                _error.value = null
            } else if (_transcript.value.isBlank()) {
                _error.value = RecognitionError.NoMatch
            }
            _state.value = if (_error.value != null) EngineState.ERROR else EngineState.IDLE
            destroyRecognizer()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val texts =
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val partial = texts.firstOrNull()?.trim().orEmpty()
            if (partial.isNotEmpty()) _transcript.value = partial
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        private const val TAG = "SystemSpeechEngine"
        const val TARGET_LOCALE: String = Locale("ru", "RU").toLanguageTag() // "ru-RU"
    }
}
