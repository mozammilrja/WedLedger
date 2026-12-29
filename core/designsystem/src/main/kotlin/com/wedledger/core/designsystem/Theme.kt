package com.wedledger.core.designsystem

import android.content.res.Resources
import android.graphics.Typeface
import android.graphics.fonts.Font
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wedledger.core.model.Lang

/** The colours of the design system (docs/design, wedledger_design_system.md), by meaning. */
@Immutable
data class WlColors(
    val dark: Boolean,
    val accent: Color,
    val primary: Color,
    val onPrimary: Color,
    val surface: Color,
    val card: Color,
    val low: Color,
    val tone: Color,
    val high: Color,
    val text: Color,
    val soft: Color,
    val outline: Color,
    val hairline: Color,
    val inverse: Color,
    val onInverse: Color,
    /** Text colours for amounts and states. */
    val good: Color,
    val warn: Color,
    val bad: Color,
    val info: Color,
    val goodBox: Color,
    val onGoodBox: Color,
    val warnBox: Color,
    val onWarnBox: Color,
    val badBox: Color,
    val onBadBox: Color,
    val infoBox: Color,
    val onInfoBox: Color,
    /** The champagne of the emblem, for bars, rings and thin lines; as text it is too pale on ivory. */
    val gold: Color = Color(0xFFC5A572),
    /** What needs a second look without being wrong. */
    val tertiary: Color = if (dark) Color(0xFFC5A572) else Color(0xFF5A4319),
)

private val Light =
    WlColors(
        false,
        Color(0xFF722F46),
        Color(0xFF561930),
        Color.White,
        Color(0xFFFBF7F0),
        Color.White,
        Color(0xFFF7F1E7),
        Color(0xFFF1E9DC),
        Color(0xFFEAE0D0),
        Color(0xFF211A25),
        Color(0xFF524346),
        Color(0xFF7D6B6F),
        Color(0xFFDECED1),
        Color(0xFF2B2230),
        Color(0xFFFBF7F0),
        good = Color(0xFF174D43),
        warn = Color(0xFF8F5600),
        bad = Color(0xFFA61B2B),
        info = Color(0xFF2A4E6C),
        Color(0xFFE2F2ED),
        Color(0xFF0B2E27),
        Color(0xFFFCEFD8),
        Color(0xFF4D2C00),
        Color(0xFFFDE8EA),
        Color(0xFF6E0B17),
        Color(0xFFE4EEF7),
        Color(0xFF163047),
    )
/** Midnight Celebration dark palette with Champagne Gold primary and WCAG AA (>= 4.5:1) semantic inks. */
private val Dark =
    WlColors(
        true,
        Color(0xFFC5A572),
        Color(0xFFE4C28C),
        Color(0xFF211A25),
        Color(0xFF17111B),
        Color(0xFF211A25),
        Color(0xFF211A25),
        Color(0xFF29212E),
        Color(0xFF332A38),
        Color(0xFFFBF7F0),
        Color(0xFFDCCAD0),
        Color(0xFFA49297),
        Color(0xFF463943),
        Color(0xFFFBF7F0),
        Color(0xFF211A25),
        good = Color(0xFF9CD1C4),
        warn = Color(0xFFF0B455),
        bad = Color(0xFFFF9AA2),
        info = Color(0xFF9BC4E2),
        Color(0xFF133A32),
        Color(0xFFE2F2ED),
        Color(0xFF422905),
        Color(0xFFFCEFD8),
        Color(0xFF5C111B),
        Color(0xFFFDE8EA),
        Color(0xFF173047),
        Color(0xFFE4EEF7),
    )

fun wlColors(dark: Boolean) = if (dark) Dark else Light

/** Sizes, weights and spacing exactly as in the design's tokens. */
@Immutable
class WlType internal constructor(f: Faces) {
    private fun style(face: FontFamily, size: Int, line: Int, spacing: Double, tabular: Boolean = false) =
        TextStyle(
            fontFamily = face,
            fontSize = size.sp,
            lineHeight = line.sp,
            letterSpacing = spacing.sp,
            fontFeatureSettings = if (tabular) "tnum" else null,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )

