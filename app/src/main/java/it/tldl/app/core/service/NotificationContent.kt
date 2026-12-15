package it.tldl.app.core.service

/** Title and text of the transcription notification. [expandable]: long text shown in full. */
internal data class NotificationContent(
    val title: String,
    val text: String,
    val expandable: Boolean = false,
)

internal const val TITLE_IN_PROGRESS = "Trascrizione in corso"
internal const val TITLE_DONE = "Trascrizione completata"
internal const val TITLE_FAILED = "Trascrizione non riuscita"

// The service's texts stay here and not in strings.xml: the Robolectric tests of the service
// run without the app's resources.
internal const val TEXT_WAITING = "In attesa…"
internal const val TEXT_PREPARING = "Preparo l'audio…"
internal const val TEXT_TIMED_OUT = "Interrotta: ci voleva troppo tempo"
internal const val ACTION_LABEL_CANCEL = "Annulla"
internal const val ACTION_LABEL_OPEN = "Apri"
internal const val CHANNEL_NAME = "Trascrizioni"
internal const val CHANNEL_DESCRIPTION = "Avanzamento e risultato delle trascrizioni dei vocali"

/** The notification while [state] runs, or null when it is not a progress state. */
internal fun progressContent(state: TranscriptionState): NotificationContent? = when (state) {
    TranscriptionState.Queued -> NotificationContent(TITLE_IN_PROGRESS, TEXT_WAITING)
    TranscriptionState.Decoding -> NotificationContent(TITLE_IN_PROGRESS, TEXT_PREPARING)
    is TranscriptionState.Transcribing -> NotificationContent(TITLE_IN_PROGRESS, "${state.progress}%")
    else -> null
}

/**
 * The notification of a finished request: the app the audio came from as title (the app name
 * is already in the header), the transcription as text. Null when there is no result to show.
 */
internal fun resultContent(state: TranscriptionState?, sourceApp: String?): NotificationContent? = when (state) {
    is TranscriptionState.Success -> NotificationContent(
        title = sourceApp?.let { "Vocale da $it" } ?: TITLE_DONE,
        text = state.text.ifBlank { "Nessun parlato riconosciuto" },
        expandable = true,
    )
    is TranscriptionState.Error -> NotificationContent(TITLE_FAILED, state.message)
    else -> null
}

/** Names of the messaging apps that share voice messages most often. */
private val KNOWN_SOURCE_APPS = mapOf(
    "com.whatsapp" to "WhatsApp",
    "com.whatsapp.w4b" to "WhatsApp Business",
    "org.telegram.messenger" to "Telegram",
    "org.telegram.messenger.web" to "Telegram",
    "org.thunderdog.challegram" to "Telegram X",
    "org.thoughtcrime.securesms" to "Signal",
    "com.facebook.orca" to "Messenger",
    "com.instagram.android" to "Instagram",
    "com.google.android.apps.messaging" to "Messaggi",
    "com.discord" to "Discord",
    "com.viber.voip" to "Viber",
)

/** Packages that relay a share without being its source. */
private val NOT_A_SOURCE = setOf(
    "it.tldl.app",
    "android",
    "com.android.intentresolver",
    "com.android.systemui",
    "com.google.android.intentresolver",
)

/**
 * The name of the app that shared the audio, from its [packageName]; [lookUpLabel] asks the
 * system for apps not in the list. Null when unknown.
 */
internal fun sourceAppLabel(packageName: String?, lookUpLabel: (String) -> String? = { null }): String? {
    if (packageName.isNullOrBlank()) return null
    val name = packageName.removeSuffix(".debug").removeSuffix(".bench")
    if (name in NOT_A_SOURCE) return null
    return KNOWN_SOURCE_APPS[packageName] ?: lookUpLabel(packageName)?.takeIf { it.isNotBlank() }
}
