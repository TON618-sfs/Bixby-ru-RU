package com.bixbyruru.voice

/**
 * Public state of the speech-recognition engine.
 * Kept UI-agnostic so alternative backends (Vosk / Whisper) can implement
 * the same [SpeechEngine] contract later without touching the ViewModel.
 */
enum class EngineState {
    /** Engine is idle, ready to start a new session. */
    IDLE,

    /** Actively listening and recognising. */
    LISTENING,

    /** A fatal/unrecoverable problem occurred; [RecognitionError] describes it. */
    ERROR
}

/** Human-readable categories of recognition failures. */
sealed class RecognitionError(val messageResId: Int) {
    /** RECORD_AUDIO permission has not been granted yet. */
    object PermissionMissing : RecognitionError(com.bixbyruru.R.string.err_permission)

    /** No RecognitionService is installed/enabled on the device. */
    object EngineUnavailable : RecognitionError(com.bixbyruru.R.string.err_engine_unavailable)

    /** The configured locale (ru-RU) is not supported by the engine. */
    object LanguageUnavailable : RecognitionError(com.bixbyruru.R.string.err_language_unavailable)

    /** Microphone captured no speech. */
    object NoMatch : RecognitionError(com.bixbyruru.R.string.err_no_match)

    /** Network error while using a network-based recognizer. */
    object NetworkError : RecognitionError(com.bixbyruru.R.string.err_network)

    /** Audio capture problem (e.g. mic busy with another app). */
    object AudioError : RecognitionError(com.bixbyruru.R.string.err_audio)

    /** Speech service crashed or refused the request. */
    object ServiceCrashed : RecognitionError(com.bixbyruru.R.string.err_service_crashed)

    /** User cancelled / client-side error. */
    object ClientError : RecognitionError(com.bixbyruru.R.string.err_client)

    /** Anything else, with the raw code for diagnostics. */
    data class Unknown(val code: Int) : RecognitionError(com.bixbyruru.R.string.err_unknown)
}