    val display = style(f.playfair700, 38, 44, -0.4)
    val displayM = style(f.playfair700, 28, 34, -0.25)
    val headlineL = style(f.playfair600, 26, 32, -0.2)
    val headline = style(f.playfair600, 21, 28, -0.1)
    val headlineS = style(f.playfair600, 18, 24, 0.0)
    val titleL = style(f.sans600, 18, 24, 0.0, true)
    val title = style(f.sans600, 15, 22, 0.0, true)
    val bodyL = style(f.sans400, 15, 23, 0.0, true)
    val body = style(f.sans400, 14, 20, 0.0, true)
    val labelL = style(f.sans600, 14, 18, 0.1, true)
    /** On buttons, chips and links. */
    val labelM = style(f.sans600, 12, 16, 0.15, true)
    val label = style(f.sans500, 12, 16, 0.2, true)
    val tab = style(f.sans500, 12, 15, 0.2)
    val caps = style(f.mono600, 12, 15, 0.2)
    val capsWide = style(f.mono600, 12, 15, 0.6)
    /** A quiet line of capitals above an editorial heading. */
    val overline = style(f.sans500, 12, 15, 0.6)
    val mono = style(f.mono600, 14, 20, 0.0, true)
    val key = style(f.mono600, 21, 28, 0.0)
}

/** The same fonts for drawing outside of Compose, such as the pages of a report. */
class WlFonts(context: android.content.Context) {
    private val f = Faces.of(context.resources)
    val plain: Typeface = f.typeface(R.font.plus_jakarta_sans, 400)
    val strong: Typeface = f.typeface(R.font.plus_jakarta_sans, 600)
}

/**
 * The bundled fonts with a fixed order of fallbacks: none of the Latin ones has Devanagari, and Spline Sans Mono has no
 * ₹. Without this, both would come from whatever the phone's maker installed, and look different on every phone.
 */
internal class Faces(private val r: Resources) {
    private fun font(id: Int, weight: Int) =
        android.graphics.fonts.FontFamily.Builder(
                Font.Builder(r, id).setWeight(weight).setFontVariationSettings("'wght' $weight").build()
            )
            .build()

    private fun plain(id: Int) = android.graphics.fonts.FontFamily.Builder(Font.Builder(r, id).build()).build()

    private fun face(id: Int, weight: Int, serif: Boolean = false): FontFamily = FontFamily(typeface(id, weight, serif))

    fun typeface(id: Int, weight: Int, serif: Boolean = false): Typeface =
        Typeface.CustomFallbackBuilder(font(id, weight))
            .setStyle(android.graphics.fonts.FontStyle(weight, android.graphics.fonts.FontStyle.FONT_SLANT_UPRIGHT))
            .apply {
                if (id == R.font.playfair_display) {
                    addCustomFallback(font(R.font.plus_jakarta_sans, weight))
                    addCustomFallback(font(R.font.noto_serif_devanagari, weight))
                }
                // Spline Sans Mono has no ₹.
                if (id == R.font.spline_sans_mono) addCustomFallback(font(R.font.plus_jakarta_sans, weight))
            }
            .addCustomFallback(font(R.font.noto_sans_devanagari, weight))
            .setSystemFallback(if (serif) "serif" else "sans-serif")
            .build()

    val playfair700 = face(R.font.playfair_display, 700, serif = true)
    val playfair600 = face(R.font.playfair_display, 600, serif = true)
    val sans400 = face(R.font.plus_jakarta_sans, 400)
    val sans500 = face(R.font.plus_jakarta_sans, 500)
    val sans600 = face(R.font.plus_jakarta_sans, 600)
    val mono600 = face(R.font.spline_sans_mono, 600)
    val icons = FontFamily(Typeface.CustomFallbackBuilder(plain(R.font.symbols_outlined)).build())
    val iconsFilled = FontFamily(Typeface.CustomFallbackBuilder(plain(R.font.symbols_filled)).build())

    companion object {
        @Volatile private var made: Faces? = null

        /** Loading the fonts takes a few milliseconds and is done once. */
        fun of(r: Resources): Faces = made ?: synchronized(this) { made ?: Faces(r).also { made = it } }
    }
}

