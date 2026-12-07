package com.bixbyruru.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bixbyruru.bixby.BixbyBridge
import com.bixbyruru.bixby.HandoffResult
import com.bixbyruru.data.ClipboardHelper
import com.bixbyruru.voice.EngineState
import com.bixbyruru.voice.RecognitionError
import com.bixbyruru.voice.SystemSpeechEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Single source of truth for the main screen. MVVM: Compose observes [uiState],
 * all voice/Bixby logic lives in the engine / bridge layers.
 */
class MainViewModel(
    private val appContext: Context,
    private val engine: SystemSpeechEngine
) : ViewModel() {

    /** One-shot messages consumed by the UI (snackbars/dialogs). */
    data class Notice(val messageResId: Int, val isError: Boolean = false)

    data class UiState(
        val transcript: String = "",
        val engineState: EngineState = EngineState.IDLE,
        val error: RecognitionError? = null,
        val notice: Notice? = null,
        /** ru-RU engine availability, resolved asynchronously at startup. */
        val engineAvailable: Boolean? = null,
        /** True while we wait for the OS permission dialog result. */
        val awaitingPermission: Boolean = false
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        // Mirror engine flows into one UI state object.
        viewModelScope.launch {
            engine.state.collect { s -> _uiState.value = _uiState.value.copy(engineState = s) }
        }
        viewModelScope.launch {
            engine.transcript.collect { t -> _uiState.value = _uiState.value.copy(transcript = t) }
        }
        viewModelScope.launch {
            engine.error.collect { e -> _uiState.value = _uiState.value.copy(error = e) }
        }
        refreshAvailability()
    }

    /** Re-check whether a ru-RU-capable recognition engine exists. */
    fun refreshAvailability() {
        viewModelScope.launch {
            val ok = try {
                engine.isAvailable(appContext)
            } catch (t: Throwable) {
                false
            }
            _uiState.value = _uiState.value.copy(engineAvailable = ok)
        }
    }

    /** Called when the user taps the big mic button. */
    fun onMicClicked(permissionGranted: Boolean) {
        _uiState.value = _uiState.value.copy(notice = null, error = null)

        if (_uiState.value.engineState == EngineState.LISTENING) {
            // Second tap = stop early and finalise what was heard.
            engine.stop()
            return
        }

        if (!permissionGranted) {
            _uiState.value = _uiState.value.copy(
                awaitingPermission = true,
                error = RecognitionError.PermissionMissing
            )
            return
        }

        if (_uiState.value.engineAvailable == false) {
            _uiState.value = _uiState.value.copy(
                error = RecognitionError.EngineUnavailable,
                engineState = EngineState.ERROR
            )
            return
        }

        engine.start(SystemSpeechEngine.TARGET_LOCALE)
    }

    /** Permission dialog finished; retry or report. */
    fun onPermissionResult(granted: Boolean) {
        _uiState.value = _uiState.value.copy(awaitingPermission = false)
        if (granted) {
            onMicClicked(permissionGranted = true)
        } else {
            _uiState.value = _uiState.value.copy(
                error = RecognitionError.PermissionMissing,
                engineState = EngineState.ERROR
            )
        }
    }

    /** "Repeat recognition" button. */
    fun onRetry(permissionGranted: Boolean) {
        _uiState.value = _uiState.value.copy(transcript = "")
        engine.cancel()
        onMicClicked(permissionGranted)
    }

    /** User edits recognised text manually. */
    fun onTranscriptEdited(text: String) {
        _uiState.value = _uiState.value.copy(transcript = text)
    }

    /** "Send to Bixby" button — honest about what actually happened. */
    fun onSendToBixby(androidContext: android.content.Context) {
        val text = _uiState.value.transcript.trim()
        if (text.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                notice = Notice(com.bixbyruru.R.string.notice_empty_command, isError = true)
            )
            return
        }

        val result = try {
            BixbyBridge.sendCommand(androidContext, text)
        } catch (t: Throwable) {
            HandoffResult.NotAvailable
        }

        when (result) {
            HandoffResult.Delivered ->
                _uiState.value = _uiState.value.copy(
                    notice = Notice(com.bixbyruru.R.string.notice_delivered, isError = false)
                )

            HandoffResult.OpenedWithoutText -> {
                val copied = ClipboardHelper.copy(
                    androidContext,
                    androidContext.getString(com.bixbyruru.R.string.app_name),
                    text
                )
                _uiState.value = _uiState.value.copy(
                    notice = Notice(
                        if (copied) com.bixbyruru.R.string.notice_opened_copied
                        else com.bixbyruru.R.string.notice_opened_manual,
                        isError = true
                    )
                )
            }

            HandoffResult.NotAvailable -> {
                val copied = ClipboardHelper.copy(
                    androidContext,
                    androidContext.getString(com.bixbyruru.R.string.app_name),
                    text
                )
                _uiState.value = _uiState.value.copy(
                    notice = Notice(
                        if (copied) com.bixbyruru.R.string.notice_bixby_missing_copied
                        else com.bixbyruru.R.string.notice_bixby_missing,
                        isError = true
                    )
                )
            }
        }
    }

    fun consumeNotice() {
        _uiState.value = _uiState.value.copy(notice = null)
    }

    override fun onCleared() {
        super.onCleared()
        engine.destroy()
    }
}
