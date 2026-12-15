package it.tldl.app

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * Direct Share: a sharing shortcut that puts TL;DL in the top row of the share sheet
 * for audio. Android ranks it by use, so every share received is reported.
 */
object ShareShortcuts {
    const val SHORTCUT_ID = "transcribe_audio"
    /** Must match the category of the share-target in res/xml/shortcuts.xml. */
    const val CATEGORY = "it.tldl.app.category.TRANSCRIBE_AUDIO"

    fun publish(context: Context) {
        publish(context, IconCompat.createWithResource(context, R.mipmap.ic_launcher))
    }

    internal fun publish(context: Context, icon: IconCompat) {
        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
            .setShortLabel("Trascrivi")
            .setLongLabel("Trascrivi con TL;DL")
            .setIcon(icon)
            // Used only when the shortcut is opened outside the share sheet.
            .setIntent(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
            .setCategories(setOf(CATEGORY))
            .setLongLived(true)
            .build()
        try {
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        } catch (e: Exception) {
            // Rate limited or refused by the launcher: the share sheet still lists the app.
            android.util.Log.w("ShareShortcuts", "Cannot publish the sharing shortcut", e)
        }
    }

    /** Tells Android that an audio was shared to TL;DL, so it ranks the shortcut higher. */
    fun reportUsed(context: Context) {
        ShortcutManagerCompat.reportShortcutUsed(context, SHORTCUT_ID)
    }
}
