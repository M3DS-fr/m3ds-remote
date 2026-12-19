package fr.m3ds.remote

import android.view.KeyEvent

/** Ce que fait un bouton configurable (TV, Menu) : une touche, une appli ou un lien. (v0.1.6) */
enum class ActionType(val label: String) { KEY("Touche"), APP("Appli"), LINK("Lien") }

data class ButtonAction(val type: ActionType, val value: String) {

    /** Texte court affiché dans les Réglages. */
    fun describe(): String = when (type) {
        ActionType.KEY -> "Touche ${KeyChoices.labelOf(value.toIntOrNull())}"
        ActionType.APP -> "Appli ${TilePresets.byPackage(value)?.name ?: guessName(value)} ($value)"
        ActionType.LINK -> "Lien $value"
    }

    fun encode(): String = "${type.name}|$value"

    companion object {
        const val OQEE = "net.oqee.androidtv"

        fun decode(raw: String?): ButtonAction? {
            if (raw.isNullOrBlank()) return null
            val i = raw.indexOf('|')
            if (i <= 0) return null
            val type = runCatching { ActionType.valueOf(raw.substring(0, i)) }.getOrNull() ?: return null
            val value = raw.substring(i + 1).trim()
            if (value.isEmpty()) return null
            if (type == ActionType.KEY && value.toIntOrNull() == null) return null
            return ButtonAction(type, value)
        }

        fun key(code: Int) = ButtonAction(ActionType.KEY, code.toString())
    }
}

/** Touches proposées pour les boutons configurables. */
object KeyChoices {
    val ALL: List<Pair<String, Int>> = listOf(
        "Menu" to KeyEvent.KEYCODE_MENU,
        "Info" to KeyEvent.KEYCODE_INFO,
        "Réglages" to KeyEvent.KEYCODE_SETTINGS,
        "Guide" to KeyEvent.KEYCODE_GUIDE,
        "TV" to KeyEvent.KEYCODE_TV,
        "Source / Entrée" to KeyEvent.KEYCODE_TV_INPUT,
        "Dernière chaîne" to KeyEvent.KEYCODE_LAST_CHANNEL,
    )

    fun labelOf(code: Int?): String = ALL.firstOrNull { it.second == code }?.first ?: (code?.toString() ?: "?")
}

/** Codes spéciaux du pavé numérique : boutons configurables. */
internal const val BTN_TV = -1
internal const val BTN_MENU = -2

internal fun RemoteViewModel.padPress(code: Int) = when (code) {
    BTN_TV -> pressTv()
    BTN_MENU -> pressMenu()
    else -> key(code)
}
