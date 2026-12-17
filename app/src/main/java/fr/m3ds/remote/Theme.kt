package fr.m3ds.remote

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle

/** Thème choisi dans les Réglages. AUTO suit le mode clair/sombre du téléphone. */
enum class ThemeMode(val label: String) { AUTO("Auto"), LIGHT("Clair"), DARK("Sombre"), NEON("Néon") }

/** Couleur d'accent des thèmes sobres. */
enum class Accent(val label: String, val color: Color) {
    BLEU("Bleu", Color(0xFF2F6FED)),
    ORANGE("Orange", Color(0xFFD9661F)),
    VERT("Vert", Color(0xFF0E8F87)),
}

/** Couleurs de l'interface. */
data class Palette(
    val bg: Color,
    val s1: Color,
    val s2: Color,
    val tx: Color,
    val mu: Color,
    val ln: Color,
    val accent: Color,
    val accent2: Color,
    val onAccent: Color,
    val dark: Boolean,
    val neon: Boolean,
) {
    /** Halo sur le texte, uniquement en thème Néon. */
    fun glow(c: Color): TextStyle =
        if (neon) TextStyle(shadow = Shadow(color = c, offset = Offset.Zero, blurRadius = 18f)) else TextStyle.Default
}

fun paletteFor(mode: ThemeMode, accent: Accent, systemDark: Boolean): Palette = when {
    mode == ThemeMode.NEON -> Palette(
        bg = Color(0xFF07070B), s1 = Color(0xFF12121A), s2 = Color(0xFF1A1A26),
        tx = Color(0xFFE9E9F2), mu = Color(0xFFA0A0B4), ln = Color(0xFF2A2A3A),
        accent = Color(0xFF3EF2FF), accent2 = Color(0xFFFF3EA5), onAccent = Color(0xFF07070B),
        dark = true, neon = true,
    )
    mode == ThemeMode.DARK || (mode == ThemeMode.AUTO && systemDark) -> Palette(
        bg = Color(0xFF121316), s1 = Color(0xFF1D1F23), s2 = Color(0xFF272A30),
        tx = Color(0xFFECEDEF), mu = Color(0xFF9AA0A8), ln = Color(0xFF2E3137),
        accent = accent.color, accent2 = accent.color, onAccent = Color.White,
        dark = true, neon = false,
    )
    else -> Palette(
        bg = Color(0xFFF4F5F7), s1 = Color(0xFFFFFFFF), s2 = Color(0xFFE8EAEE),
        tx = Color(0xFF17181B), mu = Color(0xFF5D646E), ln = Color(0xFFDDE0E5),
        accent = accent.color, accent2 = accent.color, onAccent = Color.White,
        dark = false, neon = false,
    )
}

val LocalPalette = staticCompositionLocalOf { paletteFor(ThemeMode.DARK, Accent.BLEU, true) }

@Composable
fun M3DSTheme(mode: ThemeMode, accent: Accent, content: @Composable () -> Unit) {
    val p = paletteFor(mode, accent, isSystemInDarkTheme())
    val scheme = if (p.dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent, secondary = p.accent2,
            background = p.bg, onBackground = p.tx, surface = p.s1, onSurface = p.tx,
            onSurfaceVariant = p.mu, outline = p.ln, surfaceContainerHigh = p.s1,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, secondary = p.accent2,
            background = p.bg, onBackground = p.tx, surface = p.s1, onSurface = p.tx,
            onSurfaceVariant = p.mu, outline = p.ln, surfaceContainerHigh = p.s1,
        )
    }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
