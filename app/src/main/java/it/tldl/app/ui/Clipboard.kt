package it.tldl.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build

/**
 * Android 13 (API 33) and later show their own preview when an app copies text,
 * so a toast or snackbar from the app would say the same thing twice.
 */
fun systemConfirmsCopy(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU

/**
 * Puts [text] on the clipboard under [label].
 * Returns true when the app should confirm the copy itself (Android 12 and older).
 */
fun copyText(context: Context, label: String, text: String): Boolean {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    return !systemConfirmsCopy()
}