private val LocalColors = staticCompositionLocalOf { Light }
private val LocalType = staticCompositionLocalOf<WlType> { error("WedLedgerTheme is missing") }
internal val LocalFaces = staticCompositionLocalOf<Faces> { error("WedLedgerTheme is missing") }
val LocalLang = staticCompositionLocalOf { Lang.EN }

/** How amounts are drawn: as dots while somebody else looks at the phone, or always with their paise. */
class Amounts(val hidden: Boolean = false, val paise: Boolean = false)

val LocalAmounts = staticCompositionLocalOf { Amounts() }
private val AMOUNT = Regex("""₹\s?[0-9][0-9,]*(\.[0-9]+)?""")

/**
 * Works on the finished text, in the one place where all text is drawn: no screen can forget it. What is copied, shared
 * or printed stays as it is.
 */
fun Amounts.of(text: String): String =
    if ('₹' !in text || (!hidden && !paise)) text
    else
        AMOUNT.replace(text) {
            if (hidden) "₹••••" else if (it.groupValues[1].isEmpty()) it.value + ".00" else it.value
        }

/** Fields on a white card are grey, fields on the grey page are white. */
val LocalOnCard = androidx.compose.runtime.compositionLocalOf { false }

/** Shortcuts: `Wl.color.good`, `Wl.type.mono`. */
object Wl {
    val color: WlColors
        @Composable @ReadOnlyComposable get() = LocalColors.current

    val type: WlType
        @Composable @ReadOnlyComposable get() = LocalType.current

    val lang: Lang
        @Composable @ReadOnlyComposable get() = LocalLang.current
}

object Radius {
    val small = RoundedCornerShape(14.dp)
    val field = RoundedCornerShape(20.dp)
    val tile = RoundedCornerShape(16.dp)
    val card = RoundedCornerShape(24.dp)
    val pill = RoundedCornerShape(50)
}

@Composable
fun WedLedgerTheme(dark: Boolean, lang: Lang, content: @Composable () -> Unit) {
    val res = LocalContext.current.applicationContext.resources
    val faces = remember { Faces.of(res) }
    val type = remember(faces) { WlType(faces) }
    val c = wlColors(dark)
    MaterialTheme(
        colorScheme = remember(dark) { c.material() },
        shapes = Shapes(Radius.small, Radius.field, Radius.tile, Radius.card, Radius.card),
        typography = remember(type) { type.material() },
    ) {
        CompositionLocalProvider(
            LocalColors provides c,
            LocalType provides type,
            LocalFaces provides faces,
            LocalLang provides lang,
            content = content,
        )
    }
}

/** The same colours for the few Material components in use (date picker, dialogs, switches). */
private fun WlColors.material(): ColorScheme =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = badBox,
        onPrimaryContainer = onBadBox,
        inversePrimary = if (dark) Color(0xFF722F46) else Color(0xFFE4C28C),
        secondary = text,
        onSecondary = surface,
        secondaryContainer = high,
        onSecondaryContainer = text,
        tertiary = info,
        onTertiary = surface,
        tertiaryContainer = infoBox,
        onTertiaryContainer = onInfoBox,
        background = surface,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = tone,
        onSurfaceVariant = soft,
        surfaceTint = Color.Transparent,
        inverseSurface = inverse,
        inverseOnSurface = onInverse,
        error = bad,
        onError = if (dark) Color(0xFF690005) else Color.White,
        errorContainer = badBox,
        onErrorContainer = onBadBox,
        outline = outline,
        outlineVariant = hairline,
        surfaceBright = card,
        surfaceDim = tone,
        surfaceContainerLowest = card,
        surfaceContainerLow = low,
        surfaceContainer = tone,
        surfaceContainerHigh = if (dark) tone else card,
        surfaceContainerHighest = high,
    )

private fun WlType.material() =
    Typography(
        display,
        displayM,
        displayM,
        headlineL,
        headlineL,
        headline,
        titleL,
        title,
        labelL,
        bodyL,
        body,
        label,
        labelL,
        label,
        tab,
    )
