package fr.m3ds.remote

import android.view.KeyEvent
import java.text.Normalizer

/**
 * v0.2.1 : caractère tapé sur le téléphone → touche(s) Android envoyée(s) à la télé (mode touches).
 * Le protocole n'envoie que des touches simples (pas de Maj) : lettres en minuscules,
 * accents remplacés par la lettre simple (é → e, ç → c), caractères inconnus ignorés.
 */
object KeyMap {

    fun keysFor(ch: Char): List<Int> {
        direct(ch)?.let { return listOf(it) }
        when (ch) {
            'œ', 'Œ' -> return listOf(KeyEvent.KEYCODE_O, KeyEvent.KEYCODE_E)
            'æ', 'Æ' -> return listOf(KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_E)
            'ß' -> return listOf(KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_S)
        }
        // Lettre accentuée : on retire l'accent (é → e).
        val plain = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        if (plain.length == 1 && plain[0] != ch) direct(plain[0])?.let { return listOf(it) }
        return emptyList()
    }

    private fun direct(ch: Char): Int? = when (ch) {
        in 'a'..'z' -> KeyEvent.KEYCODE_A + (ch - 'a')
        in 'A'..'Z' -> KeyEvent.KEYCODE_A + (ch - 'A')
        in '0'..'9' -> KeyEvent.KEYCODE_0 + (ch - '0')
        ' ', '\u00A0' -> KeyEvent.KEYCODE_SPACE
        '\n' -> KeyEvent.KEYCODE_ENTER
        '.' -> KeyEvent.KEYCODE_PERIOD
        ',' -> KeyEvent.KEYCODE_COMMA
        '-' -> KeyEvent.KEYCODE_MINUS
        '/' -> KeyEvent.KEYCODE_SLASH
        '@' -> KeyEvent.KEYCODE_AT
        '\'', '’' -> KeyEvent.KEYCODE_APOSTROPHE
        '=' -> KeyEvent.KEYCODE_EQUALS
        '+' -> KeyEvent.KEYCODE_PLUS
        ';' -> KeyEvent.KEYCODE_SEMICOLON
        '#' -> KeyEvent.KEYCODE_POUND
        '*' -> KeyEvent.KEYCODE_STAR
        '\\' -> KeyEvent.KEYCODE_BACKSLASH
        '[' -> KeyEvent.KEYCODE_LEFT_BRACKET
        ']' -> KeyEvent.KEYCODE_RIGHT_BRACKET
        '`' -> KeyEvent.KEYCODE_GRAVE
        else -> null
    }
}
