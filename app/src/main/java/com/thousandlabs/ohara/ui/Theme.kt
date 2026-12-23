package com.thousandlabs.ohara.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.thousandlabs.ohara.data.Prefs

/**
 * Un thème complet : fond, cartes, textes, bordures, couleur principale ([accent]), sa version douce ([soft])
 * et la couleur du texte posé dessus ([onAccent]). Même principe que les thèmes de ScoreUp.
 */
class Palette(
    val name: String, val dark: Boolean, val bg: Color, val card: Color, val text: Color, val muted: Color,
    val border: Color, val accent: Color, val soft: Color, val onAccent: Color
)

private fun p(name: String, dark: Boolean, vararg c: Long) =
    Palette(name, dark, Color(c[0]), Color(c[1]), Color(c[2]), Color(c[3]), Color(c[4]), Color(c[5]), Color(c[6]), Color(c[7]))

/** L'ordre est enregistré dans les réglages : ajouter un thème à la fin, ne pas en déplacer. */
val PALETTES: List<Palette> = listOf(
    p("Ohara", false, 0xFFFBFAF7, 0xFFF2F0EB, 0xFF1B1C1A, 0xFF55595A, 0xFFDAD8D1, 0xFF1A7F62, 0xFFDDF0E8, 0xFFFFFFFF),
    p("Stèle", false, 0xFFF3F6FB, 0xFFE9EEF7, 0xFF14213D, 0xFF5B6478, 0xFFD3DCEA, 0xFF2B5C9E, 0xFFDFE9F7, 0xFFFFFFFF),
    p("Parchemin", false, 0xFFFBF4E8, 0xFFF4EAD8, 0xFF2B2118, 0xFF6E6255, 0xFFE2D4BB, 0xFFA65A24, 0xFFF6E6D6, 0xFFFFFFFF),
    p("Corail", false, 0xFFFFF1EC, 0xFFFBE4DB, 0xFF2A1712, 0xFF6E5750, 0xFFEFCFC3, 0xFFC03F1B, 0xFFFDDFD4, 0xFFFFFFFF),
    p("Lagon", false, 0xFFEAF7F6, 0xFFDDF0EE, 0xFF0E2626, 0xFF4E6969, 0xFFC0E0DE, 0xFF0B7575, 0xFFD0EEEC, 0xFFFFFFFF),
    p("Nuit", true, 0xFF0F1730, 0xFF18223F, 0xFFEEF1FA, 0xFFA9B2CC, 0xFF2A355E, 0xFF7D97FF, 0xFF22305A, 0xFF0B1230),
    p("Sous-bois", true, 0xFF101A15, 0xFF18251E, 0xFFE6F0E9, 0xFFA2B5A9, 0xFF2A3B31, 0xFF62CFA0, 0xFF1E3A2D, 0xFF08140E),
    p("Aurore", true, 0xFF1E1433, 0xFF2A1D45, 0xFFF3ECFF, 0xFFB9A9D6, 0xFF3D2C61, 0xFFC48BFF, 0xFF3A2760, 0xFF1A0E2E),
    p("Or", true, 0xFF121212, 0xFF1E1E1E, 0xFFF5F1E6, 0xFFB5AD98, 0xFF333026, 0xFFE0B22C, 0xFF2E2A1C, 0xFF141414),
    p("Encre", true, 0xFF000000, 0xFF0E0F0F, 0xFFE4E3DF, 0xFFA6A9A6, 0xFF262928, 0xFF56AA92, 0xFF16302A, 0xFF07130F)
)

/** Choix du thème. Les anciens réglages (clair, sombre, noir, couleur) sont repris au premier lancement. */
object Themes {
    private const val FOREST = 6
    private const val INK = 9

    private fun oldLight() = when (Prefs.accent) { 1, 2 -> 1; 3 -> 2; 4 -> 3; else -> 0 }

    /** Thème choisi. */
    var main: Int
        get() = Prefs.getInt("theme_main", when (Prefs.appTheme) { 2 -> FOREST; 3 -> INK; else -> oldLight() }).coerceIn(PALETTES.indices)
        set(v) = Prefs.putInt("theme_main", v)

    /** Passer au thème sombre [night] quand le téléphone est en mode sombre. */
    var follow: Boolean
        get() = Prefs.getBool("theme_follow", Prefs.appTheme == 0)
        set(v) = Prefs.putBool("theme_follow", v)

    var night: Int
        get() = Prefs.getInt("theme_night", FOREST).coerceIn(PALETTES.indices)
        set(v) = Prefs.putInt("theme_night", v)

    fun current(phoneDark: Boolean): Palette = PALETTES[if (follow && phoneDark && !PALETTES[main].dark) night else main]
}

private fun Color.toward(o: Color, f: Float) = Color(red + (o.red - red) * f, green + (o.green - green) * f, blue + (o.blue - blue) * f, 1f)

private fun scheme(p: Palette) = (if (p.dark) darkColorScheme() else lightColorScheme()).copy(
    primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.soft, onPrimaryContainer = p.text,
    inversePrimary = if (p.dark) p.accent.toward(Color.Black, 0.45f) else p.accent.toward(Color.White, 0.55f),
    secondary = p.muted, onSecondary = p.bg, secondaryContainer = p.soft, onSecondaryContainer = p.text,
    tertiary = p.accent.toward(p.text, 0.35f), onTertiary = p.bg, tertiaryContainer = p.soft, onTertiaryContainer = p.text,
    background = p.bg, onBackground = p.text, surface = p.bg, onSurface = p.text, surfaceTint = p.accent,
    surfaceVariant = p.card.toward(p.border, 0.45f), onSurfaceVariant = p.muted,
    surfaceBright = if (p.dark) p.card.toward(p.text, 0.08f) else p.bg, surfaceDim = p.card,
    surfaceContainerLowest = if (p.dark) p.bg.toward(Color.Black, 0.3f) else Color.White,
    surfaceContainerLow = p.bg.toward(p.card, 0.55f), surfaceContainer = p.card,
    surfaceContainerHigh = p.card.toward(p.border, 0.3f), surfaceContainerHighest = p.card.toward(p.border, 0.6f),
    inverseSurface = p.text, inverseOnSurface = p.bg,
    outline = p.muted.toward(p.bg, 0.45f), outlineVariant = p.border,
    error = if (p.dark) Color(0xFFF2B8B5) else Color(0xFFB3261E)
)

private val typography = Typography().let { t ->
    t.copy(
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = t.headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)
    )
}

val SerifTitle = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)

@Composable
fun isDarkUi(): Boolean {
    val v by Prefs.version.collectAsState()
    @Suppress("UNUSED_EXPRESSION") v
    return Themes.current(isSystemInDarkTheme()).dark
}

@Composable
fun OharaTheme(content: @Composable () -> Unit) {
    val v by Prefs.version.collectAsState()
    @Suppress("UNUSED_EXPRESSION") v
    val palette = Themes.current(isSystemInDarkTheme())
    // L'heure et la batterie restent lisibles : icônes du système claires sur un thème sombre, et l'inverse
    val view = LocalView.current
    LaunchedEffect(palette) {
        (view.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !palette.dark; isAppearanceLightNavigationBars = !palette.dark }
        }
    }
    val colors = remember(palette) { scheme(palette) }
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
