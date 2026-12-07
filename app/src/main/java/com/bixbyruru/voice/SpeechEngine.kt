package com.bixbyruru.voice

import android.content.Context
import kotlinx.coroutines.flow.StateFlow

/**
 * Abstraction over any speech-to-text backend.
 *
 * MVP implementation: [SystemSpeechEngine] (android.speech.SpeechRecognizer,
 * i.e. the system / Samsung engine). Future implementations (Vosk, Whisper)
 * only need to satisfy this interface plus [isAvailable].
 */
interface SpeechEngine {

    /** Current recognition state, observed by the UI layer. */
    val state: StateFlow<EngineState>

    /** Latest (possibly partial) recognised text. */
    val transcript: StateFlow<String>

    /** Last error, if any. Cleared when a new session starts. */
    val error: StateFlow<RecognitionError?>

    /** Whether a usable ru-RU capable engine exists on this device. */
    suspend fun isAvailable(context: Context): Boolean

    /** Start a recognition session in [locale] (e.g. "ru-RU"). */
    fun start(locale: String)

    /** Stop listening early; keeps whatever was already recognised. */
    fun stop()

    /** Cancel the session and discard partial results. */
    fun cancel()

    /** Release all native/service resources. Must be called from onDestroy. */
    fun destroy()
}
