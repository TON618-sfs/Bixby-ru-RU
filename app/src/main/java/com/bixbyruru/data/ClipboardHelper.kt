package com.bixbyruru.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log

/**
 * Tiny helper around the clipboard used by the safe Bixby fallback.
 * Clipboard writes on Android 13+ show a system toast automatically, so no
 * extra user consent flow is needed here (and no data leaves the device).
 */
object ClipboardHelper {

    private const val TAG = "ClipboardHelper"

    fun copy(context: Context, label: String, text: String): Boolean {
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Clipboard write failed", t)
            false
        }
    }
}
