package com.bixbyruru.bixby

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Result of a Bixby hand-off attempt. The UI MUST present the truth:
 *  - [Delivered] only when an intent was actually accepted by a Bixby activity.
 *  - [OpenedWithoutText] when Bixby UI opened but text could not be injected.
 *  - [NotAvailable] when no Bixby component exists on the device.
 */
sealed class HandoffResult {
    /** An intent carrying the text was successfully started (documented Bixby voice-ime path). */
    object Delivered : HandoffResult()

    /** Bixby / assistant UI was launched, but the text was NOT passed to it. */
    object OpenedWithoutText : HandoffResult()

    /** No known Bixby component is installed or launchable. */
    object NotAvailable : HandoffResult()
}

/**
 * Integration layer for Samsung Bixby.
 *
 * Reality check (as of Android 14/15, One UI 6/7):
 *  - Samsung does NOT expose a public API to submit arbitrary *text* commands
 *    into Bixby from third-party apps. There is no `EXTRA_TEXT`-style contract
 *    for Bixby's main activity in any official documentation.
 *  - The only documented, supported entry points are:
 *      1) ACTION_ASSIST — launches the configured voice assistant (Bixby if
 *         it is the default assistant). Text cannot be attached.
 *      2) Bixby's *voice input method* (IME)
 *         `com.samsung.android.bixby.agent/.VoiceImeSelectionActivity` —
 *         historically used to route recognised text into Bixby as if typed.
 *         This is semi-documented (appeared in Samsung developer materials)
 *         and may be absent on some firmware versions; we verify existence
 *         via PackageManager before launching and never fake success.
 *
 * Strategy (most → least capable), each step verified with real resolution:
 *  A. Try the Bixby Voice-IME selection activity with EXTRA_VOICE_INPUT.
 *  B. Try launching Bixby settings/home so the user lands near Bixby.
 *  C. Fire the generic ACTION_ASSIST intent (opens default assistant = Bixby
 *     on Samsung devices where Bixby is the assistant).
 *  D. Report NotAvailable; ViewModel then copies to clipboard + explains.
 */
object BixbyBridge {

    private const val TAG = "BixbyBridge"

    // Known Bixby packages (public knowledge from installed-app lists).
    private const val PKG_BIXBY_AGENT = "com.samsung.android.bixby.agent"
    private const val PKG_BIXBY_LEGACY = "com.samsung.android.app.bixby"

    // Semi-documented Bixby voice-ime hand-off activity. Guarded by runtime check.
    private const val VOICE_IME_ACTIVITY =
        "com.samsung.android.bixby.agent.VoiceImeSelectionActivity"
    private const val EXTRA_VOICE_INPUT = "android.speech.extra.VOICE_INPUT"

    /**
     * Attempt to hand [text] over to Bixby. Never throws; all failures degrade
     * gracefully to [HandoffResult.OpenedWithoutText] / [HandoffResult.NotAvailable].
     */
    fun sendCommand(context: Context, text: String): HandoffResult {
        if (text.isBlank()) return HandoffResult.NotAvailable

        trySendViaVoiceIme(context, text)?.let { return it }
        if (tryOpenDefaultAssistantApp(context)) return HandoffResult.OpenedWithoutText
        if (tryLaunchAssistant(context)) return HandoffResult.OpenedWithoutText
        return HandoffResult.NotAvailable
    }

    /** Step A: documented-ish voice-ime bridge that can carry actual text. */
    private fun trySendViaVoiceIme(context: Context, text: String): HandoffResult? {
        val component = ComponentName(PKG_BIXBY_AGENT, VOICE_IME_ACTIVITY)
        if (!isActivityResolvable(context, Intent().setComponent(component))) {
            Log.d(TAG, "Bixby voice-ime activity not present on this firmware")
            return null
        }
        return try {
            val intent = Intent().apply {
                setComponent(component)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_VOICE_INPUT, text)
                putExtra(RecognizerIntentCompat.EXTRA_TEXT_FALLBACK, text)
            }
            context.startActivity(intent)
            Log.i(TAG, "Text handed to Bixby voice-ime activity")
            HandoffResult.Delivered
        } catch (t: SecurityException) {
            // Activity exists but is permission-guarded against third parties.
            Log.w(TAG, "voice-ime activity not startable by us", t)
            null
        } catch (t: Throwable) {
            Log.w(TAG, "voice-ime hand-off failed", t)
            null
        }
    }

    /** Step B: ACTION_ASSIST — guaranteed-safe way to open the active assistant UI. */
    private fun tryLaunchAssistant(context: Context): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_ASSIST).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (!isActivityResolvable(context, intent)) return false
            context.startActivity(intent)
            Log.i(TAG, "ACTION_ASSIST launched (assistant UI open, no text injected)")
            true
        } catch (t: Throwable) {
            Log.w(TAG, "ACTION_ASSIST failed", t)
            false
        }
    }

    /** Step C: explicitly start Bixby's own activity if present (never the settings screen). */
    private fun tryOpenDefaultAssistantApp(context: Context): Boolean {
        val candidates = listOf(
            // Bixby home/launcher activities found across One UI versions; all
            // checked at runtime, none assumed.
            Intent().setClassName(PKG_BIXBY_AGENT, "com.samsung.android.bixby.agent.MainStubActivity"),
            Intent().setClassName(PKG_BIXBY_AGENT, "com.samsung.android.bixby.agent.BixbyHomeActivity"),
            Intent().setClassName(PKG_BIXBY_LEGACY, "com.samsung.android.app.bixby.MainActivity")
        )
        for (intent in candidates) {
            if (!isActivityResolvable(context, intent)) continue
            val toStart = intent.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val launched = try {
                context.startActivity(toStart)
                Log.i(TAG, "Opened Bixby activity without text: ${toStart.component}")
                true
            } catch (t: Throwable) {
                Log.w(TAG, "candidate launch failed", t)
                false
            }
            if (launched) return true
        }
        return false
    }

    private fun isActivityResolvable(context: Context, intent: Intent): Boolean {
        return try {
            context.packageManager.resolveActivity(
                intent,
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
            ) != null
        } catch (t: Throwable) {
            false
        }
    }

    /** Small holder to avoid importing RecognizerIntent extras that may vary. */
    private object RecognizerIntentCompat {
        const val EXTRA_TEXT_FALLBACK = "android.speech.extra.TEXT"
    }
}
